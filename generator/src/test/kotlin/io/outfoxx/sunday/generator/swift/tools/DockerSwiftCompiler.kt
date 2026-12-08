/*
 * Copyright 2020 Outfox, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:Suppress("DEPRECATION")

package io.outfoxx.sunday.generator.swift.tools

import com.github.dockerjava.api.DockerClient
import com.github.dockerjava.api.command.PullImageResultCallback
import com.github.dockerjava.api.exception.NotFoundException
import com.github.dockerjava.api.model.Bind
import com.github.dockerjava.api.model.HostConfig
import com.github.dockerjava.core.DefaultDockerClientConfig
import com.github.dockerjava.core.DockerClientConfig
import com.github.dockerjava.core.DockerClientImpl
import com.github.dockerjava.core.command.BuildImageResultCallback
import com.github.dockerjava.core.command.ExecStartResultCallback
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient
import com.github.dockerjava.transport.DockerHttpClient
import org.junit.jupiter.api.extension.ExtensionContext
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

class DockerSwiftCompiler(
  workDir: Path,
  private val profile: SwiftCompilerProfile,
) : SwiftCompiler(workDir),
  ExtensionContext.Store.CloseableResource {

  class Shutdown(
    value: SwiftCompiler,
  ) : Thread() {

    private val ref = WeakReference(value)

    override fun run() {
      ref.get()?.close()
    }
  }

  companion object {

    const val IMAGE_REPO = "swift"
    const val IMAGE_TAG = "5.3"
  }

  init {
    val template = if (profile == SwiftCompilerProfile.HUMMINGBIRD) "hummingbird" else "docker"
    val pkgDir = Paths.get(SwiftCompiler::class.java.getResource("/swift/compile/$template")!!.toURI())
    Files.walk(pkgDir).forEach { source ->
      val target = workDir.resolve(pkgDir.relativize(source))
      if (Files.isRegularFile(source)) {
        Files.copy(source, target)
      } else if (!Files.exists(target)) {
        Files.createDirectory(target)
      }
    }
  }

  private val dockerConfig: DockerClientConfig =
    DefaultDockerClientConfig
      .createDefaultConfigBuilder()
      .build()

  private val dockerHttpClient: DockerHttpClient =
    ApacheDockerHttpClient
      .Builder()
      .dockerHost(dockerConfig.dockerHost)
      .sslConfig(dockerConfig.sslConfig)
      .build()

  private val dockerClient: DockerClient = DockerClientImpl.getInstance(dockerConfig, dockerHttpClient)

  private val containerId: String

  init {
    println("### Starting Swift Compiler")

    val image =
      if (profile == SwiftCompilerProfile.HUMMINGBIRD) {
        val dockerfile = checkNotNull(SwiftCompiler::class.java.getResource("/swift/compile/hummingbird/Dockerfile"))
        dockerClient
          .buildImageCmd(Paths.get(dockerfile.toURI()).toFile())
          .exec(BuildImageResultCallback())
          .awaitImageId()
      } else {
        compilerImage()
      }

    containerId =
      dockerClient
        .createContainerCmd(image)
        .withCmd("sleep", "3600")
        .withHostConfig(
          HostConfig
            .newHostConfig()
            .withBinds(Bind.parse("${workDir.toAbsolutePath()}:/work/")),
        ).exec()
        .id

    dockerClient.startContainerCmd(containerId).exec()

    Runtime.getRuntime().addShutdownHook(Shutdown(this))
  }

  private fun compilerImage(): String {
    val image = "$IMAGE_REPO:$IMAGE_TAG"
    try {
      dockerClient.inspectImageCmd(image).exec()
    } catch (_: NotFoundException) {
      dockerClient
        .pullImageCmd(IMAGE_REPO)
        .withTag(IMAGE_TAG)
        .exec(PullImageResultCallback())
        .awaitCompletion(10, TimeUnit.MINUTES)
    }
    return image
  }

  override fun compile(): Pair<Int, String> = execute("build")

  override fun test(): Pair<Int, String> = execute("test")

  private fun execute(action: String): Pair<Int, String> {
    val command = mutableListOf("swift", action)
    if (profile == SwiftCompilerProfile.HUMMINGBIRD) command.add("--force-resolved-versions")
    val execId =
      dockerClient
        .execCreateCmd(containerId)
        .withCmd(*command.toTypedArray())
        .withWorkingDir("/work")
        .withAttachStdout(true)
        .withAttachStderr(true)
        .exec()
        .id

    val output = ByteArrayOutputStream()

    dockerClient
      .execStartCmd(execId)
      .exec(ExecStartResultCallback(output, output))
      .awaitCompletion(if (profile == SwiftCompilerProfile.HUMMINGBIRD) 12 else 3, TimeUnit.MINUTES)

    val resultCode =
      dockerClient
        .inspectExecCmd(execId)
        .exec()
        .exitCodeLong
        .toInt()

    return resultCode to output.toByteArray().decodeToString()
  }

  override fun close() {
    println("### Stopping Swift Compiler")

    try {
      dockerClient.killContainerCmd(containerId).exec()
    } catch (_: Throwable) {
    }

    try {
      dockerClient.removeContainerCmd(containerId).exec()
    } catch (_: Throwable) {
    }

    dockerClient.close()
    dockerHttpClient.close()
  }
}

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

package io.outfoxx.sunday.generator.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.language.jvm.tasks.ProcessResources
import java.io.File
import java.util.concurrent.Callable

class SundayGeneratorPlugin : Plugin<Project> {

  override fun apply(project: Project) {

    project.plugins.withId("org.jetbrains.kotlin.jvm") { plugin ->
      // Kotlin can be loaded by a sibling plugin classloader in composite builds.
      // Resolve its public compiler-options API through that loader instead of linking against its implementation.
      val compilerType =
        plugin.javaClass.classLoader
          .loadClass(
            "org.jetbrains.kotlin.gradle.tasks.KotlinCompile",
          ).asSubclass(Task::class.java)
      project.tasks.withType(compilerType).configureEach { task ->
        val compilerOptions = compilerType.getMethod("getCompilerOptions").invoke(task)

        @Suppress("UNCHECKED_CAST")
        val arguments =
          compilerOptions.javaClass
            .getMethod(
              "getFreeCompilerArgs",
            ).invoke(compilerOptions) as ListProperty<String>
        arguments.add("-Xemit-jvm-type-annotations")
      }
    }

    val allTask =
      project.tasks.register("sundayGenerateAll") {
        it.group = "code-generation"
      }

    val generationsContainer =
      project.objects.domainObjectContainer(SundayGeneration::class.java) { name ->
        SundayGeneration(
          name,
          project.objects,
          project,
        )
      }
    project.extensions.add("sundayGenerations", generationsContainer)

    generationsContainer.configureEach { gen ->

      val rootsIndex = project.layout.buildDirectory.file("generated/sunday/roots/${gen.name}.txt")
      val allSourcesIndex = project.layout.buildDirectory.file("generated/sunday/all-sources/${gen.name}.txt")
      val bootstrapSources =
        project.files(
          Callable {
            val indexFile = allSourcesIndex.get().asFile
            if (!indexFile.exists()) {
              emptyList<File>()
            } else {
              indexFile
                .readLines()
                .filter { it.isNotBlank() }
                .map { File(it) }
            }
          },
        )

      val discoverTask =
        project.tasks.register("sundayDiscoverIncludes_${gen.name}", SundayDiscoverIncludes::class.java) { task ->
          task.group = "code-generation"
          task.source(gen.source)
          task.rootsIndexFile.set(rootsIndex)
          task.allSourcesIndexFile.set(allSourcesIndex)
          task.bootstrapAllSources.set(bootstrapSources)
          task.openApiReferenceCacheDirectory.set(gen.openApiReferenceCacheDirectory)
          task.openApiOffline.set(project.gradle.startParameter.isOffline)
          task.openApiAllowPrivateNetwork.set(gen.openApiAllowPrivateNetwork)
        }

      // Task-backed providers retain the dependency and defer reading indexes until discovery has run.
      val resolvedRoots =
        project.files(
          discoverTask.flatMap { it.rootsIndexFile }.map { index ->
            index.asFile
              .takeIf { it.isFile }
              ?.readLines()
              .orEmpty()
              .filter { it.isNotBlank() }
              .map { File(it) }
          },
        )
      val resolvedAllSources =
        project.files(
          discoverTask.flatMap { it.allSourcesIndexFile }.map { index ->
            index.asFile
              .takeIf { it.isFile }
              ?.readLines()
              .orEmpty()
              .filter { it.isNotBlank() }
              .map { File(it) }
          },
        )

      val genTask =
        project.tasks.register("sundayGenerate_${gen.name}", SundayGenerate::class.java) { genTask ->
          genTask.group = "code-generation"
          genTask.source(resolvedRoots)
          genTask.allSources.set(resolvedAllSources)
          genTask.dependsOn(discoverTask)
          genTask.capturedDocumentsDirectory.set(
            discoverTask.flatMap { it.capturedDocumentsDirectory }.filter { it.asFile.isDirectory },
          )
          gen.framework.takeIf { it.isPresent }?.let { genTask.framework.set(it) }
          gen.mode.takeIf { it.isPresent }?.let { genTask.mode.set(it) }
          genTask.profile.set(gen.profile)
          genTask.generateClientConfig.set(gen.generateClientConfig)
          genTask.generateApplicationMetadata.set(gen.generateApplicationMetadata)
          genTask.generateServerConfiguration.set(gen.generateServerConfiguration)
          genTask.generateClientConfiguration.set(gen.generateClientConfiguration)
          genTask.serverConfigurationFileName.set(gen.serverConfigurationFileName)
          genTask.clientConfigurationFileName.set(gen.clientConfigurationFileName)
          genTask.defaultTolerance.set(gen.defaultTolerance)
          genTask.autoPatchable.set(gen.autoPatchable)
          genTask.outputCategories.set(gen.outputCategories)
          genTask.outputOwners.set(gen.outputOwners)
          gen.generateBrokerServices.takeIf { it.isPresent }?.let { genTask.generateBrokerServices.set(it) }
          gen.placementConfig.takeIf { it.isPresent }?.let { genTask.placementConfig.set(it) }
          gen.serviceSuffix.takeIf { it.isPresent }?.let { genTask.serviceSuffix.set(it) }
          gen.aggregateServices.takeIf { it.isPresent }?.let { genTask.aggregateServices.set(it) }
          gen.aggregateServiceName.takeIf { it.isPresent }?.let { genTask.aggregateServiceName.set(it) }
          gen.servicesFromTags.takeIf { it.isPresent }?.let { genTask.servicesFromTags.set(it) }
          gen.problemBaseUri.takeIf { it.isPresent }?.let { genTask.problemBaseUri.set(it) }
          gen.problemLibrary.takeIf { it.isPresent }?.let { genTask.problemLibrary.set(it) }
          gen.problemRfc.takeIf { it.isPresent }?.let { genTask.problemRfc.set(it) }
          gen.disableValidationConstraints.takeIf { it.isPresent }?.let { genTask.disableValidationConstraints.set(it) }
          gen.disableContainerElementValid.takeIf { it.isPresent }?.let { genTask.disableContainerElementValid.set(it) }
          gen.disableJacksonAnnotations.takeIf { it.isPresent }?.let { genTask.disableJacksonAnnotations.set(it) }
          gen.preserveUnknownFields.takeIf { it.isPresent }?.let { genTask.preserveUnknownFields.set(it) }
          gen.modelValueEquality.takeIf { it.isPresent }?.let { genTask.modelValueEquality.set(it) }
          gen.disableModelImplementations.takeIf { it.isPresent }?.let { genTask.disableModelImplementations.set(it) }
          gen.coroutines.takeIf { it.isPresent }?.let { genTask.coroutines.set(it) }
          gen.flowCoroutines.takeIf { it.isPresent }?.let { genTask.flowCoroutines.set(it) }
          gen.reactiveResponseType.takeIf { it.isPresent }?.let { genTask.reactiveResponseType.set(it) }
          gen.explicitSecurityParameters.takeIf { it.isPresent }?.let { genTask.explicitSecurityParameters.set(it) }
          gen.baseUriMode.takeIf { it.isPresent }?.let { genTask.baseUriMode.set(it) }
          gen.defaultMediaTypes.takeIf { it.isPresent }?.let { genTask.defaultMediaTypes.set(it) }
          gen.generatedAnnotation.takeIf { it.isPresent }?.let { genTask.generatedAnnotation.set(it) }
          gen.generationTimestamp.takeIf { it.isPresent }?.let { genTask.generationTimestamp.set(it) }
          gen.alwaysUseResponseReturn.takeIf { it.isPresent }?.let { genTask.alwaysUseResponseReturn.set(it) }
          gen.useResultResponseReturn.takeIf { it.isPresent }?.let { genTask.useResultResponseReturn.set(it) }
          gen.useJakartaPackages.takeIf { it.isPresent }?.let { genTask.useJakartaPackages.set(it) }
          gen.quarkus.takeIf { it.isPresent }?.let { genTask.quarkus.set(it) }
          gen.resourceAdapters.takeIf { it.isPresent }?.let { genTask.resourceAdapters.set(it) }
          gen.sseServerResponseMode.takeIf { it.isPresent }?.let { genTask.sseServerResponseMode.set(it) }
          gen.enforceSecuritySchemes.takeIf { it.isPresent }?.let { genTask.enforceSecuritySchemes.set(it) }
          gen.outputDir.takeIf { it.isPresent }?.let { genTask.outputDir.set(it) }
        }

      allTask.configure { it.dependsOn(genTask) }

      if (gen.framework.orNull == TargetFramework.Hummingbird) return@configureEach
      val sourceSets = project.extensions.findByType(SourceSetContainer::class.java) ?: return@configureEach
      val sourceSetName = gen.targetSourceSet.get()
      sourceSets.getByName(sourceSetName).java.srcDir(genTask)
      val mergedResources = project.layout.buildDirectory.dir("generated/resources/sunday/$sourceSetName")
      val mergeName = "sundayMergeServiceProviders_$sourceSetName"
      val merge =
        if (mergeName in project.tasks.names) {
          project.tasks.named(mergeName, SundayMergeServiceProviders::class.java)
        } else {
          project.tasks
            .register(mergeName, SundayMergeServiceProviders::class.java) {
              it.outputDirectory.set(mergedResources)
            }.also { task ->
              val sourceSet = sourceSets.getByName(sourceSetName)
              sourceSet.resources.srcDir(task)
              val archives = sourceSet.resources.matching { it.include("META-INF/beans.xml") }
              val generatedArchive = mergedResources.map { it.file("META-INF/beans.xml") }
              project.tasks.named(sourceSet.processResourcesTaskName, ProcessResources::class.java) { process ->
                process.eachFile { file ->
                  // Application descriptors own discovery settings when both sources supply one.
                  if (file.path == "META-INF/beans.xml" &&
                    file.file == generatedArchive.get().asFile &&
                    archives.files.any { it != file.file }
                  ) {
                    file.exclude()
                  }
                }
              }
            }
        }
      merge.configure { task ->
        task.resourceRoots.from(genTask.flatMap { it.outputDir })
        task.descriptors.from(
          genTask.flatMap { it.outputDir }.map { directory ->
            directory.asFileTree.matching { it.include("META-INF/services/**") }
          },
        )
      }
    }
  }
}

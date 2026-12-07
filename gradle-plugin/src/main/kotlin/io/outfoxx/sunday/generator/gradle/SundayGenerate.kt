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

@file:Suppress("UnstableApiUsage", "WHEN_ENUM_CAN_BE_NULL_IN_JAVA")

package io.outfoxx.sunday.generator.gradle

import io.outfoxx.sunday.generator.GeneratedDocumentUri
import io.outfoxx.sunday.generator.GeneratedOutputSelection
import io.outfoxx.sunday.generator.GeneratedTypeCategory
import io.outfoxx.sunday.generator.GenerationException
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.Tolerance
import io.outfoxx.sunday.generator.UnknownFieldPreservation
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiIrOptions
import io.outfoxx.sunday.generator.ir.GeneratedApiIrSource
import io.outfoxx.sunday.generator.ir.GeneratedPlacementConfiguration
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.ir.OpenApiDocumentSnapshot
import io.outfoxx.sunday.generator.kotlin.KotlinApplicationMetadataOptions
import io.outfoxx.sunday.generator.kotlin.KotlinJAXRSIrGenerator
import io.outfoxx.sunday.generator.kotlin.KotlinJAXRSOptions
import io.outfoxx.sunday.generator.kotlin.KotlinJAXRSOptions.BaseUriMode
import io.outfoxx.sunday.generator.kotlin.KotlinSundayIrGenerator
import io.outfoxx.sunday.generator.kotlin.KotlinSundayOptions
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.ImplementModel
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.JacksonAnnotations
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.ValidationConstraints
import io.outfoxx.sunday.generator.kotlin.utils.KotlinProblemLibrary
import io.outfoxx.sunday.generator.kotlin.utils.KotlinProblemRfc
import io.outfoxx.sunday.generator.swift.SwiftSundayIrGenerator
import io.outfoxx.sunday.generator.swift.SwiftSundayOptions
import io.outfoxx.sunday.generator.swift.SwiftTypeRegistry
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.FileTree
import org.gradle.api.file.ProjectLayout
import org.gradle.api.logging.LogLevel
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SourceTask
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.nio.file.Files
import java.util.EnumSet
import javax.inject.Inject

@CacheableTask
abstract class SundayGenerate
  @Inject
  constructor(
    objects: ObjectFactory,
    layout: ProjectLayout,
    private val fileSystem: FileSystemOperations,
  ) : SourceTask() {

    private val projectDirectory = layout.projectDirectory.asFile

    /** Captured OpenAPI documents produced by discovery; HTTP cache metadata is not an input. */
    @get:InputDirectory
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val capturedDocumentsDirectory: DirectoryProperty = objects.directoryProperty()

    /** Base used to restore relative local URIs from the captured document manifest. */
    @get:Internal
    val sourceBaseDirectory: DirectoryProperty = objects.directoryProperty().convention(layout.projectDirectory)

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    override fun getSource(): FileTree = super.getSource()

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    @get:Optional
    val allSources: Property<FileCollection> = objects.property(FileCollection::class.java)

    @get:Input
    val framework: Property<TargetFramework> = objects.property(TargetFramework::class.java)

    @get:Input
    val mode: Property<GenerationMode> = objects.property(GenerationMode::class.java)

    /** Master switch for API-derived application metadata. */
    @get:Input
    val generateApplicationMetadata: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    /** Emit Quarkus server configuration metadata. */
    @get:Input
    val generateServerConfiguration: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    /** Emit Quarkus client configuration metadata. */
    @get:Input
    val generateClientConfiguration: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    /** Properties resource path for server configuration metadata. */
    @get:Input
    val serverConfigurationFileName: Property<String> =
      objects
        .property(
          String::class.java,
        ).convention("META-INF/microprofile-config.properties")

    /** Properties resource path for client configuration metadata. */
    @get:Input
    val clientConfigurationFileName: Property<String> =
      objects
        .property(
          String::class.java,
        ).convention("META-INF/microprofile-config.properties")

    /** Generate server configurations and required application transport factories. */
    @get:Input
    val generateClientConfig: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    /** Explicit environment profile used by policy and security metadata. */
    @get:Input
    @get:Optional
    val profile: Property<String> = objects.property(String::class.java)

    /** Default permitted directions for schema-declared tolerant values. */
    @get:Input
    val defaultTolerance: Property<Tolerance> =
      objects.property(Tolerance::class.java).convention(Tolerance.Response)

    /** Derives patch companions for merge-patch request bodies without requiring a schema annotation. */
    @get:Input
    val autoPatchable: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    /** Categories to emit; empty selects models, services, and problems. */
    @get:Input
    @get:Optional
    val outputCategories: SetProperty<GeneratedTypeCategory> =
      objects
        .setProperty(
          GeneratedTypeCategory::class.java,
        ).convention(emptySet())

    /** Exact owner filenames or document URIs; empty selects every owner. */
    @get:Input
    @get:Optional
    val outputOwners: SetProperty<String> = objects.setProperty(String::class.java).convention(emptySet())

    /** Absolute identities participate in the cache key, including resolved symbolic links. */
    @get:Input
    val resolvedOutputOwners: Set<String>
      get() =
        outputOwners
          .get()
          .map {
            GeneratedDocumentUri.configuration(it, sourceBaseDirectory.get().asFile.toPath()).toString()
          }.toSet()

    @get:Input
    @get:Optional
    val generateBrokerServices: Property<Boolean> =
      objects
        .property(Boolean::class.java)
        .convention(framework.map { targetFramework -> targetFramework == TargetFramework.Sunday })

    @get:Input
    @get:Optional
    val serviceSuffix: Property<String> = objects.property(String::class.java).convention("API")

    @get:Input
    @get:Optional
    val aggregateServices: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val aggregateServiceName: Property<String> = objects.property(String::class.java).convention(null as String?)

    @get:Input
    @get:Optional
    val servicesFromTags: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val problemBaseUri: Property<String> = objects.property(String::class.java).convention("http://example.com/")

    @get:Input
    @get:Optional
    val disableValidationConstraints: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val disableContainerElementValid: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val disableJacksonAnnotations: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    /** Catch-all storage policy; defaults to explicit schema declarations. */
    @get:Input
    val preserveUnknownFields: Property<UnknownFieldPreservation> =
      objects.property(UnknownFieldPreservation::class.java).convention(UnknownFieldPreservation.Schema)

    /** Generates structural value equality for implemented Kotlin models. Enabled by default. */
    @get:Input
    val modelValueEquality: Property<Boolean> = objects.property(Boolean::class.java).convention(true)

    @get:Input
    @get:Optional
    val disableModelImplementations: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val coroutines: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val flowCoroutines: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val reactiveResponseType: Property<String> = objects.property(String::class.java).convention(null as String?)

    @get:Input
    @get:Optional
    val explicitSecurityParameters: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val baseUriMode: Property<BaseUriMode> = objects.property(BaseUriMode::class.java).convention(null as BaseUriMode?)

    @get:Input
    @get:Optional
    val defaultMediaTypes: ListProperty<String> = objects.listProperty(String::class.java).convention(listOf())

    @get:Input
    @get:Optional
    val generatedAnnotation: Property<String> = objects.property(String::class.java).convention(null as String?)

    @get:Input
    @get:Optional
    val generationTimestamp: Property<String> = objects.property(String::class.java)

    @get:Input
    @get:Optional
    val alwaysUseResponseReturn: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val useResultResponseReturn: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val useJakartaPackages: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val quarkus: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    /** Default server SSE representation; client generation ignores this setting. */
    @get:Input
    val sseServerResponseMode: Property<GeneratedSseServerResponseMode> =
      objects
        .property(
          GeneratedSseServerResponseMode::class.java,
        ).convention(GeneratedSseServerResponseMode.TYPED)

    /** Generates JAX-RS endpoint implementations backed by application-owned service delegates. */
    @get:Input
    val resourceAdapters: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    /** Enforces named security schemes and permissions in generated resource adapters. */
    @get:Input
    val enforceSecuritySchemes: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    @get:Input
    @get:Optional
    val problemLibrary: Property<KotlinProblemLibrary> =
      objects
        .property(KotlinProblemLibrary::class.java)
        .convention(KotlinProblemLibrary.QUARKUS)

    @get:Input
    @get:Optional
    val problemRfc: Property<KotlinProblemRfc> =
      objects
        .property(KotlinProblemRfc::class.java)
        .convention(KotlinProblemRfc.RFC9457)

    /** Exclusively owned generated output. Use a distinct directory for each generation. */
    @get:OutputDirectory
    val outputDir: Property<Directory> =
      objects
        .directoryProperty()
        .convention(project.layout.buildDirectory.dir("generated/sources/sunday/$name"))

    init {
      // Ownership must match after restoring output cached by another task or checkout.
      inputs.property("outputOwner", path)
      // Output paths are not part of the cache key; validate before Gradle can
      // restore a previously cached generation into a newly configured location.
      outputs.upToDateWhen {
        validateOutputDirectory(outputDir.get().asFile)
        true
      }
    }

    @TaskAction
    fun generate() {
      logger.debug("Source: {}", source.files.joinToString())
      logger.debug("All sources: {}", allSources.orNull?.files?.joinToString() ?: "none")

      val mode = this.mode.get()
      val outputDirFile = outputDir.get().asFile
      validateOutputDirectory(outputDirFile)

      val selection =
        GeneratedOutputSelection(outputCategories.get(), resolvedOutputOwners.map(java.net.URI::create).toSet())

      // Publish a complete successful generation, removing stale packages and disabled
      // categories while retaining the previous output if generation itself fails.
      val staging = Files.createTempDirectory(temporaryDir.toPath(), "generated-").toFile()
      try {
        if (framework.get() == TargetFramework.Hummingbird) {
          require(mode == GenerationMode.Server) { "Hummingbird generates Swift server routes" }
          // Gradle caches the generated sources, so omit the wall-clock timestamp header.
          val registry = SwiftTypeRegistry(setOf(SwiftTypeRegistry.Option.DefaultIdentifiableTypes))
          processFiles(source.files.filter { it.isFile }) { api ->
            val options =
              SwiftSundayOptions(
                problemBaseUri.get(),
                defaultMediaTypes.get(),
                serviceSuffix.get(),
                aggregateServices = aggregateServices.get(),
                aggregateServiceName = aggregateServiceName.orNull,
                servicesFromTags = servicesFromTags.get(),
                generateBrokerServices = generateBrokerServices.get(),
                preserveUnknownFields = preserveUnknownFields.get(),
                profile = profile.orNull,
                defaultTolerance = defaultTolerance.get(),
                generateClientConfig = false,
                useSundayCore = true,
                sseServerResponseMode = sseServerResponseMode.get(),
              )
            SwiftSundayIrGenerator(api, registry, options, mode).generateServiceTypes()
          }
          registry.generateFiles(selection, staging.toPath())
        } else {
          val registry = kotlinRegistry(mode)
          processFiles(source.files.filter { it.isFile }) { api -> generateKotlin(api, registry) }
          registry.generateFiles(selection, staging.toPath())
        }
        GeneratedOutputOwnership.record(staging, path)
        validateOutputDirectory(outputDirFile)
        fileSystem.sync {
          it.from(staging)
          it.into(outputDirFile)
        }
      } finally {
        fileSystem.delete { it.delete(staging) }
      }
    }

    private fun kotlinRegistry(mode: GenerationMode): KotlinTypeRegistry {
      val options = EnumSet.allOf(KotlinTypeRegistry.Option::class.java)
      if (!modelValueEquality.get()) {
        options.remove(KotlinTypeRegistry.Option.ModelValueEquality)
      }
      if (preserveUnknownFields.get() != UnknownFieldPreservation.On) {
        options.remove(KotlinTypeRegistry.Option.PreserveUnknownFields)
      }
      if (disableJacksonAnnotations.get()) {
        options.remove(JacksonAnnotations)
      }
      if (disableModelImplementations.get()) {
        options.remove(ImplementModel)
      }
      if (disableValidationConstraints.get()) {
        options.remove(ValidationConstraints)
      }
      if (disableContainerElementValid.get()) {
        options.remove(KotlinTypeRegistry.Option.ContainerElementValid)
      }
      if (!useJakartaPackages.get()) {
        options.remove(KotlinTypeRegistry.Option.UseJakartaPackages)
      }

      val effectiveProblemLibrary =
        if (framework.get() == TargetFramework.Sunday && problemLibrary.get() == KotlinProblemLibrary.QUARKUS) {
          KotlinProblemLibrary.SUNDAY
        } else {
          problemLibrary.get()
        }

      return KotlinTypeRegistry(
        generatedAnnotation.orNull,
        mode,
        options,
        effectiveProblemLibrary,
        problemRfc.get(),
        generationTimestamp = generationTimestamp.orNull,
        applicationMetadata =
          KotlinApplicationMetadataOptions(
            enabled = generateApplicationMetadata.get(),
            serverConfiguration = generateServerConfiguration.get(),
            clientConfiguration = generateClientConfiguration.get(),
            serverConfigurationFileName = serverConfigurationFileName.get(),
            clientConfigurationFileName = clientConfigurationFileName.get(),
          ),
      )
    }

    private fun validateOutputDirectory(outputDirectory: File) {
      val outputPath = outputDirectory.canonicalFile.toPath()
      val protectedPaths =
        buildList {
          add(projectDirectory)
          add(sourceBaseDirectory.get().asFile)
          add(temporaryDir)
          addAll(source.files)
          addAll(allSources.orNull?.files.orEmpty())
          capturedDocumentsDirectory.orNull?.asFile?.let(::add)
        }
      require(protectedPaths.none { it.canonicalFile.toPath().startsWith(outputPath) }) {
        "Unsafe generated output directory '$outputPath': it contains the project, source inputs, or task staging"
      }
      GeneratedOutputOwnership.validate(outputDirectory, path)
    }

    /** Shared placement configuration; its content participates in incremental generation. */
    @get:org.gradle.api.tasks.InputFile
    @get:Optional
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.RELATIVE)
    abstract val placementConfig: org.gradle.api.file.RegularFileProperty

    /** Tracks the base used by relative selectors even when configuration filenames and contents agree. */
    @get:Input
    @get:Optional
    val placementResolutionBase: String?
      get() =
        placementConfig.orNull
          ?.asFile
          ?.absoluteFile
          ?.normalize()
          ?.parentFile
          ?.canonicalFile
          ?.relativeToOrSelf(
            projectDirectory.canonicalFile,
          )?.invariantSeparatorsPath

    private fun processFiles(
      files: Iterable<File>,
      generate: (GeneratedApi) -> Unit,
    ) {

      val sourceFiles =
        files
          .toList()
          .sortedBy { file ->
            file
              .toPath()
              .toAbsolutePath()
              .normalize()
              .toString()
          }
      val exporter =
        GeneratedApiIrExporter(
          GeneratedApiIrOptions(
            placement =
              placementConfig.orNull?.asFile?.toPath()?.let(
                io.outfoxx.sunday.generator.ir.GeneratedPlacementConfiguration::read,
              )
                ?: io.outfoxx.sunday.generator.ir
                  .GeneratedPlacementConfiguration(),
            deriveServicesFromTags = servicesFromTags.get(),
            generationMode = mode.get(),
            autoPatchable = autoPatchable.get(),
          ),
          openApiDocumentLoader =
            capturedDocumentsDirectory.orNull?.let {
              OpenApiDocumentSnapshot.loader(it.asFile.toPath(), sourceBaseDirectory.get().asFile.toPath())
            },
        )
      val apiGroups =
        try {
          sourceFiles
            .map { file -> GeneratedApiIrSource(file.toURI()) }
            .groupBy { source -> exporter.exportWithIdentity(listOf(source)).apiId }
        } catch (x: IllegalArgumentException) {
          logger.log(LogLevel.ERROR, x.message.orEmpty())
          throw InvalidUserDataException("Sunday source files are invalid")
        }

      apiGroups.values.forEach { groupSources ->
        val api =
          try {
            exporter.export(groupSources)
          } catch (x: IllegalArgumentException) {
            logger.log(LogLevel.ERROR, x.message.orEmpty())
            throw InvalidUserDataException("Sunday source files are invalid")
          }

        try {
          generate(api)
        } catch (x: GenerationException) {
          logger.error("${x.file}:${x.line}: ${x.message}")
          throw InvalidUserDataException("Sunday source files are invalid")
        }
      }
    }

    private fun generateKotlin(
      api: GeneratedApi,
      typeRegistry: KotlinTypeRegistry,
    ) {
      when (framework.get()) {
        TargetFramework.JAXRS ->
          KotlinJAXRSIrGenerator(
            api,
            typeRegistry,
            KotlinJAXRSOptions(
              coroutineFlowMethods = flowCoroutines.get(),
              coroutineServiceMethods = coroutines.get(),
              reactiveResponseType = reactiveResponseType.orNull,
              explicitSecurityParameters = explicitSecurityParameters.get(),
              baseUriMode = baseUriMode.orNull,
              alwaysUseResponseReturn = alwaysUseResponseReturn.get(),
              placement = GeneratedPlacementConfiguration(),
              defaultProblemBaseUri = problemBaseUri.get(),
              defaultMediaTypes = defaultMediaTypes.get(),
              serviceSuffix = serviceSuffix.get(),
              quarkus = quarkus.get(),
              aggregateServices = aggregateServices.get(),
              aggregateServiceName = aggregateServiceName.orNull,
              servicesFromTags = servicesFromTags.get(),
              generateBrokerServices = generateBrokerServices.get(),
              preserveUnknownFields = preserveUnknownFields.get(),
              profile = profile.orNull,
              defaultTolerance = defaultTolerance.get(),
              resourceAdapters = resourceAdapters.get(),
              sseServerResponseMode = sseServerResponseMode.get(),
              enforceSecuritySchemes = enforceSecuritySchemes.get(),
            ),
          ).generateServiceTypes()

        TargetFramework.Sunday ->
          KotlinSundayIrGenerator(
            api,
            typeRegistry,
            KotlinSundayOptions(
              placement = GeneratedPlacementConfiguration(),
              defaultProblemBaseUri = problemBaseUri.get(),
              defaultMediaTypes = defaultMediaTypes.get(),
              serviceSuffix = serviceSuffix.get(),
              aggregateServices = aggregateServices.get(),
              aggregateServiceName = aggregateServiceName.orNull,
              servicesFromTags = servicesFromTags.get(),
              generateBrokerServices = generateBrokerServices.get(),
              preserveUnknownFields = preserveUnknownFields.get(),
              profile = profile.orNull,
              defaultTolerance = defaultTolerance.get(),
              generateClientConfig = generateClientConfig.get(),
            ),
          ).generateServiceTypes()
        TargetFramework.Hummingbird -> error("Expected a Kotlin framework")
      }
    }
  }

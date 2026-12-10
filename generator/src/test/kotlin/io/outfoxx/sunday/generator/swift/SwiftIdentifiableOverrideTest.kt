/*
 * Copyright 2026 Outfox, Inc.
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

package io.outfoxx.sunday.generator.swift

import io.outfoxx.sunday.generator.GeneratedOutputSelection
import io.outfoxx.sunday.generator.GeneratedTypeCategory
import io.outfoxx.sunday.generator.GenerationException
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiYaml
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedNestedType
import io.outfoxx.sunday.generator.ir.GeneratedSwiftIdentity
import io.outfoxx.sunday.generator.ir.GeneratedTarget
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.swift.sunday.swiftSundayTestOptions
import io.outfoxx.sunday.generator.swift.tools.SwiftCompiler
import io.outfoxx.sunday.generator.swift.tools.compileAndTestGeneratedFiles
import io.outfoxx.sunday.generator.swift.tools.compileTypes
import io.outfoxx.sunday.generator.tools.CompiledGeneratedSources
import io.outfoxx.sunday.generator.tools.GeneratedCodeLanguage
import io.outfoxx.sunday.test.extensions.ResourceUri
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path

@SwiftTest
@Tag("models")
class SwiftIdentifiableOverrideTest {
  @ParameterizedTest
  @CsvSource("raml,false", "openapi,false", "asyncapi,true", "composed,true")
  fun `schema overrides determine Swift model identity`(
    frontend: String,
    defaultIdentifiable: Boolean,
    compiler: SwiftCompiler,
    @TempDir directory: Path,
  ) {
    val frontends = if (frontend == "composed") listOf("raml", "openapi", "asyncapi") else listOf(frontend)
    val sources = frontends.map { kind -> writeSource(directory, kind).toUri() }
    val api = GeneratedApiIrExporter().export(sources)
    (frontends - "raml").forEach { kind ->
      val prefix = kind.replaceFirstChar(Char::uppercase)
      listOf("RecordAlias", "DisabledAlias").forEach { suffix ->
        val alias = api.models.single { it.name == "$prefix$suffix" }
        assertTrue(alias.swiftIdentity == null, "${alias.name} inherited ${alias.swiftIdentity}")
      }
    }
    val registry =
      SwiftTypeRegistry(
        if (defaultIdentifiable) setOf(SwiftTypeRegistry.Option.DefaultIdentifiableTypes) else emptySet(),
      )
    val restoredApi = GeneratedApiYaml.readString(GeneratedApiYaml.writeString(api))
    SwiftSundayIrGenerator(restoredApi, registry, swiftSundayTestOptions).generateServiceTypes()
    registry.generateFiles(
      GeneratedOutputSelection(setOf(GeneratedTypeCategory.Model)),
      compiler.srcDir,
    )

    val assertions =
      frontends.joinToString("\n") { kind ->
        val prefix = kind.replaceFirstChar(Char::uppercase)
        val separator = separator(kind) ?: ":"
        val nilValue = nilValue(kind) ?: ""
        """
        let ${kind}Single = ${prefix}Single(recordId: "record")
        #expect(identity(${kind}Single) == "record")
        #expect(identity(${prefix}Direct(id: "direct")) == "direct")
        #expect(!isIdentifiable(${prefix}Disabled.self))
        #expect(isIdentifiable(${prefix}Default.self) == $defaultIdentifiable)

        let ${kind}Wire = #"{"tenant-key":"tenant","revision":7,"label":"first"}"#
        let ${kind}Record = try decoder.decode(${prefix}Record.self, from: Data(${kind}Wire.utf8))
        let ${kind}Id: ${prefix}Record.Id = identity(${kind}Record)
        requireSendableIdentity(${kind}Record)
        #expect(${kind}Id == .init(revision: 7, tenantKey: "tenant"))
        #expect(String(describing: ${kind}Id) == "7${separator}tenant")
        let ${kind}MissingId = identity(${kind}Record.withRevision(revision: nil))
        #expect(${kind}MissingId.revision == nil)
        #expect(String(describing: ${kind}MissingId) == "${nilValue}${separator}tenant")
        #expect(Set([${kind}Id, ${kind}MissingId]).count == 2)
        #expect(${kind}Id == identity(${kind}Record.withLabel(label: "second")))
        #expect(Set([${kind}Id, identity(${kind}Record.withRevision(revision: 8))]).count == 2)
        #expect(Set([${kind}Id, identity(${kind}Record.withTenantKey(tenantKey: "other"))]).count == 2)
        let ${kind}Encoded = try encoder.encode(${kind}Record)
        #expect(try JSONSerialization.jsonObject(with: ${kind}Encoded) as! NSDictionary ==
                    JSONSerialization.jsonObject(with: Data(${kind}Wire.utf8)) as! NSDictionary)
        """.trimIndent()
      }
    val hierarchyAssertion =
      if ("openapi" in frontends) {
        """
        let memberWire = #"{"kind":"member","tenant-key":"tenant","revision":7}"#
        let member = try decoder.decode(OpenapiMember.self, from: Data(memberWire.utf8))
        let parent: any OpenapiPrincipal = member
        let adminWire = #"{"kind":"admin","tenant-key":"tenant","revision":7}"#
        let admin = try decoder.decode(OpenapiAdmin.self, from: Data(adminWire.utf8))
        #expect(member.id.kind == "member")
        #expect(String(describing: identity(member)) == "member:tenant:7")
        #expect(String(describing: parent.id) == "member:tenant:7")
        #expect(String(describing: identity(admin)) == "admin:tenant:7")
        """.trimIndent()
      } else {
        ""
      }
    Files.createDirectories(compiler.testsDir)
    Files.writeString(
      compiler.testsDir.resolve("IdentityTests.swift"),
      """
      import Foundation
      import SundayGenTest
      import Testing

      @Test func schemaOverridesDetermineIdentity() throws {
        func identity<Model: Identifiable>(_ model: Model) -> Model.ID { model.id }
        func requireSendableIdentity<Model: Sendable & Identifiable>(_ model: Model) where Model.ID: Sendable {}
        func isIdentifiable(_ type: Any.Type) -> Bool { type is any Identifiable.Type }
        let encoder = JSONEncoder()
        let decoder = JSONDecoder()

      ${assertions.prependIndent("  ")}
      ${hierarchyAssertion.prependIndent("  ")}
      }
      """.trimIndent(),
    )
    assertTrue(compileAndTestGeneratedFiles(compiler))
  }

  @ParameterizedTest
  @ValueSource(
    strings = ["[tenant-key, missing]", "[tenant-key, tenant-key]", "[]", "[tenant-key, 7]", "' '", "123"],
  )
  fun `rejects malformed identity overrides`(
    override: String,
    @TempDir directory: Path,
  ) {
    val source = writeSource(directory, "openapi", override)
    val error =
      assertThrows(GenerationException::class.java) {
        val api = GeneratedApiIrExporter().export(source.toUri())
        SwiftSundayIrGenerator(api, SwiftTypeRegistry(emptySet()), swiftSundayTestOptions).generateServiceTypes()
      }
    assertTrue(error.message.orEmpty().contains("OpenapiRecord"), error.message)
  }

  @Test
  fun `event envelope and cases use the discriminator in their identities`(
    compiler: SwiftCompiler,
    @ResourceUri("asyncapi/ir/typed-event-envelope.yaml") source: URI,
  ) {
    val api = GeneratedApiIrExporter().export(source)
    val models =
      api.models.map { model ->
        if (model.name == "EventEnvelope") {
          model.copy(
            properties = model.properties.map { if (it.name == "id") it.copy(name = "sequence") else it },
            swiftIdentity = GeneratedSwiftIdentity(true, listOf("type", "sequence")),
          )
        } else {
          model
        }
      }
    val registry = SwiftTypeRegistry(emptySet())
    SwiftSundayIrGenerator(api.copy(models = models), registry, swiftSundayTestOptions).generateServiceTypes()
    assertTrue(compileTypes(compiler, registry.buildTypes()))

    val envelope = CompiledGeneratedSources.source(GeneratedCodeLanguage.Swift, "EventEnvelope.swift")
    val identityExpression = "return .init(type: self.type, sequence: self.sequence)"
    val identityDeclaration = "public struct Id : Hashable, CustomStringConvertible, Sendable"
    assertEquals(3, envelope.split(identityExpression).size - 1, envelope)
    assertEquals(3, envelope.split(identityDeclaration).size - 1, envelope)
  }

  @ParameterizedTest
  @CsvSource(
    "enum, without a generated object type",
    "external, without a generated object type",
    "nested, reserved by Identifiable",
    "non-hashable, requires a known Hashable type",
  )
  fun `rejects unsupported Swift identity annotations`(
    scenario: String,
    diagnostic: String,
    @TempDir directory: Path,
  ) {
    val source = writeSource(directory, "openapi")
    val api = GeneratedApiIrExporter().export(source.toUri())
    val model = api.models.single { it.name == "OpenapiRecord" }
    val models =
      when (scenario) {
        "enum" -> listOf(model.copy(kind = GeneratedModel.Kind.ENUM, properties = emptyList(), values = listOf("one")))
        "external" -> listOf(model.copy(targets = mapOf("swift" to GeneratedTarget(typeName = "Foundation.URL"))))
        "nested" ->
          listOf(
            model,
            GeneratedModel(
              name = "RecordNestedId",
              kind = GeneratedModel.Kind.ENUM,
              source = model.source,
              values = listOf("one"),
              nested = GeneratedNestedType(enclosedIn = GeneratedTypeRef.named(model.name), name = "Id"),
            ),
          )
        else ->
          listOf(
            model.copy(
              properties =
                model.properties.map {
                  if (it.name == "revision") it.copy(type = GeneratedTypeRef.named("Revision")) else it
                },
            ),
            GeneratedModel(
              name = "Revision",
              kind = GeneratedModel.Kind.OBJECT,
              source = model.source,
              properties = listOf(GeneratedModelProperty("value", GeneratedTypeRef.scalar("integer"))),
            ),
          )
      }
    val error =
      assertThrows(GenerationException::class.java) {
        SwiftSundayIrGenerator(api.copy(models = models), SwiftTypeRegistry(emptySet()), swiftSundayTestOptions)
          .generateServiceTypes()
      }
    assertTrue(error.message.orEmpty().contains("OpenapiRecord"), error.message)
    assertTrue(error.message.orEmpty().contains(diagnostic), error.message)
  }

  private fun writeSource(
    directory: Path,
    kind: String,
    override: String = "[revision, tenant-key]",
  ): Path {
    val prefix = kind.replaceFirstChar(Char::uppercase)
    if (kind == "raml") {
      requireNotNull(javaClass.getResourceAsStream("/sunday.raml")).use { library ->
        Files.copy(library, directory.resolve("sunday.raml"))
      }
      return Files.writeString(
        directory.resolve("identity.raml"),
        """
        #%RAML 1.0
        title: RAML identity
        (sunday.apiId): swiftIdentity
        uses:
          sunday: sunday.raml
        types:
          ${prefix}Single:
            (sunday.swiftIdentifiable): true
            properties: { recordId: string }
          ${prefix}Direct:
            (sunday.swiftIdentifiable): [id]
            properties: { id: string }
          ${prefix}Disabled:
            (sunday.swiftIdentifiable): false
            properties: { id: string }
          ${prefix}Default:
            properties: { id: string }
          ${prefix}Record:
            (sunday.swiftIdentifiable): $override
            (sunday.swiftIdentifiableSeparator): '${separator(kind)}'
            (sunday.swiftIdentifiableNilValue): '${nilValue(kind)}'
            properties:
              tenant-key: string
              revision?: integer
              label: string
        """.trimIndent(),
      )
    }
    val header =
      if (kind == "openapi") {
        """
        openapi: 3.1.0
        info: {title: OpenAPI identity, version: '1.0'}
        x-sunday-apiId: swiftIdentity
        paths: {}
        """.trimIndent()
      } else {
        """
        asyncapi: 3.0.0
        info: {title: AsyncAPI identity, version: '1.0'}
        x-sunday-apiId: swiftIdentity
        channels: {}
        """.trimIndent()
      }
    val textOptions =
      listOfNotNull(
        separator(kind)?.let { "x-sunday-swift-identifiable-separator: '$it'" },
        nilValue(kind)?.let { "x-sunday-swift-identifiable-nil-value: '$it'" },
      ).joinToString("") { "$it\n              " }
    val hierarchy =
      if (kind == "openapi") {
        """
        OpenapiPrincipal:
          type: object
          x-sunday-swift-identifiable: [kind, tenant-key, revision]
          required: [kind, tenant-key, revision]
          properties:
            kind: {type: string}
            tenant-key: {type: string}
            revision: {type: integer}
          discriminator:
            propertyName: kind
            mapping:
              member: '#/components/schemas/OpenapiMember'
              admin: '#/components/schemas/OpenapiAdmin'
        OpenapiMember:
          allOf:
            - {${'$'}ref: '#/components/schemas/OpenapiPrincipal'}
            - {type: object, properties: {label: {type: string}}}
        OpenapiAdmin:
          allOf:
            - {${'$'}ref: '#/components/schemas/OpenapiPrincipal'}
            - {type: object, properties: {level: {type: integer}}}
        """.trimIndent().prependIndent("    ")
      } else {
        ""
      }
    return Files.writeString(
      directory.resolve("$kind.yaml"),
      header +
        "\n" +
        """
        components:
          schemas:
            ${prefix}Single:
              type: object
              x-sunday-swift-identifiable: [recordId]
              x-sunday-swift-identifiable-separator: '/'
              x-sunday-swift-identifiable-nil-value: 'missing'
              required: [recordId]
              properties: { recordId: {type: string} }
            ${prefix}Direct:
              type: object
              x-sunday-swift-identifiable: [id]
              required: [id]
              properties: { id: {type: string} }
            ${prefix}Disabled:
              type: object
              x-sunday-swift-identifiable: false
              required: [id]
              properties: { id: {type: string} }
            ${prefix}Default:
              type: object
              required: [id]
              properties: { id: {type: string} }
            ${prefix}Record:
              type: object
              x-sunday-swift-identifiable: $override
              ${textOptions}required: [tenant-key, label]
              properties:
                tenant-key: {type: string}
                revision: {type: integer}
                label: {type: string}
            ${prefix}RecordAlias:
              ${'$'}ref: '#/components/schemas/${prefix}Record'
            ${prefix}DisabledAlias:
              ${'$'}ref: '#/components/schemas/${prefix}Disabled'
        """.trimIndent() +
        "\n" +
        hierarchy,
    )
  }

  private fun separator(kind: String): String? =
    when (kind) {
      "raml" -> "/"
      "asyncapi" -> "|"
      else -> null
    }

  private fun nilValue(kind: String): String? =
    when (kind) {
      "raml" -> "unspecified"
      "asyncapi" -> "missing"
      else -> null
    }
}

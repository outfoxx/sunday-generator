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

package io.outfoxx.sunday.generator.swift.utils

import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.DeclaredTypeName

/** Symbols and validation emitters shared by models in one Swift generation. */
internal class SwiftModelRuntime(
  val module: String,
) {
  fun type(name: String): DeclaredTypeName = DeclaredTypeName(module, name)

  val problem = type("Problem")
  val qualifiedProblem = DeclaredTypeName.qualifiedTypeName("$module.Problem")
  val genericProblem = type("GenericProblem")
  val problemDecoding = type("ProblemDecoding")
  val descriptionBuilder = type("DescriptionBuilder")
  val anyPatchOp = type("AnyPatchOp")
  val updateOp = type("UpdateOp")
  val patchOp = type("PatchOp")

  val numericHelper = CodeBlock.of("typealias _SundayValidationNumber = %T\n", type("ModelValidationNumber"))
  val valueConstraints = SwiftValueConstraints(this)
  val validation = SwiftModelValidation(this)
}

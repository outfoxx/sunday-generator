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

package io.outfoxx.sunday.generator.kotlin.tools

import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.net.URLClassLoader

/** Guards the test worker's provider class-loader lifetime and namespace isolation. */
@Tag("kotlin")
class NativeBeanValidationTest {
  @Test
  fun `generated model loaders reuse the isolated provider for their namespace`() {
    fun providerClass(namespace: String): Class<*> =
      URLClassLoader(emptyArray(), javaClass.classLoader).use { modelLoader ->
        withNativeBeanValidation(namespace, modelLoader) {
          Thread.currentThread().contextClassLoader.loadClass("org.hibernate.validator.HibernateValidator")
        }
      }

    val javax = providerClass("javax")
    val jakarta = providerClass("jakarta")
    assertNotSame(javax, jakarta)
    assertSame(javax, providerClass("javax"))
    assertSame(jakarta, providerClass("jakarta"))
  }
}

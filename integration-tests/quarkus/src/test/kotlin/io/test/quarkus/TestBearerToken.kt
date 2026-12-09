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

package io.test.quarkus

import io.smallrye.jwt.build.Jwt
import java.security.KeyFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

/** Signs a bearer credential with the integration fixture's key and configured issuer. */
internal fun testBearerToken(
  user: String,
  scopes: String = "",
): String {
  // This private key is a public test fixture and is never used outside these integration tests.
  val pem =
    ResourceAdapterTest::class.java
      .getResource("/private-test-key.pem")!!
      .readText()
      .replace("-----BEGIN PRIVATE KEY-----", "")
      .replace("-----END PRIVATE KEY-----", "")
      .replace(Regex("\\s"), "")
  val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)))
  return Jwt
    .issuer("https://issuer.test")
    .subject("subject-$user")
    .claim("preferred_username", user)
    .claim("scope", scopes)
    .groups(setOf("user"))
    .sign(key)
}

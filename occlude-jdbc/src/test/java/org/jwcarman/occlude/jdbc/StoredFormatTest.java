/*
 * Copyright © 2026 James Carman
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jwcarman.occlude.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.jwcarman.codec.crypto.JceDataKeyProvider;
import org.jwcarman.codec.jackson.JacksonCodecFactory;
import org.jwcarman.specular.TypeRef;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bytes that codec 0.10.0 wrote, the version that Occlude 0.1.0 and 0.2.0 stored values with.
 *
 * <p>The stored format is a baseline. If a new version of codec fails here, stores that exist
 * cannot be read, or their commitments stop matching. Do not change the expected bytes to make it
 * pass.
 */
@DisplayNameGeneration(ReplaceUnderscores.class)
class StoredFormatTest {

  /** "custody", encrypted under a key of 32 zero bytes with the identifier "k1". */
  private static final String ENVELOPE =
      "c0dc014a43010100026b310029014394675f3d133d38ac8bc583b196c50e574421454c1b3c2a5393"
          + "dbbe51359e7ef6ea2f91294b578c858dcbf5a5649380dcf5c01f0129587d6defaca8da059584e891"
          + "5006775415f0766081";

  @Test
  void an_envelope_that_a_release_wrote_still_opens() {
    var keys = new JceDataKeyProvider("k1", Map.of("k1", new SecretKeySpec(new byte[32], "AES")));

    byte[] plaintext = JdbcStorageConfig.pipeline(keys).decode(HexFormat.of().parseHex(ENVELOPE));

    assertThat(plaintext).asString(StandardCharsets.UTF_8).isEqualTo("custody");
  }

  @Test
  void a_label_is_still_written_as_the_same_bytes() {
    Map<String, String> label = new LinkedHashMap<>();
    label.put("tenant", "t1");
    label.put("alpha", "2");
    var codec =
        new JacksonCodecFactory(JsonMapper.builder().build())
            .create(TypeRef.mapOf(TypeRef.of(String.class), TypeRef.of(String.class)));

    byte[] written = codec.encode(label);

    assertThat(written)
        .asString(StandardCharsets.UTF_8)
        .isEqualTo("{\"tenant\":\"t1\",\"alpha\":\"2\"}");
  }
}

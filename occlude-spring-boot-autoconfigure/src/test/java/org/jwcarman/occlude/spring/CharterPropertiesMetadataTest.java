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
package org.jwcarman.occlude.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.beans.BeanInfo;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The metadata that an IDE completes {@code occlude.*} from.
 *
 * <p>It is written by hand: since JDK 23, javac does not run an annotation processor that it only
 * finds on the class path, so Spring Boot's processor generated nothing and nothing failed.
 */
@DisplayName("The configuration metadata")
class CharterPropertiesMetadataTest {

  /** A property as {@link CharterProperties} declares it. */
  private record Declared(Type type, Object defaultValue) {}

  @Test
  @DisplayName("lists every property, and no other")
  void listsEveryProperty() throws Exception {
    assertThat(described().keySet()).isEqualTo(declared().keySet());
  }

  @Test
  @DisplayName("gives each property its type and a description")
  void givesTypesAndDescriptions() throws Exception {
    Map<String, JsonNode> described = described();

    declared()
        .forEach((name, property) -> {
          JsonNode entry = described.get(name);
          assertThat(entry.get("type").asString()).as(name).isEqualTo(typeName(property.type()));
          assertThat(entry.get("description").asString()).as(name).isNotBlank();
        });
  }

  @Test
  @DisplayName("gives the default that the code has, and none where there is none")
  void givesDefaults() throws Exception {
    Map<String, JsonNode> described = described();

    declared()
        .forEach((name, property) -> {
          JsonNode listed = described.get(name).get("defaultValue");
          Object actual = property.defaultValue();
          if (actual == null || actual instanceof Map<?, ?>) {
            assertThat(listed).as(name).isNull();
          } else {
            assertThat(listed.asString()).as(name).isEqualTo(actual.toString());
          }
        });
  }

  private static Map<String, JsonNode> described() throws IOException {
    try (InputStream in =
        CharterProperties.class.getResourceAsStream(
            "/META-INF/spring-configuration-metadata.json")) {
      assertThat(in).as("the metadata resource").isNotNull();
      Map<String, JsonNode> byName = new TreeMap<>();
      for (JsonNode property : JsonMapper.builder().build().readTree(in).get("properties")) {
        byName.put(property.get("name").asString(), property);
      }
      return byName;
    }
  }

  private static Map<String, Declared> declared() throws Exception {
    Map<String, Declared> byName = new TreeMap<>();
    collect("occlude", new CharterProperties(), byName);
    return byName;
  }

  /** A property with a setter is one to set; one without holds a nested group. */
  private static void collect(String prefix, Object bean, Map<String, Declared> byName)
      throws Exception {
    for (PropertyDescriptor property : propertiesOf(bean)) {
      String name = prefix + "." + kebab(property.getName());
      Object value = property.getReadMethod().invoke(bean);
      if (property.getWriteMethod() == null) {
        collect(name, value, byName);
      } else {
        byName.put(name, new Declared(property.getReadMethod().getGenericReturnType(), value));
      }
    }
  }

  private static PropertyDescriptor[] propertiesOf(Object bean) throws IntrospectionException {
    BeanInfo info = Introspector.getBeanInfo(bean.getClass(), Object.class);
    return info.getPropertyDescriptors();
  }

  private static String typeName(Type type) {
    return type instanceof Class<?> c
        ? ClassUtils.resolvePrimitiveIfNecessary(c).getName()
        : type.getTypeName().replace(", ", ",");
  }

  private static String kebab(String name) {
    return name.replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
  }
}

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
package org.jwcarman.occlude;

import static java.util.Optional.ofNullable;

import java.util.Locale;
import java.util.Objects;
import org.jwcarman.specular.TypeRef;

/**
 * A type this store keeps, and the name it is kept under.
 *
 * <p>Two things that must agree, carried together so they cannot drift. The Java type says how to
 * decode a value; the name is what gets written beside it and compared on the way out.
 *
 * <p><b>The name is not the class name</b>, and that is the point. A stored name is permanent: it
 * is on every row already written, so it has to survive the refactors a class does not. Rename the
 * record, move it to another package, split the module -- the name stays and everything already
 * stored is still readable. Change the name and you have orphaned every row carrying the old one,
 * which is a migration and not a preference.
 *
 * <p>Declare one wherever it reads best: {@link #of(Class)} derives the name from the class -- or
 * its {@link OccludedName} -- and {@link #of(String, Class)} says it plainly. Either way the
 * charter sees every type that reaches a portal and refuses two of them wanting one name, so the
 * check does not depend on which you chose.
 *
 * <p>A primitive is refused: declare {@code Integer}, not {@code int}. A stored value is an object,
 * and the store checks each one against the class it was declared as, which no object is an
 * instance of when that class is primitive.
 *
 * <p>Holding one grants nothing -- it names a type, it does not open a portal -- and a mismatched
 * pairing gains nothing either. A reader still only reaches names its sink declared and its store
 * recorded, so the worst a wrong pairing does is fail to decode something you could already read.
 *
 * @param name what values of this type are written down as
 * @param type how to decode one
 * @param <T> the Java type
 */
public record OccludedType<T>(String name, TypeRef<T> type) {

  /**
   * A type written down under this name.
   *
   * @param name what values of this type are written down as, never blank
   * @param type how to decode one, never a primitive
   */
  public OccludedType {
    Objects.requireNonNull(name, "a type needs a name");
    Objects.requireNonNull(type, "a type needs to say how to decode one");
    if (name.isBlank()) {
      throw new IllegalArgumentException("a type's name cannot be blank");
    }
    if (type.rawClass().isPrimitive()) {
      throw new IllegalArgumentException(
          "'" + name + "' is declared as " + type.rawClass() + "; declare its wrapper instead");
    }
  }

  /**
   * A named type.
   *
   * @param name what values of this type are written down as, never blank
   * @param type the class to decode to, never a primitive
   * @param <T> the Java type
   * @return the named type
   */
  public static <T> OccludedType<T> of(String name, Class<T> type) {
    return new OccludedType<>(name, TypeRef.of(type));
  }

  /**
   * A named type, for a generic container.
   *
   * @param name what values of this type are written down as, never blank
   * @param type how to decode one, never a primitive
   * @param <T> the Java type
   * @return the named type
   */
  public static <T> OccludedType<T> of(String name, TypeRef<T> type) {
    return new OccludedType<>(name, type);
  }

  /**
   * A type naming itself: {@link OccludedName} if it carries one, otherwise its kebab-cased simple
   * name.
   *
   * <p>{@code DisputeClaim} becomes {@code dispute-claim}, {@code Last4} becomes {@code last4}, and
   * a nested {@code Domain.Invoice} becomes {@code invoice} -- the enclosing type is dropped, which
   * is why two nested types with the same simple name collide, and are refused when they reach a
   * portal.
   *
   * <p>Convenient, and a little fragile: a name derived from a class name changes when the class is
   * renamed, and a stored name is permanent. Say the name yourself for anything you expect to
   * outlive a refactor.
   *
   * @param type the class to name, never null or a primitive
   * @param <T> the Java type
   * @return the named type
   */
  public static <T> OccludedType<T> of(Class<T> type) {
    Objects.requireNonNull(type, "a type must not be null");
    var typeName =
        ofNullable(type.getAnnotation(OccludedName.class))
            .map(OccludedName::value)
            .orElseGet(() -> kebab(type.getSimpleName()));
    return new OccludedType<>(typeName, TypeRef.of(type));
  }

  /** Splits where a reader would, including at the end of an acronym. */
  private static String kebab(String simpleName) {
    // Zero-width boundaries rather than captured groups: nothing to backtrack over.
    return simpleName
        .replaceAll("(?<=[A-Z])(?=[A-Z][a-z])", "-")
        .replaceAll("(?<=[a-z0-9])(?=[A-Z])", "-")
        .toLowerCase(Locale.ROOT);
  }

  @Override
  public String toString() {
    return name;
  }
}

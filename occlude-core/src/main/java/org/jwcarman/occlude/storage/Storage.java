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
package org.jwcarman.occlude.storage;

import com.fasterxml.uuid.Generators;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.jwcarman.specular.TypeRef;

/**
 * Where a store keeps things.
 *
 * <p><b>Storage only.</b> No policy lives here: the gate, the axes, the registries and the audit
 * are decided once in {@code Gate} and shared by every implementation. A second copy of a security
 * decision is a second chance to get it wrong, and the two would drift.
 *
 * <p><b>The engine's, not the application's.</b> Nothing here asks a ceiling or writes a line on
 * its own behalf: {@link #value} hands over whatever it holds to whoever calls it, because the
 * portal calling it already decided and recorded. Code holding a store has every value in it and
 * leaves no trace, so a store is bound to a charter and handed to nothing else. What operating one
 * needs belongs on a view that reads no value, as {@code JdbcStorage.integrity()} is.
 *
 * <p>An implementation must be safe to use from several threads.
 */
public interface Storage {

  /**
   * Keeps a value, and the record that it was kept, as one indivisible act.
   *
   * <p>Together on purpose. Written separately, a failure between them leaves either a value
   * nothing accounts for or an account of a value that does not exist, and the second is worse: it
   * is evidence of something that never happened.
   *
   * @param id the value's identifier
   * @param value what to keep
   * @param entry the record that it was kept
   */
  void put(String id, StoredValue value, AuditRecord entry);

  /**
   * Keeps a record of something that stored no value: a read, a question, anything refused.
   *
   * <p>Most of the trail is this. A refusal produces no value at all, and refusals are what an
   * auditor came to look at.
   *
   * @param entry the record to keep
   */
  void append(AuditRecord entry);

  /**
   * The label, the lineage and what it was stored as -- without decoding the value.
   *
   * @param id the value's identifier
   * @return its metadata, or empty if none is held
   */
  Optional<StoredMetadata> metadata(String id);

  /**
   * The value, decoded as the caller says it is.
   *
   * <p>Only ever called once {@link #metadata} has confirmed the stored type name matches, so the
   * type here is a verified fact rather than a claim being trusted.
   *
   * @param <T> the type the value is decoded as
   * @param id the value's identifier
   * @param type the type to decode it as
   * @return the value, or empty if none is held
   */
  <T> Optional<T> value(String id, TypeRef<T> type);

  /**
   * Several labels at once, for an operation reading several values.
   *
   * <p>A fold over ten parents was ten round trips before this, then ten more for the values. The
   * default keeps that behaviour so an implementation need not care; a durable one should.
   *
   * <p>Ids it is not holding are simply absent from the result, which is what lets one missing
   * parent be reported without a second lookup to find out which.
   *
   * @param ids the identifiers to look up
   * @return the metadata of those held, keyed by identifier
   */
  default Map<String, StoredMetadata> metadata(List<String> ids) {
    Map<String, StoredMetadata> found = new LinkedHashMap<>();
    for (String id : ids) {
      metadata(id).ifPresent(entry -> found.put(id, entry));
    }
    return found;
  }

  /**
   * Several values at once, each read as the type its caller expects.
   *
   * <p>Separate from {@link #metadata(java.util.List)} on purpose, and called after it. A label is
   * checked before a payload is decrypted, so a read that is going to be refused never decrypts
   * anything -- merging the two would be one fewer round trip and one more place plaintext exists.
   *
   * @param wanted the identifiers to read, each with the type to read it as
   * @return the values of those held, keyed by identifier
   */
  default Map<String, Object> values(Map<String, TypeRef<?>> wanted) {
    Map<String, Object> found = new LinkedHashMap<>();
    wanted.forEach((id, type) -> value(id, type).ifPresent(value -> found.put(id, value)));
    return found;
  }

  /**
   * A fresh identifier for a value nobody has seen yet.
   *
   * <p>Time-ordered, because this is the primary key of the table values are kept in: a random
   * identifier scatters every insert across the index, while a v7 appends near the last one.
   *
   * <p><b>It discloses when the value was created</b>, to the millisecond, and an occluded
   * reference is the one thing here designed to travel -- into a log, into another service, to a
   * model. That is a real disclosure, and the reason this is a method rather than a constant: an
   * application that would rather leak nothing overrides it and pays for the scattered index
   * instead.
   *
   * <p>74 bits of randomness either way, which is what keeps one unguessable.
   *
   * @return an identifier no value has yet
   */
  default String freshId() {
    return "occ_" + Generators.timeBasedEpochGenerator().generate();
  }

  /**
   * Whether a value is held under this identifier.
   *
   * @param id the value's identifier
   * @return true if it is held
   */
  boolean contains(String id);

  /**
   * Removes a value and everything derived from it, however deeply.
   *
   * <p>"Erase this customer" is a reachability question, which is why lineage is kept. A derived
   * value is made of its parents, so leaving descendants behind after erasing a root leaves the
   * data that was asked to be gone.
   *
   * <p>Reports the identifiers rather than a count, because the trail has to name what it
   * destroyed. A row cannot attest to its own existence: once it is deleted, a column on it is
   * deleted too, so the only way anything can later tell a lawful erasure from a quiet one is if
   * the erasure wrote down what it took.
   *
   * <p>Takes the line to write for each value rather than leaving the caller to write them
   * afterwards, because the two have to commit together. An erasure whose deletes land and whose
   * lines do not has destroyed values the trail never says were destroyed -- which is exactly what
   * an out-of-band deletion looks like, so the verifier reports tampering on a system nobody
   * attacked, and there is no second attempt that can repair it: the values are already gone, so
   * erasing again finds nothing and writes nothing.
   *
   * @param root the identifier of the value to remove
   * @param lineFor the record to write for a value that was removed, called once per value
   * @return the values removed, the root included, in no particular order
   */
  List<String> erase(String root, Function<String, AuditRecord> lineFor);
}

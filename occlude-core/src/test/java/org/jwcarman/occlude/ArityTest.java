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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.jwcarman.occlude.lattice.Axis;
import org.jwcarman.occlude.lattice.Ceiling;
import org.jwcarman.occlude.lattice.Constraint;
import org.jwcarman.occlude.lattice.Label;
import org.jwcarman.occlude.storage.AuditRecord;
import org.jwcarman.occlude.storage.MemoryStorage;
import org.jwcarman.occlude.storage.Storage;
import org.jwcarman.occlude.storage.StoredMetadata;
import org.jwcarman.occlude.storage.StoredValue;
import org.jwcarman.specular.TypeRef;

/**
 * A fold reads many values of one type; a derivation reads exactly one.
 *
 * <p>Arity is part of the type now, so the mismatch this used to guard at runtime cannot be written
 * at all. What is left worth asserting is the boundary a fold still has to decide: none is a
 * refusal, because nothing having arrived is data, not a mistake in the caller.
 */
@DisplayName("Arity")
class ArityTest {

  interface Value {}

  record Note(String text) implements Value {}

  /** Declared once. Nothing special about it: a name and how to decode one. */
  private static final OccludedType<Note> NOTE = OccludedType.of(Note.class);

  private static final Axis<String> TENANT = Axis.matching("tenant");

  private final DefaultCharter config = new DefaultCharter(TENANT);

  private final Occlude<Note> notes = config.source("notes", NOTE, ctx -> Label.of(TENANT, "acme"));

  private final Fold<Note, Note> joined =
      config.fold(
          "join",
          NOTE,
          NOTE,
          parts -> new Note(parts.stream().map(Note::text).reduce("", String::concat)),
          d -> d.accepting(ctx -> Ceiling.of(TENANT, Constraint.any())));

  private final MemoryStorage storage = new MemoryStorage();

  {
    config.bind(Bindings.of(storage).withoutIdentity());
  }

  private final Occluded<Note> first = notes.occlude(new Note("a"));
  private final Occluded<Note> second = notes.occlude(new Note("b"));

  @Test
  @DisplayName("of one is fine for a fold, which is what folding over one value means")
  void one_is_fine_for_a_fold() {
    assertThat(joined.fold(List.of(first)).succeeded()).isTrue();
  }

  @Test
  @DisplayName("of several is what a fold is for")
  void several_is_what_a_fold_is_for() {
    assertThat(joined.fold(List.of(first, second)).succeeded()).isTrue();
  }

  @Test
  @DisplayName("of none is a refusal, not a bug: an empty list is data, not a mistake")
  void none_is_a_refusal() {
    assertThat(joined.fold(List.of()).value()).isEmpty();
  }

  @Test
  @DisplayName("carries the join of every parent's label")
  void carries_the_join_of_every_parents_label() {
    Occluded<Note> result = joined.fold(List.of(first, second)).orThrow();

    assertThat(Stored.label(storage, result.id())).isEqualTo(Label.of(TENANT, "acme"));
  }

  /**
   * A fold over many parents is two reads, not two per parent.
   *
   * <p>It used to be one round trip for each parent's label and another for each parent's value, so
   * ten parents meant twenty. Labels are fetched together, every ceiling is checked against them,
   * and only then are the values that survived read -- which is both fewer trips and the same order
   * of operations: nothing decrypts before a label has been looked at.
   */
  @Test
  @DisplayName("reads many parents in two goes rather than two each")
  void reads_many_parents_in_two_goes() {
    AtomicInteger reads = new AtomicInteger();
    Counting counting = new Counting(reads);
    DefaultCharter counted = new DefaultCharter(TENANT);
    Occlude<Note> intake = counted.source("notes", NOTE, ctx -> Label.of(TENANT, "acme"));
    Fold<Note, Note> joinAll =
        counted.fold(
            "notes.join",
            NOTE,
            NOTE,
            parts -> new Note(parts.size() + " notes"),
            d -> d.accepting(Ceiling.of(TENANT, Constraint.atMost("acme"))));
    counted.bind(Bindings.of(counting).withoutIdentity());

    List<Occluded<Note>> parents = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      parents.add(intake.occlude(new Note("note " + i)));
    }
    reads.set(0);

    assertThat(joinAll.fold(parents).value()).isPresent();
    assertThat(reads.get()).isEqualTo(2);
  }

  /** A storage that counts the trips a read takes, and otherwise keeps everything in memory. */
  private static final class Counting implements Storage {

    private final MemoryStorage kept = new MemoryStorage();
    private final AtomicInteger reads;

    private Counting(AtomicInteger reads) {
      this.reads = reads;
    }

    @Override
    public Map<String, StoredMetadata> metadata(List<String> ids) {
      reads.incrementAndGet();
      return kept.metadata(ids);
    }

    @Override
    public Map<String, Object> values(Map<String, TypeRef<?>> wanted) {
      reads.incrementAndGet();
      return kept.values(wanted);
    }

    @Override
    public void put(String id, StoredValue value, AuditRecord entry) {
      kept.put(id, value, entry);
    }

    @Override
    public void append(AuditRecord entry) {
      kept.append(entry);
    }

    @Override
    public Optional<StoredMetadata> metadata(String id) {
      reads.incrementAndGet();
      return kept.metadata(id);
    }

    @Override
    public <T> Optional<T> value(String id, TypeRef<T> type) {
      reads.incrementAndGet();
      return kept.value(id, type);
    }

    @Override
    public boolean contains(String id) {
      return kept.contains(id);
    }

    @Override
    public List<String> erase(String root, Function<String, AuditRecord> lineFor) {
      return kept.erase(root, lineFor);
    }
  }
}

# Changelog

All notable changes to this project are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Breaking changes

- **`TypeRef` is now `org.jwcarman.specular.TypeRef`.** codec 0.11.0 moved it there, and it is in the
  signatures of `OccludedType` and `Storage`. Change the import from `org.jwcarman.codec.TypeRef`, and
  change `getType()` to `type()`. Code that only calls `OccludedType.of(name, Type.class)` does not
  change.
- **A value is stored as the type that you declared for it.** If you occlude an instance of a subclass,
  Jackson does not write the fields that the subclass adds, unless the type has type information such
  as `@JsonTypeInfo`. Those fields were already lost when the value was read. Now they are also not in
  the store.

### Fixed

- **A generic type with polymorphic elements can now be read back.** Before, a `List<Shape>` was
  stored without the kind of each `Shape`, so a reveal failed. Values that an earlier release stored
  this way stay unreadable, because the kind was never written.

### Added

- **IDE completion for the `occlude.*` properties.** The starter's jar now carries Spring Boot's
  configuration metadata, with each property's type, default and description. Releases 0.1.0 and
  0.2.0 were built to have it but did not: since JDK 23, `javac` does not run an annotation
  processor that it only finds on the class path.
- **An SBOM for each module, and build provenance for each release.** A CycloneDX file sits beside
  each jar on Maven Central. The provenance shows which commit and workflow built the release.

### Changed

- **codec 0.12.0** (from 0.10.0). The stored format does not change: a test opens an envelope that
  codec 0.10.0 wrote. No migration is necessary.
- **Spring Boot 4.2.1** (from 4.1.1), and PostgreSQL driver 42.7.14 in the tests.
- **`occlude-bom` does not pin Jackson.** codec 0.12.0 brings Jackson 3.1.9, which has the fixes that
  the pin was for. If your application uses Spring Boot 4.1.1 or earlier, Boot can still select an
  affected version. Upgrade Boot, or import `tools.jackson:jackson-bom` yourself.
- **The build uses `org.jwcarman:oss-parent`**, the parent that the other jwcarman libraries share.
  Each module now declares every dependency that its own code uses. `occlude-spring-boot-autoconfigure`
  declares `slf4j-api`, which it always needed.
- **The manifest says "portal", not "door".** The lines that report a charter with no sources and
  no unreachable portals now use the word that the docs and the types use.
- **The example application reads roles from `X-Roles` and grants capabilities.** It turns the
  `approver` role into the `approves-disputes` capability, and its portals ask about the
  capability. The `X-Role` header is gone.

### Documentation

- **The erasure in Getting Started checks the tenant.** The example asked only for a capability, so a
  compliance officer of one tenant could erase the values of another. If you copied it, add the check
  on the label. Occlude itself does not change.
- **The erasure and inspection examples name every axis.** Without the integrity axis, they refused
  every value that has one.
- **Imports in the main examples,** a call to `derive`, and how to send an occluded reference as JSON.
- **The limits page names four more things that Occlude does not do:** expiry, search over stored
  values, relabel of a stored value, and a masking annotation. Each says what to do instead.
- **Give a ceiling a capability, not a role**, in the Spring guide. It replaces "Several roles: give
  the ceiling a capability" and states the rule for every case: the provider turns the identity
  system's roles into capabilities, and each ceiling asks about a capability. Every example in the
  docs now does this.
- **"Portal", everywhere.** The docs and the javadoc called a portal a "door" about as often as a
  "portal". They now say "portal", and "sink" where a sentence is about a sink and the `Reveal` that
  it hands back.

## [0.2.0] - 2026-10-03

### Breaking changes

- **A function that throws is `FAILED`, not a decline.** `Derived.Reason` and `Answer.Reason` each
  gain `FAILED`. It is the reason when a derivation's or a query's own function throws after it is
  handed the plaintext. Before, a derivation gave `DECLINED` and a query gave `NOT_AVAILABLE_HERE`,
  so a fault looked like a decision until someone read the record.
  - Migration: if you switch over `Derived.Reason` or `Answer.Reason` with no `default`, add a case
    for `FAILED`. If you treat `DECLINED` or `NOT_AVAILABLE_HERE` as "the function threw", match on
    `FAILED` instead.
  - Lines already in the record keep the reason that they were written with. Nothing stored
    changes.
- **Every refused line gives a code.** Five kinds of refused line gave prose as their reason. They
  now give a code, and the prose is in the detail:

  | Refusal | Before | Now |
  |---|---|---|
  | Erasure of a value nobody holds | `no such value` | `NO_SUCH_VALUE` |
  | Erasure that its policy did not permit | `not permitted to erase` | `NOT_PERMITTED` |
  | Source that could not label a value | `the source could not say how to label this` | `SOURCE_CANNOT_LABEL` |
  | Label that leaves a required axis unsaid | `the label leaves a required axis unsaid` | `INCOMPLETE_LABEL` |
  | Derivation whose result could not be written | `could not be written` | `NO_SUCH_VALUE` |

  - Migration: change any query or alert that matches the old text.
  - Lines written before keep what they said, and their signatures stay valid.

### Added

- **Refusal events.** A `RefusalListener` on `Bindings.onRefusal(...)` is told of every refusal,
  after its line is in the record. The `RefusalEvent` carries the time, the operation, the portal,
  the reason as a `RefusalReason`, the value id and the access context. It never carries the value,
  the label, the detail or an exception. A listener that throws changes nothing.
  `RefusalListener.async(Executor)` moves the work off the request thread.
- **The Spring starter publishes each refusal as an application event**, synchronously. Add
  `@Async` to a listener that does slow work. Use `@EventListener`, not
  `@TransactionalEventListener`: if the caller's transaction rolls back, a transactional listener
  does not run, but the line stays in the record. A `RefusalListener` bean of your own replaces the
  starter's.
- **`RefusalReason`**, an enum of every code that a refused line can give.

### Changed

- **The BOM pins Jackson 3.1.7.** `occlude-bom` now imports `tools.jackson:jackson-bom` 3.1.7.
  Spring Boot 4.1.1 manages 3.1.5, and `jackson-databind` below 3.1.6 has CVE-2026-68497,
  CVE-2026-83557 and CVE-2026-19032. Import `occlude-bom` before `spring-boot-dependencies`, or
  Boot's version wins. To choose another version, import your own `jackson-bom` before
  `occlude-bom`. See Getting Started.

### Documentation

- **Refusal events** in the Spring guide, with an `@Async` listener and a listener that logs.
- **Several roles: give the ceiling a capability**, in the Spring guide. An access context holds one
  value for each key. The guide shows how a provider turns several roles into one capability flag
  for the ceilings.

## [0.1.0] - 2026-09-29

The first release. From here on the stored format -- the schema, the digests and the envelope -- is
a baseline: a later release that changes any of it says so here and ships the way to move a store
forward.

### Added

- **Occluded references.** `Occluded<T>` stands in for a sensitive value and discloses nothing but
  its identifier; turning it back into a value is the one checked operation, and it always names
  where the value is going.
- **A lattice of labels and ceilings.** Values carry a label over the axes an application declares
  (`Axis.matching` for identities, `Axis.ladder`
  for ordered levels); every sink declares a ceiling. Derivation joins parents' labels,
  so an ordinary derivation cannot weaken one, and the one operation that can lower a label is a
  named, declared derivation.
- **Portals as capabilities.** A `DefaultCharter` declares every door -- `Occlude`, `Reveal`,
  `Derivation`, `Fold`, `Query`, `Erasure`, `Inspection` -- and hands each back as the object able to
  perform it. There is no lookup by name. Binding the charter to storage and identity, once, is what
  activates them.
- **Sealed results.** `Revealed`, `Derived`, `Answer`, `Erased` and `Inspected` report a refusal as an
  ordinary outcome with a reason code that names a rule and never a value; `orThrow()` for code that
  cannot go on without it.
- **A manifest.** Every declaration, readable at startup and pasted into a review, with findings for
  what is provably unreachable.
- **`occlude-jdbc`: storage in PostgreSQL.** Payloads, labels and protected audit fields encrypted
  through codec's versioned envelope, with keys per tenant available through `keyedBy`. An
  HMAC-chained audit trail, keyed digests over the value graph, and keyed commitments to every field,
  all rooted in a secret the database does not hold.
- **Integrity checking.** `StorageIntegrity.check()` verifies the trail, the value graph and every
  ciphertext, and reports what is missing, unaccounted for, altered or unreadable; it streams, so a
  large store checks in constant memory. `head()` and `stillHolds()` anchor the trail against
  truncation; `reencrypt()` and `resign()` retire keys and roots. `AuditTrail` reads the record back.
- **Observations.** Every operation is a Micrometer observation, `occlude.operation`, tagged with the
  operation, portal, outcome, reason and error class -- never a value.
- **Spring Boot.** `occlude-spring-boot-starter` configures storage and the charter from `occlude.*`
  properties, schedules the integrity check with `occlude.integrity.interval`, and exposes the
  manifest at `/actuator/charter`.
- **`occlude-bom`** for aligning module versions.

### Requirements

- Java 25
- PostgreSQL, for `occlude-jdbc`
- Spring Boot 4.1, for the starter

[Unreleased]: https://github.com/jwcarman/occlude/compare/0.2.0...HEAD
[0.2.0]: https://github.com/jwcarman/occlude/releases/tag/0.2.0
[0.1.0]: https://github.com/jwcarman/occlude/releases/tag/0.1.0

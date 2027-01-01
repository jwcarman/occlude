# Spring Boot

Add the starter and declare your axes. That is the whole of the wiring.

```xml
<dependency>
  <groupId>org.jwcarman.occlude</groupId>
  <artifactId>occlude-spring-boot-starter</artifactId>
  <version>0.2.0</version>
</dependency>
```

```java
import org.jwcarman.occlude.lattice.Axes;
import org.springframework.context.annotation.Bean;

@Bean
Axes billingAxes() {
  return Axes.of(TENANT, INTEGRITY, SENSITIVITY);
}
```

That bean is the trigger: an application that never says what it asks about values gets no charter
rather than a guessed one.

## Who constructs what

The starter constructs the charter and is therefore **the only thing able to bind it**. The
application receives a `Charter` to declare on — never one it could bring into force.

`Charter` declares portals and reports on the *declarations*: `axes()` and `manifest()`. Erasing a
value takes an `Erasure` and reading its label takes an `Inspection`, declared like any other
portal and handed to whatever needs them.

An application can construct its own `DefaultCharter` bean instead, and the starter leaves it alone:
whoever constructs a charter binds it. Bind it once everything is declared — a
`SmartInitializingSingleton` is the natural place — because a charter still unbound when the context
has finished refreshing stops startup, rather than leaving every portal to refuse at first use.

!!! note "It is a statement of intent, not a sandbox"
    The implementation's privileged methods are public, so a cast on the injected bean defeats
    this. What the interface buys is that a class asking for the ability to bring authority into
    force has to say so in a way a reviewer can see.

## Declaring portals

Declare them in a `@Bean` method and hand them to whatever needs them:

```java
import org.jwcarman.occlude.Charter;
import org.jwcarman.occlude.Occlude;
import org.jwcarman.occlude.Reveal;
import org.springframework.context.annotation.Bean;

// label(...) and ceiling(...) are your own helpers that build a Label and a Ceiling.
@Bean
DisputeService disputeService(Charter charter, Invoices invoices) {
  Occlude<Mail> customerMail = charter.source("customer-mail", MAIL,
      ctx -> label(ctx, UNENDORSED, PERSONAL));

  Reveal<Invoice> paymentProcessor =
      charter.reveal("payment-processor", ctx -> ceiling(ctx, ENDORSED, CARDHOLDER), INVOICE);

  return new DisputeService(customerMail, paymentProcessor);
}
```

Nothing here knows when the charter is bound, and nothing has to: every portal comes into force when
it is, and none of these is used before the context is ready.

## Where identity comes from

```java
@Bean
AccessContextProvider currentAccess() {
  return () -> AccessContext.of(Map.of(
      "tenant", CurrentTenant.get(),
      "principal", currentPrincipal()));
}
```

The starter binds the charter with this, beside the storage. The tenant reaches the gate without
being threaded through every call, and nothing a caller passes can influence it. Without one, every
access is nobody in particular.

### Give a ceiling a capability, not a role

A ceiling decides what a person may see. Thus, the access context must say what the person may
do, in the charter's own terms. It must not say how the identity system groups people.

Put a capability into the context, such as `works-cases`, and let each ceiling ask about it. The
provider is the one trusted place that turns the identity system's roles into capabilities. This
is the information-flow rule that authority comes from one trusted place, and that policy is
written in its own terms.

A role is the identity system's word, and a person can have several. An access context holds one
value for each key, so a `role` key forces the provider to choose one role and lose the others. A
capability has no such problem:

```java
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.jwcarman.occlude.AccessContext;
import org.jwcarman.occlude.AccessContextProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

private static final Set<String> WORK_CASES = Set.of("ap-clerk", "ap-approver", "auditor");

@Bean
AccessContextProvider currentAccess() {
  return () -> {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !auth.isAuthenticated()) {
      return AccessContext.empty();
    }
    Map<String, String> who = new LinkedHashMap<>();
    who.put("principal", auth.getName());
    if (auth.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .anyMatch(WORK_CASES::contains)) {
      who.put("works-cases", "true");
    }
    return AccessContext.of(who);
  };
}
```

```java
d -> d.accepting(ctx -> ctx.has("works-cases", "true")
    ? Ceiling.of(INTEGRITY, Constraint.any())
    : Ceiling.nothing())
```

This is better than a role in the context, for four reasons:

- **The ceiling states the rule.** "People who work cases may read this" is what the ceiling
  enforces. A list of roles only implies it.
- **A change to the roles changes one place.** When a new role works cases, only the provider
  changes. With role lists in the ceilings, each ceiling that must allow the new role needs a
  change. A ceiling that you miss refuses, and nothing tells you.
- **The provider already translates identity.** Its job is to turn what the identity system says
  into what the charter asks about.
- **The manifest and the record show authority.** An auditor checks what a person may do. A
  capability says that directly; a role needs the identity system to explain it.

The record stores the access context on every line, so the capability flag is in the record too.
An auditor sees that the reader worked cases, not which role gave that right. If the auditor must
see the role, put the principal in the context, as above, and find the roles from the identity
system.

## Storage

Put `occlude-jdbc` on the classpath and give it a `DataSource`, keys and a root, or contribute a
store of your own. See [Storage](storage.md).

The store can hand over any value decrypted, with no ceiling asked and no line written, so no
application bean can have it. It is registered under the name `occludeStorage` and hidden from
injection by type: a bean that asks for a `Storage` in its constructor fails to start. A store of
your own is registered the same way:

```java
@Bean(name = CharterAutoConfiguration.STORAGE, defaultCandidate = false)
Storage storage() {
  return new MemoryStorage();
}
```

What operating the JDBC store needs — checking, sweeping, anchoring, re-encrypting, re-signing — is
published as a `StorageIntegrity` bean, which reads no value; operations code takes that. The trail
read back for an investigation, `AuditTrail`, discloses every label and identity, so it is registered
like the store: ask for it with `@Qualifier(JdbcCharterAutoConfiguration.AUDIT_TRAIL)`. Both are
[Operating a Store](operating.md).

```yaml
occlude:
  keys:
    current: k2
    keks:
      k1: ${OCCLUDE_KEK_1}   # base64 AES-256 key-encryption keys
      k2: ${OCCLUDE_KEK_2}
  roots:
    current: r1
    secrets:
      r1: ${OCCLUDE_ROOT_1}  # base64
    mac: HMAC_SHA256         # or HMAC_SHA384, HMAC_SHA512
  migrate: true              # create the tables at startup; false where you manage the schema
```

Every `occlude.*` property is in [Configuration](../configuration.md).

What properties do not cover is reached with a `JdbcStorageConfigCustomizer` bean, applied before
the store is built — keys per tenant, most often:

```java
@Bean
JdbcStorageConfigCustomizer tenantKeys(TenantKms kms) {
  return config -> config.keyedBy(TENANT, kms::providerFor);
}
```

Keys and roots come from the environment or a secret store, never a committed file. A
`DataKeyProvider` bean — a KMS, Vault — replaces the configured keys entirely. Without keys, or
without a root, startup fails naming what is missing.

If an application declares a charter and nothing supplies storage — or uses `occlude-jdbc` with no
keys — startup fails with Spring's report of the missing bean, rather than serving requests that all
refuse.

## The charter endpoint

With Actuator on the classpath, the charter becomes explorable at runtime. It is off until you
expose it, like every other endpoint:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: charter
```

```
/actuator/charter                       everything, and what to ask next
/actuator/charter/types                 every occluded type this charter mentions
/actuator/charter/types/{name}          everything declared about values of that type
/actuator/charter/sources[/{name}]      the portals values enter through
/actuator/charter/sinks[/{name}]        the portals values leave through
/actuator/charter/derivations[/{name}]  what makes one value from others
/actuator/charter/questions[/{name}]    what asks one bit of a value
/actuator/charter/erasures[/{name}]     what may forget a value and its descendants
/actuator/charter/inspections[/{name}]  what may read a value's label and lineage
/actuator/charter/findings              what is provably unreachable
```

The drill-down by type is the one to reach for. *"What can happen to an invoice?"* is one request:

```json
{
  "type": "invoice",
  "occludedBy": [],
  "revealedAt": [ { "name": "support-ui", "reads": ["invoice"],
                    "ceiling": "depends on the caller; render a manifest for one to see it" },
                  { "name": "payment-processor", "reads": ["invoice"],
                    "ceiling": "depends on the caller; render a manifest for one to see it" } ],
  "madeBy":       [ { "name": "mail.confirmedInvoice", "detail": "mail -> invoice",
                      "weakens": true } ],
  "readBy":       [ { "name": "invoice.card.last4", "detail": "invoice -> last4",
                      "weakens": true } ],
  "askedAboutBy": [],
  "findings": []
}
```

An invoice is never occluded directly — it can only be *made*, by one operation that weakens a
label.

### Findings are proofs

`findings` reports what is provable from the declarations alone: a source whose values can never be
revealed anywhere, a portal reading a type nothing can produce, a derivation whose output nothing
reads. These are facts about a graph, not heuristics — and the middle one is usually a rename that
went half-applied, which without this surfaces as a refusal at request time rather than at startup.

It deliberately proves nothing about *labels*. A source's label and a sink's ceiling are
both functions of the access, so "can an unendorsed value reach the vendor model" has no general
answer — only one per caller. Render a manifest for that caller and read the ceilings.

### What it does not report

No label, no lineage, no identifier of anything held. And no evaluated ceilings: the access at an
operations endpoint belongs to whoever is looking at it, not to the caller a portal was declared for.

It is still a map of your security posture. Protect it as you would `/actuator/beans`.

## Observability

Every operation is a Micrometer observation, `occlude.operation`, through Spring Boot's own
`ObservationRegistry` — the starter brings Boot's observation auto-configuration, so there always is
one. By itself it records nothing. Add Actuator and each operation is a timer; add a tracing bridge
and it is a span too, inside the request that caused it. A registry of your own replaces Boot's, as
usual. Plain Java gets the same with `Bindings.of(storage).withIdentity(...).observedBy(registry)`.

| Key | Values |
|---|---|
| `occlude.operation` | `conceal`, `reveal`, `derive`, `query`, `erase`, `inspect` |
| `occlude.portal` | the declared name |
| `occlude.outcome` | `allowed`, `refused`, `failed` |
| `occlude.reason` | the refusal's code — `ABOVE_CEILING`, `NOT_AS_SIGNED`, `UNREADABLE`... — or `none` |
| `error.type` | the fully-qualified class name of anything thrown, or `none` |

Namespaced as OpenTelemetry's semantic conventions ask of a library's own attributes, with the
conventions' `error.type` for failures.

**Telemetry describes the system, never the data.** No value, identifier, label or identity is on
an observation, and exceptions are recorded by class name only: their messages can name a value, and
tracing backends are not protected the way the trail is. An operation an exception ended still marks
its span as an error, through a stand-in exception that carries nothing but that class name; a
refusal returned as a result marks nothing. Two alerts are worth having from day one: any
`occlude.reason` of `NOT_AS_SIGNED` or `UNREADABLE`, which means the tables were edited or a key went
missing, and a jump in `ABOVE_CEILING` at one portal, which is somebody probing or a deploy that
broke a ceiling. To rename or reshape the observation, register an
`OccludeObservationConvention` on the registry.

The store can also check itself on a schedule, with each run observed the same way — see
[Operating a Store](operating.md#on-a-schedule). To see all of it in Grafana, the example application
runs the whole stack beside its database; its README says how.

## Refusal events

Every refusal is also a Spring application event, a `RefusalEvent`. Use it when somebody must know
of a refusal now, and not at the next audit. For example, a reveal above a ceiling from an agent
that reads untrusted mail can be a prompt-injection attempt.

```java
@EventListener
@Async
void on(RefusalEvent event) {
  if (event.reason() == RefusalReason.ABOVE_CEILING) {
    alerts.raise(event.portal(), event.context());
  }
}
```

The event carries the time, the operation, the portal, the reason, the value id and the access
context. The reason is a `RefusalReason`, the same code that the line gives in the clear. It never carries the value, the label, the detail or an exception. The
record is the truth; an event is a notice.

The starter publishes each event synchronously, as Spring publishes any event:

- **Add `@Async` for a listener that does slow work.** Without it, the listener runs on the request
  thread and slows the request. With `@Async` and `@EnableAsync`, Spring Boot's executor delivers
  the event. Thus, `spring.threads.virtual.enabled` and `spring.task.execution.*` apply, as they do
  to any other `@Async` work.
- **Use `@EventListener`, not `@TransactionalEventListener`.** A synchronous listener runs inside
  the caller's transaction. If that transaction rolls back, a transactional listener does not run.
  But the line stays in the record, because the store commits it on its own connection. The alert
  is then lost for a refusal that really happened.
- **Throttle in the listener.** Occlude does not throttle. A listener that calls a slow service,
  such as a chat webhook, must limit itself.
- **A listener cannot change an outcome.** If it throws, the refusal and its line stay as they are.

Occlude does not log refusals; the record is the log. To put refusals in the application log,
add a listener that logs them, at the level that you choose:

```java
@EventListener
void log(RefusalEvent event) {
  log.warn("{} refused at {}: {}", event.operation(), event.portal(), event.reason());
}
```

A `RefusalListener` bean of your own replaces the starter's, and then no events are published.

Plain Java gets the same with `Bindings.of(storage).withIdentity(...).onRefusal(listener)`. The
trail calls the listener on the request thread. To move the work to an executor that you own, use
`listener.async(executor)`.

## Logging the manifest at startup

On by default: the manifest is printed as the charter is bound. Turn it off with

```yaml
occlude:
  log-manifest: false
```

It is rendered for nobody, since there is no request at startup, so a portal whose ceiling reads the
tenant prints `(could not decide for this access (it threw ...))` rather than what it accepts. The
declarations, the weakening list and the findings are all still there, and those are what a log at
startup is for. Pair it with a build that renders one per
representative access and diffs it — see [Reviewing a Charter](reviewing.md).

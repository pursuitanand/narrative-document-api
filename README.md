# Narrative Document Service (NDS)

> Document metadata and narrative document management platform — the service that replaces per-document-type XML
> configuration files with a configurable, audited, versioned REST API.

<p>
  <img alt="Java 8"        src="https://img.shields.io/badge/Java-8-007396?style=for-the-badge&logo=openjdk&logoColor=white">
  <img alt="Spring Boot"   src="https://img.shields.io/badge/Spring%20Boot-2.7.8-6DB33F?style=for-the-badge&logo=springboot&logoColor=white">
  <img alt="Maven"         src="https://img.shields.io/badge/Maven-3.9-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white">
  <img alt="Hibernate"     src="https://img.shields.io/badge/Hibernate%20JPA-5.6.14-59666C?style=for-the-badge&logo=hibernate&logoColor=white">
  <img alt="Flyway"        src="https://img.shields.io/badge/Flyway-8.5.13-CC0200?style=for-the-badge&logo=flyway&logoColor=white">
  <img alt="PostgreSQL"    src="https://img.shields.io/badge/PostgreSQL-14+-4169E1?style=for-the-badge&logo=postgresql&logoColor=white">
  <img alt="H2"            src="https://img.shields.io/badge/H2-local-1021FF?style=for-the-badge&logo=h2database&logoColor=white">
  <img alt="OpenAPI"       src="https://img.shields.io/badge/OpenAPI-3.0-6BA539?style=for-the-badge&logo=openapiinitiative&logoColor=white">
  <img alt="Swagger UI"    src="https://img.shields.io/badge/Swagger%20UI-enabled-85EA2D?style=for-the-badge&logo=swagger&logoColor=black">
  <img alt="Lombok"        src="https://img.shields.io/badge/Lombok-1.18.36-BC4521?style=for-the-badge">
  <img alt="Jackson"       src="https://img.shields.io/badge/Jackson-JSON-231F20?style=for-the-badge&logo=json&logoColor=white">
  <img alt="JUnit 5"       src="https://img.shields.io/badge/JUnit-5-25A162?style=for-the-badge&logo=junit5&logoColor=white">
</p>

---

## Table of contents

- [What this service does](#what-this-service-does)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [Data model](#data-model)
- [API surface](#api-surface)
- [Using it from a UI application](#using-it-from-a-ui-application)
- [Running locally](#running-locally)
- [Configuration reference](#configuration-reference)
- [Testing](#testing)
- [Deployment](#deployment)
  - [Executable JAR (default)](#1-executable-jar-default)
  - [Docker / container platforms](#2-docker--container-platforms)
  - [WAR on WebSphere](#3-war-on-websphere)
  - [Cloud platforms](#4-cloud-platforms)
  - [Production readiness checklist](#production-readiness-checklist)
- [Project layout](#project-layout)

---

## What this service does

The service owns two aggregates and one audit trail.

| Concern | What it is | Endpoints |
|---|---|---|
| **Document metadata** | Configuration of a document *type* — rendering strategy, pre-fill provider, validation rules. This is the data that used to live in XML files. | `/api/document-metadata` |
| **Narrative documents** | Authored instances of those types: JSON payloads with a `DRAFT → VERIFIED → DELETED` lifecycle. | `/api/documents` |
| **History** | Append-only audit trail: who did what, when, at which revision — with full content snapshots and field-level diffs. | `/api/documents/{id}/history`, `/versions`, `/diff` |

Three properties are worth knowing up front, because they shape every integration:

1. **Lifecycle transitions are named endpoints.** A document moves state by `POST`ing to `/draft`, `/verify` or
   `/restore` — never by writing a `status` field. Each transition has its own preconditions, validation strictness
   and audit action.
2. **Every write is optimistically locked.** Reads return a `version`; writes echo it back as `expectedVersion`.
   A mismatch is `409 Conflict`, meaning *re-read, re-apply, retry*.
3. **Payload shape is configuration, not code.** A narrative payload is arbitrary JSON. What makes it valid is the
   `validationRules` list on its document type, so a new document type needs no deployment.

---

## Tech stack

| Layer | Technology | Version | Why |
|---|---|---|---|
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/java/java-original.svg" width="18"/> Language | Java | 8 (bytecode target) | Matches the target runtime; sources compile on a JDK 21 host |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/spring/spring-original.svg" width="18"/> Framework | Spring Boot | 2.7.8 | Last `javax.*` line; required by WebSphere / Java EE targets |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/spring/spring-original.svg" width="18"/> Web | Spring MVC (embedded Tomcat) | 5.3.39 | Servlet stack, deployable standalone or as a WAR |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/hibernate/hibernate-original.svg" width="18"/> Persistence | Spring Data JPA / Hibernate | 5.6.14 | Specifications for type-safe dynamic search |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/postgresql/postgresql-original.svg" width="18"/> Database | PostgreSQL | 14+ | Target database for real environments |
| 🗄️ Local DB | H2 (file-backed) | 2.1.214 | Zero-install local development; data survives restarts |
| 🦋 Migrations | Flyway | 8.5.13 | Single authority on schema; Hibernate never generates DDL |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/json/json-original.svg" width="18"/> JSON | Jackson | 2.13.4 | One `ObjectMapper` shared by the web layer and JPA converters |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/swagger/swagger-original.svg" width="18"/> API docs | springdoc-openapi | 1.7.0 | OpenAPI 3 generated from the controllers; Swagger UI bundled |
| ☕ Boilerplate | Lombok | 1.18.36 | Getters/builders on DTOs and entities |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/junit/junit-original.svg" width="18"/> Testing | JUnit 5 + Mockito + AssertJ | via `spring-boot-starter-test` | Unit tests over the service layer |
| <img src="https://cdn.jsdelivr.net/gh/devicons/devicon/icons/maven/maven-original.svg" width="18"/> Build | Maven | 3.9+ | `spring-boot-maven-plugin`, `build-info` goal |

> **Why Spring Boot 2.7 / Java 8 and not Boot 3 / Java 17+?** Boot 3 moves to `jakarta.*`, which rules out
> WebSphere traditional and any Java EE 8 container. Staying on the `javax.*` line keeps both the standalone JAR
> and the WAR-on-WebSphere deployment paths open from one codebase.

---

## Architecture

### Layers

```mermaid
flowchart TB
    subgraph clients["Callers"]
        UI["UI application<br/>(SPA / portal)"]
        SVC["Other services"]
    end

    GW["API gateway / reverse proxy<br/><i>authenticates the caller,<br/>sets X-User-Id</i>"]

    subgraph nds["Narrative Document Service"]
        direction TB
        C["<b>Controllers</b><br/>bind · validate · choose status code<br/>no business logic, no entities"]
        GEH["<b>GlobalExceptionHandler</b><br/>the only producer of error bodies"]
        S["<b>Services</b><br/>lifecycle rules · transactions · orchestration"]
        V["<b>ValidationService</b><br/>metadata-driven payload rules"]
        A["<b>AuditService</b><br/>append-only snapshots + diffs"]
        R["<b>Repositories + Specifications</b>"]
        ST["<b>DocumentStorageService</b><br/><i>seam: DB today, blob store later</i>"]
        PF["<b>PreFillService</b><br/>outbound REST to providers"]
    end

    DB[("PostgreSQL / H2<br/>Flyway-managed schema")]
    PROV["Pre-fill provider<br/>(upstream service)"]

    UI --> GW
    SVC --> GW
    GW --> C
    C --> S
    C -.raises.-> GEH
    S --> V
    S --> A
    S --> R
    S --> ST
    S --> PF
    R --> DB
    ST --> DB
    A --> DB
    PF --> PROV
```

### Rules the structure enforces

| Rule | Where it lives | What it prevents |
|---|---|---|
| Entities never appear in a controller signature | `controller/` — DTOs only | A persistence change becoming a breaking API change |
| Business rules live in services, not controllers | `service/impl/` | A rule that applies only to callers who arrived over HTTP |
| The state machine owns its transitions | `DocumentStatus.canTransitionTo()` | A new caller bypassing the lifecycle |
| One error shape, one producer | `GlobalExceptionHandler` | Inconsistent error bodies; stack traces leaking to clients |
| Flyway is the sole schema authority | `spring.jpa.hibernate.ddl-auto: none` | Local and production schemas diverging |
| Content location is behind an interface | `DocumentStorageService` | "Move to S3/Blob" touching controllers or business logic |
| Search never loads payloads | `NarrativeDocumentSummary` | A 100-row search materialising megabytes of clinical text |

### Request flow: creating and verifying a document

```mermaid
sequenceDiagram
    autonumber
    participant UI
    participant API as NDS
    participant META as Metadata
    participant VAL as Validation
    participant STORE as Storage
    participant AUD as Audit

    UI->>API: POST /api/documents (X-User-Id)
    API->>META: load document type config
    alt usePreFill = true
        API->>API: call configured pre-fill provider
    end
    API->>VAL: apply rules (skip verify-only)
    API->>STORE: store payload
    API->>AUD: record CREATE @ revision 0
    API-->>UI: 201 + Location + body {version: 0}

    UI->>API: POST /{id}/draft  (repeatable autosave)
    API-->>UI: 200 {version: 1}

    UI->>API: GET /{id}
    API-->>UI: 200 {version: 1}

    UI->>API: POST /{id}/verify {expectedVersion: 1}
    API->>VAL: apply full rule set incl. verify-only
    API->>AUD: record VERIFY
    API-->>UI: 200 {status: VERIFIED, editable: false}
```

---

## Data model

Four tables, all created by `V1__create_nds_schema.sql`:

```mermaid
erDiagram
    document_metadata ||--o{ narrative_document : "document_type (by name)"
    narrative_document ||--o| document_payload : "storage_ref"
    narrative_document ||--o{ document_audit : "document_id"

    document_metadata {
        bigint id PK
        varchar document_type UK "immutable business key"
        varchar display_name
        varchar category
        varchar template_type
        varchar storage_target
        text prefill_json "PreFillConfig"
        text validation_rules_json "ValidationRule[]"
        boolean active "soft delete"
        bigint version "optimistic lock"
    }
    narrative_document {
        varchar id PK "UUID, opaque"
        varchar document_type
        varchar patient_id
        varchar status "DRAFT/VERIFIED/DELETED"
        varchar storage_target "logical destination"
        varchar storage_ref "handle into the store"
        varchar content_hash "detects no-op saves"
        varchar verified_by
        bigint version "optimistic lock AND revision number"
    }
    document_payload {
        varchar storage_ref PK
        varchar document_id
        text payload_json "content lives here today"
        varchar content_hash
        bigint size_bytes
    }
    document_audit {
        bigint audit_id PK
        varchar document_id
        bigint revision
        varchar action "CREATE/UPDATE/VERIFY/DELETE/RESTORE"
        varchar status
        text old_json "full snapshot"
        text new_json "full snapshot"
        varchar comments
    }
```

Three deliberate choices:

- **Payload is a separate table, not a column.** That is what lets search return payload-free summaries.
- **Audit stores complete snapshots, not diffs.** Any revision is served from one row, and a single corrupt entry
  cannot make every later version unreadable. Diffs are computed on read.
- **`version` is both the optimistic lock and the domain revision number.** One counter, so the number a client
  echoes back as `expectedVersion` is exactly the number recorded on the audit row — they cannot drift apart.

---

## API surface

Base URL: `http://<host>:8080`. Interactive documentation: **`/swagger-ui.html`**.

### Narrative documents — `/api/documents`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/api/documents` | Create (from `payload` **or** `usePreFill`) | `201` + `Location` |
| `GET` | `/api/documents` | Search — needs ≥1 of `patientId`, `documentType`, `status`, `createdBy` | `200` |
| `GET` | `/api/documents/{id}` | Read with content | `200` |
| `PUT` | `/api/documents/{id}` | Committed update — `expectedVersion` required | `200` |
| `POST` | `/api/documents/{id}/draft` | Autosave — lenient, `expectedVersion` optional | `200` |
| `POST` | `/api/documents/{id}/verify` | Sign off and lock — full rule set | `200` |
| `DELETE` | `/api/documents/{id}?comments=…` | Soft delete | `204` |
| `POST` | `/api/documents/{id}/restore` | Recover — always returns to `DRAFT` | `200` |

### Document metadata — `/api/document-metadata`

| Method | Path | Purpose | Success |
|---|---|---|---|
| `GET` | `/api/document-metadata` | List/filter configurations | `200` |
| `GET` | `/api/document-metadata/{documentType}` | Read by **business key** | `200` |
| `POST` | `/api/document-metadata` | Register a type | `201` + `Location` |
| `PUT` | `/api/document-metadata/{id}` | Full replace by **surrogate id** | `200` |
| `DELETE` | `/api/document-metadata/{id}` | Retire (soft) — idempotent | `204` |
| `POST` | `/api/document-metadata/{id}/restore` | Return to service | `200` |

### History — `/api/documents/{documentId}`

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/history` | Timeline, newest first; each entry reports `contentAvailable` |
| `GET` | `/versions/{revision}` | Content snapshot at one revision (`0` = creation) |
| `GET` | `/diff?from=2&to=5` | Field-level differences as JSON pointers |

> History endpoints **do** serve soft-deleted documents — investigating a deletion requires exactly the record of
> that deletion. `GET /api/documents/{id}` does not.

---

## Using it from a UI application

### 1. Identify the caller

Every write is attributed in the audit trail from a request header (default `X-User-Id`):

```http
POST /api/documents HTTP/1.1
Content-Type: application/json
X-User-Id: jsmith
```

The service **does not authenticate this header** — it trusts that an upstream gateway established it. Requests
without it are attributed to `SYSTEM`.

> ⚠️ **Security requirement.** Because the header is trusted, it must be *set* by your gateway from the
> authenticated principal and **stripped from inbound external requests**. Exposing this service directly to
> browsers lets any caller claim any identity in the audit trail. See the
> [production checklist](#production-readiness-checklist).

### 2. Drive the document type from metadata, not from code

Fetch the configuration and let it build your editor. A new document type then needs no UI release:

```js
const meta = await fetch('/api/document-metadata/FAMILYPLANFRE', { headers }).then(r => r.json());
// meta.templateType     -> NARRATIVE | FORM | REPORT   (which editor to render)
// meta.displayOnly      -> render read-only
// meta.validationRules  -> client-side hints; the server enforces them regardless
// meta.preFill          -> whether "start from provider" is offered
```

Mirror `validationRules` client-side for fast feedback, but never treat the client as the authority — rules marked
`verifyOnly: true` are deliberately *not* enforced on a draft save.

### 3. The editing loop

```js
// Create — either supply content...
const doc = await post('/api/documents', {
  documentType: 'FAMILYPLANFRE',
  patientId: 'P123456',
  payload: { sections: [{ title: 'Plan', body: '' }] }
});
// ...or ask the configured provider for it:
//   { documentType, patientId, usePreFill: true, preFillParameters: { pFamilyPlanEvent: '9981' } }

// Autosave — lenient, expectedVersion optional. Identical content is a no-op:
// the revision does not advance and no audit entry is written, so a timer-driven
// autosave cannot bury the real edits in noise.
let current = await post(`/api/documents/${doc.id}/draft`, { payload });

// Commit — expectedVersion mandatory
current = await put(`/api/documents/${doc.id}`, { payload, expectedVersion: current.version });

// Sign off — locks the document; carries no content
current = await post(`/api/documents/${doc.id}/verify`, { expectedVersion: current.version });
```

Use `editable` from the response to enable/disable your edit affordances. It is computed server-side from the
lifecycle rules, so the button state always matches what the API will actually accept.

### 4. Handle `409 Conflict` as a first-class case

`409` is not an error to retry blindly — it means someone else changed the document:

```js
if (res.status === 409) {
  const fresh = await get(`/api/documents/${id}`);   // re-read
  showMergeUi(localPayload, fresh.payload);          // let the user re-apply
  // then retry with expectedVersion: fresh.version
}
```

### 5. One error shape everywhere

```json
{
  "timestamp": "2026-07-29T22:12:55.379",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "VALIDATION_FAILED",
  "message": "2 fields are invalid",
  "path": "/api/documents",
  "fieldErrors": [ { "field": "patientId", "message": "patientId is required" } ]
}
```

Branch on **`errorCode`** (stable), never on `message` (prose, will be reworded). Map `fieldErrors[].field`
straight onto your form fields. On `5xx` the body carries a `reference` token — surface it, because it is the
only handle support has to find the matching stack trace.

| Status | Meaning for the UI |
|---|---|
| `400` | Show `fieldErrors` against the form |
| `404` | Document/type gone or soft-deleted — refresh the list |
| `409` | Stale version or illegal transition — re-read and re-apply |
| `502` | Pre-fill provider failed — offer "start from blank" instead |
| `500` | Show the `reference` token and a support path |

### 6. Paging

All list endpoints return the same envelope and cap `size` at **200**:

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 137, "totalPages": 7, "first": true, "last": false }
```

Sort order is **not** a request parameter — each endpoint declares its own indexed order (documents: most recently
modified first; history: newest first).

### 7. Generating a typed client

The spec at `/v3/api-docs` is machine-readable and every operation has a stable `operationId`
(`createDocument`, `saveDocumentDraft`, `compareDocumentVersions`, …):

```bash
npx @openapitools/openapi-generator-cli generate \
  -i http://localhost:8080/v3/api-docs \
  -g typescript-axios \
  -o ./src/generated/nds
```

### 8. CORS

**Not configured.** A browser SPA on a different origin will be blocked. Either serve the UI through the same
gateway/origin (recommended — it keeps the trusted `X-User-Id` header off the public internet), or add a
`WebMvcConfigurer` with an explicit allow-list of origins.

---

## Running locally

### Prerequisites

| Tool | Version | Notes |
|---|---|---|
| JDK | 8, or 11/17/21 | Sources target Java 8 bytecode. On a JDK 21 host, three managed versions in `pom.xml` are bumped for compatibility — see the comment there. |
| Maven | 3.6+ | Or use your IDE's bundled Maven |
| Database | *none* | The default `local` profile uses file-backed H2 |

### Start it

```bash
git clone <repository-url>
cd narrative-document-api
mvn spring-boot:run
```

That is the whole setup. The `local` profile is active by default: Flyway creates the schema in
`./data/ndsdb.mv.db` and seeds three example document types, including the legacy `FAMILYPLANFRE`
configuration expressed in the new JSON model.

### Where things are

| | URL |
|---|---|
| 🧪 **Swagger UI (interactive playground)** | **http://localhost:8080/swagger-ui.html** |
| 📄 OpenAPI spec (JSON) | http://localhost:8080/v3/api-docs |
| 📄 OpenAPI spec (YAML) | http://localhost:8080/v3/api-docs.yaml |
| 🗄️ H2 console (`local` profile only) | http://localhost:8080/h2-console — JDBC `jdbc:h2:file:./data/ndsdb`, user `nds`, no password |

In Swagger UI, click **Authorize**, enter a user id (e.g. `jsmith`), and every "Try it out" request will carry the
`X-User-Id` header so the audit trail attributes your calls properly.

### Run against PostgreSQL

```bash
docker run --name nds-postgres \
  -e POSTGRES_DB=nds -e POSTGRES_USER=nds -e POSTGRES_PASSWORD=nds \
  -p 5432:5432 -d postgres:14

mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

The same migrations in `db/migration` run unchanged; only the local seed data is absent.

### Other useful commands

```bash
mvn clean package                 # build target/narrative-document-api-1.0-SNAPSHOT.jar
mvn test                          # run the test suite
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
rm -rf data/                      # reset the local H2 database
```

`docs/api-examples.http` is a runnable end-to-end walkthrough (IntelliJ HTTP Client / VS Code REST Client) covering
the full lifecycle, including the failure cases.

---

## Configuration reference

### Service properties (`nds.*`)

| Property | Default | Purpose |
|---|---|---|
| `nds.security.user-header` | `X-User-Id` | Header carrying the caller's identity |
| `nds.security.default-user` | `SYSTEM` | Attribution when the header is absent |
| `nds.narrative.max-payload-bytes` | `1048576` | Payload cap. Bounds the *audit table*, not just the request — every update snapshots the payload twice |
| `nds.prefill.base-url` | *unset* | Pre-fill gateway root. Deliberately has no default: unset makes pre-fill fail with a message naming the missing configuration rather than connection errors that look like an outage |
| `nds.prefill.connect-timeout-millis` | `2000` | TCP connect timeout |
| `nds.prefill.read-timeout-millis` | `5000` | Read timeout — bounded low, because a create blocks a request thread while it waits |

These are validated at startup: a blank header name or a nonsensical payload cap fails the deployment immediately
rather than surfacing hours later as unattributable audit entries.

### Environment variables (`postgres` profile)

| Variable | Default | Purpose |
|---|---|---|
| `NDS_DB_URL` | `jdbc:postgresql://localhost:5432/nds` | JDBC URL |
| `NDS_DB_USER` | `nds` | Username |
| `NDS_DB_PASSWORD` | `nds` | Password — **always override** |

### springdoc

| Property | Default here | Purpose |
|---|---|---|
| `springdoc.api-docs.path` | `/v3/api-docs` | Spec location |
| `springdoc.swagger-ui.path` | `/swagger-ui.html` | UI location |
| `springdoc.api-docs.enabled` | `true` | Set `false` to withdraw the spec entirely |
| `springdoc.swagger-ui.enabled` | `true` | Set `false` to withdraw the UI but keep the spec |

---

## Testing

```bash
mvn test
```

Unit tests cover the service layer, the lifecycle state machine, the JSON diff calculator, storage and user
resolution. They run against mocks, need no database, and are fast enough to run on every save.

---

## Deployment

The build produces a self-contained executable JAR by default. Three other shapes are available without changing
the application code, and one — WAR — needs three small, well-defined changes.

### 1. Executable JAR (default)

```bash
mvn clean package
java -jar target/narrative-document-api-1.0-SNAPSHOT.jar \
     --spring.profiles.active=postgres
```

Configuration by environment variable (12-factor, no rebuild between environments):

```bash
export SPRING_PROFILES_ACTIVE=postgres
export NDS_DB_URL=jdbc:postgresql://db.internal:5432/nds
export NDS_DB_USER=nds_app
export NDS_DB_PASSWORD=…                       # from your secret store
export NDS_PREFILL_BASE_URL=https://gateway.internal/prefill
export SERVER_PORT=8080
java -jar narrative-document-api.jar
```

<details>
<summary><b>systemd unit</b></summary>

```ini
[Unit]
Description=Narrative Document Service
After=network.target

[Service]
User=nds
WorkingDirectory=/opt/nds
EnvironmentFile=/etc/nds/nds.env
ExecStart=/usr/bin/java -Xms512m -Xmx1024m -jar /opt/nds/narrative-document-api.jar
SuccessExitStatus=143
Restart=on-failure
RestartSec=10

[Install]
WantedBy=multi-user.target
```
</details>

### 2. Docker / container platforms

<details open>
<summary><b>Dockerfile</b></summary>

```dockerfile
# ---- build ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# ---- run ----
FROM eclipse-temurin:8-jre-alpine
RUN addgroup -S nds && adduser -S nds -G nds
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
USER nds
EXPOSE 8080
ENV JAVA_OPTS="-Xms512m -Xmx1024m"
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar app.jar"]
```
</details>

```bash
docker build -t narrative-document-api:1.0 .
docker run -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=postgres \
  -e NDS_DB_URL=jdbc:postgresql://host.docker.internal:5432/nds \
  -e NDS_DB_PASSWORD=secret \
  narrative-document-api:1.0
```

<details>
<summary><b>Kubernetes deployment</b></summary>

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: narrative-document-api
spec:
  replicas: 2
  selector: { matchLabels: { app: nds } }
  template:
    metadata:
      labels: { app: nds }
    spec:
      containers:
        - name: nds
          image: registry.internal/narrative-document-api:1.0
          ports: [{ containerPort: 8080 }]
          env:
            - name: SPRING_PROFILES_ACTIVE
              value: postgres
            - name: NDS_DB_URL
              value: jdbc:postgresql://postgres:5432/nds
            - name: NDS_DB_PASSWORD
              valueFrom: { secretKeyRef: { name: nds-db, key: password } }
          resources:
            requests: { memory: 512Mi, cpu: 250m }
            limits:   { memory: 1Gi,   cpu: "1" }
```

> The application is **stateless** — content lives in the database — so it scales horizontally without session
> affinity. Flyway takes a lock, so concurrent replicas starting together migrate safely; for large migrations
> prefer running Flyway as an init job.
>
> **Health probes:** there is no `/actuator/health` endpoint today (the actuator starter is not a dependency).
> Add `spring-boot-starter-actuator` for proper probes, or point probes at `GET /v3/api-docs` as an interim
> liveness signal.
</details>

### 3. WAR on WebSphere

WebSphere traditional (9.x) and WebSphere Liberty (Java EE 8 / `webProfile-8.0`) are both supported targets —
this is precisely why the project stays on Spring Boot 2.7 and `javax.*`. **The build is currently configured for
a JAR**, so deploying a WAR needs these three changes:

**Step 1 — switch packaging in `pom.xml`:**

```xml
<packaging>war</packaging>
```

**Step 2 — make the embedded Tomcat `provided`, so it is not bundled inside the WAR:**

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-tomcat</artifactId>
    <scope>provided</scope>
</dependency>
```

**Step 3 — give the container a bootstrap entry point:**

```java
package com.company.documents;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

/**
 * Entry point when the application is deployed as a WAR into an external servlet container
 * (WebSphere, WebLogic, standalone Tomcat). Unused by the executable JAR, which starts
 * through {@link NarrativeDocumentServiceApplication#main}.
 */
public class ServletInitializer extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(NarrativeDocumentServiceApplication.class);
    }
}
```

Then:

```bash
mvn clean package        # -> target/narrative-document-api-1.0-SNAPSHOT.war
```

**Deploying to WebSphere traditional:**

1. **Admin console** → *Applications → New Application → New Enterprise Application* → upload the WAR.
2. Set the **context root** (e.g. `/nds`). All paths shift accordingly: `/nds/api/documents`,
   `/nds/swagger-ui.html`. `Location` headers are built from the live request, so they stay correct.
3. **Set the class loader policy to `PARENT_LAST`** on both the application and the web module
   (*Manage Modules → module → Class loader order*). This is the single most common cause of WebSphere/Spring
   deployment failures — without it the server's own older Jackson, Servlet or logging jars win over the
   application's.
4. Ensure the JVM for the server is **Java 8**.
5. Supply configuration as JVM custom properties (*Servers → JVM → Custom properties*) or environment entries:
   `spring.profiles.active=postgres`, `NDS_DB_URL`, `NDS_DB_USER`, `NDS_DB_PASSWORD`.
6. Either let the app use its own Hikari pool (simplest, keeps environments identical), or bind a WebSphere JNDI
   datasource and point Spring at it with `spring.datasource.jndi-name=jdbc/nds`.

**WebSphere Liberty (`server.xml`):**

```xml
<featureManager>
    <feature>servlet-4.0</feature>
    <feature>jndi-1.0</feature>
</featureManager>

<webApplication id="nds"
                location="narrative-document-api-1.0-SNAPSHOT.war"
                contextRoot="/nds">
    <classloader delegation="parentLast"/>
</webApplication>

<httpEndpoint id="defaultHttpEndpoint" httpPort="9080" httpsPort="9443"/>
```

<details>
<summary><b>WebSphere troubleshooting</b></summary>

| Symptom | Cause | Fix |
|---|---|---|
| `NoSuchMethodError` / `AbstractMethodError` in Jackson or Servlet classes | Server jars winning over application jars | Set `PARENT_LAST` on application **and** web module |
| `UnsupportedClassVersionError` | Server JVM older than the bytecode | Confirm the server JVM is Java 8 |
| Application starts but every URL 404s | Context root not what you expect | Check the module's context root; prefix all paths |
| Flyway fails on startup | Datasource user lacks DDL rights | Grant DDL, or pre-migrate with the Flyway CLI and set `spring.flyway.enabled=false` |
| Duplicate/absent logging | `commons-logging` conflict | Exclude `commons-logging` from any transitive dependency |
</details>

### 4. Cloud platforms

| Platform | How | Notes |
|---|---|---|
| **Azure App Service** | Deploy the JAR, or the WAR to a Tomcat plan | Set app settings for `SPRING_PROFILES_ACTIVE` and DB vars; use Azure Database for PostgreSQL |
| **AWS** | ECS/Fargate or EKS with the image above; or Elastic Beanstalk (Java SE platform) with the JAR | RDS PostgreSQL; secrets from Secrets Manager or SSM Parameter Store |
| **Google Cloud** | Cloud Run with the image; Cloud SQL for PostgreSQL | Cloud Run is stateless-friendly — this service qualifies |
| **OpenShift** | `oc new-app` from the image, or S2I with the Java builder | Same manifests as Kubernetes |
| **Any PaaS** | JAR + environment variables | No filesystem dependency in the `postgres` profile |

Two things travel with the service everywhere:

- **Externalise every environment difference as an environment variable.** The same artifact must be promotable
  from test to production untouched; nothing environment-specific belongs in the built JAR.
- **Do not use the `local` profile off a developer machine.** It writes an H2 file to the working directory,
  which a container will lose on restart and a scaled deployment will not share.

### Production readiness checklist

| ✔ | Item | Why |
|---|---|---|
| ☐ | **Terminate authentication at a gateway and set `X-User-Id` there** | The service trusts this header. It must never be settable by an external caller. |
| ☐ | **Strip inbound `X-User-Id` at the edge** | Otherwise any caller can impersonate anyone in the audit trail |
| ☐ | Restrict `/swagger-ui.html` and `/v3/api-docs` at the gateway, or set `springdoc.*.enabled=false` | The contract need not be public; disable at the edge in preference to changing the artifact |
| ☐ | Run with the `postgres` profile; never `local` | H2 file storage does not survive a container restart |
| ☐ | Inject DB credentials from a secret store | Defaults in `application-postgres.yml` are for local use only |
| ☐ | Set `nds.prefill.base-url`, or leave pre-fill deliberately unconfigured | Unset produces a clear configuration error rather than a fake outage |
| ☐ | Serve over TLS | Payloads are clinical content |
| ☐ | Add `spring-boot-starter-actuator` for health/metrics probes | Not a dependency today |
| ☐ | Add explicit CORS rules if the UI is on another origin | Not configured today |
| ☐ | Size the Hikari pool against your DB's `max_connections` | Default is 20 per instance × replicas |
| ☐ | Plan audit-table growth and archival | Every update stores two full payload snapshots |
| ☐ | Ship logs centrally and index the `reference` token | It is the only handle from a `500` response to its stack trace |

---

## Project layout

```
narrative-document-api/
├── src/main/java/com/company/documents/
│   ├── config/          # Jackson, RestTemplate, JPA converters, OpenApiConfig, NdsProperties
│   ├── controller/      # 3 REST controllers — bind, validate, delegate, choose status
│   ├── dto/             # request/response contracts (audit, common, metadata, narrative)
│   ├── entity/          # JPA entities, enums, and the JSON value objects
│   ├── exception/       # domain exceptions + GlobalExceptionHandler
│   ├── mapper/          # entity ⇄ DTO
│   ├── repository/      # Spring Data repositories + Specifications
│   ├── service/         # interfaces + impl (metadata, narrative, audit, storage, pre-fill, validation)
│   ├── util/            # JsonUtils, ObjectMapperFactory
│   └── validation/      # metadata-driven payload rule engine
├── src/main/resources/
│   ├── application.yml            # base config (+ springdoc)
│   ├── application-local.yml      # H2, seed data, H2 console
│   ├── application-postgres.yml   # PostgreSQL via env vars
│   └── db/
│       ├── migration/V1__create_nds_schema.sql
│       └── seed/V100__seed_local_document_metadata.sql   # local profile only
├── src/test/java/…                # service-layer unit tests
├── docs/api-examples.http         # runnable end-to-end walkthrough
└── pom.xml
```

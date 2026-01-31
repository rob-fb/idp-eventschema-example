# quarkus-app

This project demonstrates compliance with the **Event Schema Management ADR**.

## ADR Compliance

This project implements the Event Schema Management ADR requirements using the `idp-eventschema-lib` library.

### Quick Reference

| ADR Requirement | Implementation |
|-----------------|----------------|
| Schema generation from source | `@EventSchema` annotation + `./gradlew generateSchemas` |
| Payload wrapper | Library wraps generated schema in `{ "payload": { ... } }` |
| Schema endpoint | `/q/event-schemas` on management port (9000) |
| Validation at publish | `EventPublisher` validates before publishing |
| Compatibility checking | `JsonSchemaCompatibilityChecker` in tests/CI |

## Event Schema Workflow

### 1. Define an Event

Create a POJO with the `@EventSchema` annotation and validation constraints:

```java
@EventSchema(name = "WorkOrderStatusChanged", version = 1)
@JsonClassDescription("Event published when a work order's status changes")
public class WorkOrderStatusChanged {

    @NotNull
    @JsonPropertyDescription("Unique identifier for the work order")
    private String workOrderId;

    @NotNull
    @JsonPropertyDescription("New status of the work order")
    private WorkOrderStatus newStatus;

    @NotNull
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$")
    @JsonPropertyDescription("ISO 8601 timestamp when the status change occurred")
    private String updatedAt;

    @JsonPropertyDescription("Optional user who triggered the change")
    private String updatedBy;  // No @NotNull = optional field

    // getters, setters, enum...
}
```

**Annotation Reference:**

| Annotation | ADR Requirement |
|------------|-----------------|
| `@EventSchema(name, version)` | Schema identification with major version |
| `@JsonClassDescription` | Class-level description in schema |
| `@JsonPropertyDescription` | Field descriptions in schema |
| `@NotNull` | Marks field as required |
| `@Pattern` | Regex validation pattern |
| `enum` | Generates constrained enum values |

### 2. Generate Schemas

Run the schema generator to create JSON Schema files:

```bash
./gradlew generateSchemas
```

This scans for `@EventSchema` annotated classes and outputs to `src/main/resources/schemas/`:

```
src/main/resources/schemas/
└── WorkOrderStatusChanged.v1.json
```

**Important:** Schemas must be committed to the repository (per ADR).

### 3. Schema Discovery Endpoint

Schemas are served on the management interface at `/q/event-schemas`:

```bash
# List available schemas
curl http://localhost:9000/q/event-schemas

# Get specific schema
curl http://localhost:9000/q/event-schemas/WorkOrderStatusChanged.v1.json
```

The `$id` in each schema follows the ADR format:
```
https://{service}.lb.fb/q/event-schemas/{SchemaName}.v{major}.json
```

### 4. Publish Events with Validation

Use `EventPublisher` to validate and publish events (ADR: reject invalid events at publish time):

```java
@Inject
EventPublisher eventPublisher;

public void updateWorkOrderStatus(String workOrderId, WorkOrderStatus newStatus) {
    WorkOrderStatusChanged event = new WorkOrderStatusChanged();
    event.setWorkOrderId(workOrderId);
    event.setNewStatus(newStatus);
    event.setUpdatedAt(Instant.now().toString());

    eventPublisher.publish(event);  // Validates against schema before publishing
}
```

### 5. Compatibility Checking (CI)

Add compatibility checking to CI to detect breaking changes (ADR requirement):

```java
JsonSchemaCompatibilityChecker checker = new JsonSchemaCompatibilityChecker();
List<BreakingChange> changes = checker.check(baselineSchema, currentSchema);

if (!changes.isEmpty()) {
    // Breaking change detected - requires major version bump
}
```

## Naming Conventions (per ADR)

| Field | Format | Example |
|-------|--------|---------|
| `source` | `com.fullbay.{domain}` | `com.fullbay.workorders` |
| `detail-type` | PascalCase, past tense, versioned | `WorkOrderStatusChanged.v1` |
| Schema filename | `{EventName}.v{major}.json` | `WorkOrderStatusChanged.v1.json` |

## Versioning Rules (per ADR)

| Change Type | Version Bump | Example |
|-------------|--------------|---------|
| Remove field, change type | **Major** | v1 → v2 |
| Add optional field | Minor | 1.0 → 1.1 |
| Documentation only | Patch | 1.0.0 → 1.0.1 |

Only major version appears in `$id` and filename because minor/patch changes are backward compatible.

## Project Structure

```
src/main/java/org/acme/events/
├── WorkOrderStatusChanged.java     # Event class with @EventSchema
├── EventPublisher.java             # Validates & publishes events
├── WorkOrderResource.java          # REST API using events
└── schema/
    ├── SchemaGeneratorMain.java    # Gradle task entry point
    └── EventSchemaResource.java    # Management endpoint

src/main/resources/
├── application.properties          # Management interface config
└── schemas/
    └── WorkOrderStatusChanged.v1.json  # Generated (committed)

src/test/java/org/acme/events/
└── EventSchemaAdrVerificationTest.java  # ADR compliance tests
```

## Running the Application

```bash
# Dev mode
./gradlew quarkusDev

# Application API (port 8080)
curl -X PUT http://localhost:8080/api/work-orders/WO-123/status \
  -H "Content-Type: application/json" \
  -d '{"previousStatus":"OPEN","newStatus":"IN_PROGRESS"}'

# Management API (port 9000)
curl http://localhost:9000/q/event-schemas
```

## Testing ADR Compliance

Run the verification tests:

```bash
./gradlew test
```

Tests verify:
- Schema `$id` format
- Payload wrapper structure
- Required vs optional fields
- Pattern validation
- Enum generation
- Management endpoint functionality
- Breaking change detection

## Dependencies

```groovy
// Event schema library
implementation 'com.fullbay.idp.eventschema.lib:idp-eventschema-lib:0.0.1'

// Required for schema generation scanning
implementation 'io.github.classgraph:classgraph:4.8.174'
```

## Related Guides

- [Event Schema Management ADR](link-to-adr) - Architecture decision record
- [idp-eventschema-lib](link-to-lib) - Schema generation library
- [Quarkus REST](https://quarkus.io/guides/rest) - REST framework guide

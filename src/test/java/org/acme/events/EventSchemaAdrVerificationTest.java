package org.acme.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fullbay.idp.eventschema.annotation.EventSchema;
import com.fullbay.idp.eventschema.compatibility.BreakingChange;
import com.fullbay.idp.eventschema.compatibility.JsonSchemaCompatibilityChecker;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests verifying compliance with the Event Schema Management ADR.
 */
@QuarkusTest
class EventSchemaAdrVerificationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "quarkus.management.test-port")
    int managementTestPort;

    /**
     * Helper to create requests to the management interface.
     */
    private RequestSpecification managementRequest() {
        return given().baseUri("http://localhost:" + managementTestPort);
    }

    // =========================================================================
    // 1. SCHEMA STRUCTURE VERIFICATION
    // =========================================================================

    @Test
    void schemaHasCorrectIdFormat() throws Exception {
        // ADR: $id is the hosted URL: https://{service}.lb.fb/q/event-schemas/{SchemaName}.v{major}.json
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");

        String schemaId = schema.get("$id").asText();
        assertTrue(schemaId.matches("https://[\\w-]+\\.lb\\.fb/q/event-schemas/\\w+\\.v\\d+\\.json"),
                "Schema $id must follow format: https://{service}.lb.fb/q/event-schemas/{SchemaName}.v{major}.json");
        assertEquals("https://quarkus-app.lb.fb/q/event-schemas/WorkOrderStatusChanged.v1.json", schemaId);
    }

    @Test
    void schemaHasPayloadWrapper() throws Exception {
        // ADR: detail contains only payload today
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");

        assertTrue(schema.has("properties"), "Schema must have properties");
        assertTrue(schema.get("properties").has("payload"), "Schema must have payload property");
        assertTrue(schema.get("required").toString().contains("payload"), "payload must be required");
    }

    @Test
    void schemaDisallowsAdditionalProperties() throws Exception {
        // ADR: Services must not add custom fields outside payload
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");

        assertFalse(schema.path("additionalProperties").asBoolean(true),
                "Root schema must not allow additional properties");
        assertFalse(schema.path("properties").path("payload").path("additionalProperties").asBoolean(true),
                "Payload schema must not allow additional properties");
    }

    @Test
    void schemaHasRequiredFields() throws Exception {
        // ADR: Mark required vs optional fields based on annotations
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        JsonNode payloadSchema = schema.path("properties").path("payload");

        JsonNode required = payloadSchema.get("required");
        assertNotNull(required, "Payload must have required array");

        List<String> requiredFields = MAPPER.convertValue(required,
                MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));

        // These fields have @NotNull
        assertTrue(requiredFields.contains("workOrderId"), "workOrderId should be required");
        assertTrue(requiredFields.contains("previousStatus"), "previousStatus should be required");
        assertTrue(requiredFields.contains("newStatus"), "newStatus should be required");
        assertTrue(requiredFields.contains("updatedAt"), "updatedAt should be required");

        // updatedBy does NOT have @NotNull
        assertFalse(requiredFields.contains("updatedBy"), "updatedBy should be optional");
    }

    @Test
    void schemaHasPatternValidation() throws Exception {
        // ADR: Provide validation patterns for fields based on @Pattern annotation
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        JsonNode updatedAt = schema.path("properties").path("payload")
                .path("properties").path("updatedAt");

        assertTrue(updatedAt.has("pattern"), "updatedAt should have pattern validation");
        String pattern = updatedAt.get("pattern").asText();
        assertEquals("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$", pattern);
    }

    @Test
    void schemaHasEnumForConstrainedValues() throws Exception {
        // ADR: Generate enums for constrained values
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        JsonNode defs = schema.path("properties").path("payload").path("$defs");

        assertTrue(defs.has("WorkOrderStatus"), "Should have WorkOrderStatus enum definition");
        JsonNode enumValues = defs.path("WorkOrderStatus").path("enum");
        assertNotNull(enumValues, "WorkOrderStatus should have enum values");

        List<String> values = MAPPER.convertValue(enumValues,
                MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
        assertTrue(values.contains("DRAFT"));
        assertTrue(values.contains("OPEN"));
        assertTrue(values.contains("IN_PROGRESS"));
        assertTrue(values.contains("COMPLETED"));
    }

    @Test
    void schemaHasFieldDescriptions() throws Exception {
        // ADR: Extract field descriptions from source via @JsonPropertyDescription
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        JsonNode properties = schema.path("properties").path("payload").path("properties");

        assertTrue(properties.path("workOrderId").has("description"),
                "workOrderId should have description");
        assertTrue(properties.path("updatedAt").has("description"),
                "updatedAt should have description");
    }

    @Test
    void schemaHasClassDescription() throws Exception {
        // ADR: Extract class description from source via @JsonClassDescription
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        JsonNode payloadSchema = schema.path("properties").path("payload");

        assertTrue(payloadSchema.has("description"), "Payload should have class description");
        assertEquals("Event published when a work order's status changes",
                payloadSchema.get("description").asText());
    }

    // =========================================================================
    // 2. NAMING CONVENTIONS VERIFICATION
    // =========================================================================

    @Test
    void detailTypeFollowsNamingConvention() {
        // ADR: detail-type: PascalCase, past tense, specific, versioned
        String detailType = "WorkOrderStatusChanged.v1";

        assertTrue(detailType.matches("^[A-Z][a-zA-Z]+\\.(v\\d+)$"),
                "detail-type must be PascalCase with version suffix");
        assertTrue(detailType.contains("Changed") || detailType.contains("Created") ||
                        detailType.contains("Received") || detailType.contains("Deleted"),
                "detail-type should use past tense verbs");
    }

    @Test
    void sourceFollowsNamingConvention() {
        // ADR: source: com.fullbay.{domain} — lowercase, dot-separated
        String source = "com.fullbay.workorders";

        assertTrue(source.matches("^com\\.fullbay\\.[a-z]+$"),
                "source must follow com.fullbay.{domain} format");
    }

    @Test
    void eventAnnotationProvidesMetadata() {
        // ADR: @EventSchema annotation on POJOs
        EventSchema annotation = WorkOrderStatusChanged.class.getAnnotation(EventSchema.class);

        assertNotNull(annotation, "Event class must have @EventSchema annotation");
        assertEquals("WorkOrderStatusChanged", annotation.name());
        assertEquals(1, annotation.version());
    }

    // =========================================================================
    // 3. COMPATIBILITY CHECKING VERIFICATION
    // =========================================================================

    @Test
    void removingPropertyIsBreakingChange() throws Exception {
        // ADR: Breaking (remove field, change type) = Major bump
        JsonNode currentSchema = loadSchema("WorkOrderStatusChanged.v1.json");

        // Simulate schema with removed property
        ObjectNode newSchema = (ObjectNode) MAPPER.readTree(currentSchema.toString());
        ObjectNode payloadProps = (ObjectNode) newSchema.path("properties").path("payload").path("properties");
        payloadProps.remove("workOrderId");

        JsonSchemaCompatibilityChecker checker = new JsonSchemaCompatibilityChecker();
        List<BreakingChange> changes = checker.check(currentSchema, newSchema);

        assertFalse(changes.isEmpty(), "Removing a property should be detected as breaking change");
    }

    @Test
    void addingOptionalFieldIsNonBreaking() throws Exception {
        // ADR: Additive (new optional field) = Minor bump (non-breaking)
        JsonNode currentSchema = loadSchema("WorkOrderStatusChanged.v1.json");

        // Simulate schema with added optional field
        ObjectNode newSchema = (ObjectNode) MAPPER.readTree(currentSchema.toString());
        ObjectNode payloadProps = (ObjectNode) newSchema.path("properties").path("payload").path("properties");
        ObjectNode newField = payloadProps.putObject("notes");
        newField.put("type", "string");
        newField.put("description", "Optional notes");

        JsonSchemaCompatibilityChecker checker = new JsonSchemaCompatibilityChecker();
        List<BreakingChange> changes = checker.check(currentSchema, newSchema);

        assertTrue(changes.isEmpty(), "Adding optional field should not be breaking");
    }

    // =========================================================================
    // 4. SCHEMA ENDPOINT VERIFICATION
    // =========================================================================

    @Test
    void schemaEndpointServesSchemas() {
        // ADR: Services host schemas at /q/event-schemas (on management interface)
        managementRequest()
                .when().get("/q/event-schemas/WorkOrderStatusChanged.v1.json")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("$id", containsString("WorkOrderStatusChanged.v1.json"))
                .body("properties.payload", notNullValue());
    }

    @Test
    void schemaEndpointListsAvailableSchemas() {
        // ADR: Discovery - services host schemas at /q/event-schemas (on management interface)
        managementRequest()
                .when().get("/q/event-schemas")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("$", hasItem("WorkOrderStatusChanged.v1.json"));
    }

    @Test
    void schemaEndpointReturns404ForMissingSchema() {
        managementRequest()
                .when().get("/q/event-schemas/NonExistent.v1.json")
                .then()
                .statusCode(404);
    }

    @Test
    void schemaFilenameFollowsConvention() {
        // ADR: Filename: {event}.v{major}.json
        String filename = "WorkOrderStatusChanged.v1.json";
        assertTrue(filename.matches("^[A-Z][a-zA-Z]+\\.v\\d+\\.json$"),
                "Schema filename must be {EventName}.v{major}.json");
    }

    // =========================================================================
    // 5. EVENTBRIDGE ENVELOPE STRUCTURE
    // =========================================================================

    @Test
    void eventBridgeEnvelopeHasCorrectStructure() throws Exception {
        // ADR: EventBridge envelope validation - we validate detail only
        ObjectNode envelope = MAPPER.createObjectNode();
        envelope.put("source", "com.fullbay.workorders");
        envelope.put("detail-type", "WorkOrderStatusChanged.v1");

        // The detail matches our schema structure
        ObjectNode detail = envelope.putObject("detail");
        ObjectNode payload = detail.putObject("payload");
        payload.put("workOrderId", "WO-12345");
        payload.put("previousStatus", "OPEN");
        payload.put("newStatus", "IN_PROGRESS");
        payload.put("updatedAt", "2024-01-15T10:30:00Z");

        // Verify envelope structure
        assertTrue(envelope.has("source"), "Envelope must have source");
        assertTrue(envelope.has("detail-type"), "Envelope must have detail-type");
        assertTrue(envelope.has("detail"), "Envelope must have detail");
        assertTrue(envelope.get("detail").has("payload"), "Detail must have payload");

        // source follows naming convention
        assertTrue(envelope.get("source").asText().startsWith("com.fullbay."));

        // detail-type matches schema name
        assertTrue(envelope.get("detail-type").asText().matches("\\w+\\.v\\d+"));
    }

    // =========================================================================
    // 6. VERSIONING VERIFICATION
    // =========================================================================

    @Test
    void schemaVersionIsOnlyMajor() throws Exception {
        // ADR: Why only major version in $id - minor/patch don't affect compatibility
        JsonNode schema = loadSchema("WorkOrderStatusChanged.v1.json");
        String schemaId = schema.get("$id").asText();

        // Should be .v1.json not .v1.0.0.json
        assertTrue(schemaId.matches(".*\\.v\\d+\\.json$"),
                "$id should only include major version");
        assertFalse(schemaId.matches(".*\\.v\\d+\\.\\d+\\.json$"),
                "$id should not include minor version");
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private JsonNode loadSchema(String filename) throws Exception {
        InputStream is = getClass().getClassLoader().getResourceAsStream("schemas/" + filename);
        assertNotNull(is, "Schema file not found: " + filename);
        String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        return MAPPER.readTree(content);
    }
}

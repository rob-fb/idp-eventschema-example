package org.acme.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fullbay.idp.eventschema.annotation.EventSchema;
import com.fullbay.idp.eventschema.validator.NetworkntSchemaValidator;
import com.fullbay.idp.eventschema.validator.SchemaValidator;
import com.fullbay.idp.eventschema.validator.ValidationResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Service for publishing events to EventBridge with schema validation.
 * Validates events against their schemas before publishing as per ADR.
 */
@ApplicationScoped
public class EventPublisher {

    private static final String SOURCE_PREFIX = "com.fullbay.workorders";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final SchemaValidator validator = new NetworkntSchemaValidator();

    /**
     * Publishes an event after validating it against its schema.
     *
     * @param event The event payload to publish
     * @throws EventValidationException if the event fails schema validation
     * @throws EventPublishException if publishing fails
     */
    public void publish(Object event) {
        Class<?> eventClass = event.getClass();
        EventSchema annotation = eventClass.getAnnotation(EventSchema.class);

        if (annotation == null) {
            throw new IllegalArgumentException(
                    "Event class must be annotated with @EventSchema: " + eventClass.getName());
        }

        String schemaName = annotation.name();
        int version = annotation.version();
        String detailType = schemaName + ".v" + version;
        String schemaFile = detailType + ".json";

        // Load and validate against schema
        JsonNode schema = loadSchema(schemaFile);
        JsonNode eventJson = wrapPayload(event);

        ValidationResult result = validator.validate(eventJson, schema);
        if (!result.isValid()) {
            throw new EventValidationException(
                    "Event validation failed for " + detailType + ": " + result.getErrors());
        }

        // Build EventBridge envelope
        ObjectNode envelope = OBJECT_MAPPER.createObjectNode();
        envelope.put("source", SOURCE_PREFIX);
        envelope.put("detail-type", detailType);
        envelope.set("detail", eventJson);

        // TODO: Actually publish to EventBridge
        // For now, just log the event
        System.out.println("Publishing event: " + envelope.toPrettyString());
    }

    private JsonNode wrapPayload(Object event) {
        ObjectNode wrapper = OBJECT_MAPPER.createObjectNode();
        wrapper.set("payload", OBJECT_MAPPER.valueToTree(event));
        return wrapper;
    }

    private JsonNode loadSchema(String schemaFile) {
        try {
            InputStream is = Thread.currentThread()
                    .getContextClassLoader()
                    .getResourceAsStream("schemas/" + schemaFile);

            if (is == null) {
                throw new EventPublishException("Schema not found: " + schemaFile);
            }

            String schemaJson = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return OBJECT_MAPPER.readTree(schemaJson);
        } catch (IOException e) {
            throw new EventPublishException("Failed to load schema: " + schemaFile, e);
        }
    }

    public static class EventValidationException extends RuntimeException {
        public EventValidationException(String message) {
            super(message);
        }
    }

    public static class EventPublishException extends RuntimeException {
        public EventPublishException(String message) {
            super(message);
        }

        public EventPublishException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

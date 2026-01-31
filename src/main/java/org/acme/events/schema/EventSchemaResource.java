package org.acme.events.schema;

import io.quarkus.vertx.http.ManagementInterface;
import io.vertx.core.http.HttpServerResponse;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Management endpoint for serving event schemas.
 * Schemas are served at /q/event-schemas on the management port (default 9000).
 */
@ApplicationScoped
public class EventSchemaResource {

    private static final String SCHEMAS_PATH = "schemas/";
    private static final String BASE_PATH = "/q/event-schemas";

    /**
     * Register routes on the management interface.
     */
    void registerManagementRoutes(@Observes ManagementInterface mi) {
        Router router = mi.router();

        // List all schemas
        router.get(BASE_PATH).handler(this::listSchemas);

        // Get specific schema
        router.get(BASE_PATH + "/:schemaFile").handler(this::getSchema);
    }

    private void listSchemas(RoutingContext rc) {
        HttpServerResponse response = rc.response();
        response.putHeader("Content-Type", "application/json");

        List<String> schemas = discoverSchemas();
        String json = toJsonArray(schemas);

        response.end(json);
    }

    private void getSchema(RoutingContext rc) {
        HttpServerResponse response = rc.response();
        String schemaFile = rc.pathParam("schemaFile");

        // Validate filename format to prevent path traversal
        if (!schemaFile.matches("^[A-Za-z0-9]+\\.v\\d+\\.json$")) {
            response.setStatusCode(400)
                    .putHeader("Content-Type", "application/json")
                    .end("{\"error\": \"Invalid schema filename format\"}");
            return;
        }

        try {
            InputStream inputStream = Thread.currentThread()
                    .getContextClassLoader()
                    .getResourceAsStream(SCHEMAS_PATH + schemaFile);

            if (inputStream == null) {
                response.setStatusCode(404)
                        .putHeader("Content-Type", "application/json")
                        .end("{\"error\": \"Schema not found: " + schemaFile + "\"}");
                return;
            }

            String schema = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            response.putHeader("Content-Type", "application/json").end(schema);
        } catch (IOException e) {
            response.setStatusCode(500)
                    .putHeader("Content-Type", "application/json")
                    .end("{\"error\": \"Failed to read schema: " + e.getMessage() + "\"}");
        }
    }

    private List<String> discoverSchemas() {
        List<String> schemas = new ArrayList<>();
        // Scan for schema files in the schemas resource directory
        // For now, return known schemas - in production this would scan the directory
        try {
            InputStream is = Thread.currentThread()
                    .getContextClassLoader()
                    .getResourceAsStream(SCHEMAS_PATH + "WorkOrderStatusChanged.v1.json");
            if (is != null) {
                schemas.add("WorkOrderStatusChanged.v1.json");
                is.close();
            }
        } catch (IOException ignored) {
        }
        return schemas;
    }

    private String toJsonArray(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(items.get(i)).append("\"");
        }
        sb.append("]");
        return sb.toString();
    }
}

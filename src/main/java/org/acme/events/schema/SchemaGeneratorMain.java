package org.acme.events.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fullbay.idp.eventschema.annotation.EventSchema;
import com.fullbay.idp.eventschema.generator.SchemaGeneratorConfig;
import com.fullbay.idp.eventschema.generator.VictoolsSchemaGenerator;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.ScanResult;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Main class for generating JSON Schemas from @EventSchema annotated classes.
 * Run via Gradle: ./gradlew generateSchemas
 */
public class SchemaGeneratorMain {

    private static final String SERVICE_HOST = "quarkus-app.lb.fb";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    public static void main(String[] args) {
        String outputDir = args.length > 0 ? args[0] : "schemas";

        Path outputPath = Path.of(outputDir);
        try {
            Files.createDirectories(outputPath);
        } catch (IOException e) {
            System.err.println("Failed to create output directory: " + e.getMessage());
            System.exit(1);
        }

        SchemaGeneratorConfig config = SchemaGeneratorConfig.builder()
                .serviceHost(SERVICE_HOST)
                .basePath("q/event-schemas")
                .build();

        VictoolsSchemaGenerator generator = new VictoolsSchemaGenerator(config);

        int generated = 0;
        int failed = 0;

        // Scan for @EventSchema annotated classes
        try (ScanResult scanResult = new ClassGraph()
                .enableAllInfo()
                .acceptPackages("org.acme")
                .scan()) {

            for (ClassInfo classInfo : scanResult.getClassesWithAnnotation(EventSchema.class)) {
                Class<?> eventClass = classInfo.loadClass();
                EventSchema annotation = eventClass.getAnnotation(EventSchema.class);

                String schemaName = annotation.name();
                int version = annotation.version();
                String filename = schemaName + ".v" + version + ".json";

                try {
                    JsonNode schema = generator.generate(eventClass);
                    File outputFile = outputPath.resolve(filename).toFile();
                    OBJECT_MAPPER.writeValue(outputFile, schema);
                    System.out.println("Generated: " + filename);
                    generated++;
                } catch (Exception e) {
                    System.err.println("Failed to generate schema for " + classInfo.getName() + ": " + e.getMessage());
                    failed++;
                }
            }
        }

        System.out.println("\nSchema generation complete: " + generated + " generated, " + failed + " failed");

        if (failed > 0) {
            System.exit(1);
        }
    }
}

package com.dutydesk.contract.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Validates JSON against the schemas in src/test/resources/schemas. The schemas are the response contract. */
public final class Schemas {

    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
    private static final Map<String, JsonSchema> CACHE = new ConcurrentHashMap<>();

    private Schemas() {
    }

    public static void assertMatches(String schemaName, JsonNode json, String context) {
        JsonSchema schema = CACHE.computeIfAbsent(schemaName,
                name -> FACTORY.getSchema(SchemaLocation.of("classpath:schemas/" + name + ".json")));
        Set<ValidationMessage> errors = schema.validate(json);
        assertThat(errors)
                .withFailMessage("%s%n  body does not match schema '%s':%n    %s%n  body: %s", context, schemaName,
                        errors.stream().map(ValidationMessage::getMessage).collect(Collectors.joining("\n    ")), json)
                .isEmpty();
    }
}

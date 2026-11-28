package com.dutydesk.contract.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/** An HTTP response with assertions that print the request and body when they fail. */
public record Response(String request, int status, String contentType, String body) {

    public Response expectStatus(int expected) {
        assertThat(status)
                .withFailMessage("%s%n  expected HTTP %d but got %d%n  body: %s", request, expected, status, body)
                .isEqualTo(expected);
        return this;
    }

    /** Checks the body against src/test/resources/schemas/{schemaName}.json. */
    public Response matchesSchema(String schemaName) {
        Schemas.assertMatches(schemaName, json(), request);
        return this;
    }

    /** Status plus the standard error body: {message, httpStatus, date}. */
    public Response expectError(int expectedStatus) {
        return expectStatus(expectedStatus).matchesSchema("error");
    }

    public Response expectEmptyBody() {
        assertThat(body).withFailMessage("%s%n  expected an empty body but got: %s", request, body).isEmpty();
        return this;
    }

    public JsonNode json() {
        try {
            return Http.JSON.readTree(body);
        } catch (IOException e) {
            return fail("%s%n  body is not JSON: %s", request, body);
        }
    }

    /** The body of create endpoints: a bare JSON string holding a UUID. */
    public UUID uuid() {
        matchesSchema("uuid");
        return UUID.fromString(json().asText());
    }

    public List<JsonNode> list() {
        JsonNode node = json();
        assertThat(node.isArray()).withFailMessage("%s%n  expected a JSON array but got: %s", request, body).isTrue();
        List<JsonNode> items = new ArrayList<>();
        node.forEach(items::add);
        return items;
    }

    public List<String> ids() {
        return list().stream().map(n -> n.get("id").asText()).toList();
    }
}

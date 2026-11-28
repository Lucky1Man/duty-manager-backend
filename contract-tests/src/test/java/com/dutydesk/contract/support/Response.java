package com.dutydesk.contract.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/** An HTTP response with assertions that print the request and body when they fail. */
public record Response(String request, int status, Map<String, List<String>> headers, String body) {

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

    /** Status plus an RFC 7807 problem body whose "status" equals the HTTP status. */
    public Response expectError(int expectedStatus) {
        expectStatus(expectedStatus).matchesSchema("problem");
        assertThat(header("Content-Type")).as("%s content type", request).startsWith("application/problem+json");
        assertThat(json().get("status").asInt()).as("%s problem status", request).isEqualTo(expectedStatus);
        return this;
    }

    public Response expectEmptyBody() {
        assertThat(body).withFailMessage("%s%n  expected an empty body but got: %s", request, body).isEmpty();
        return this;
    }

    /** 204 with no body: the shape of every successful command that returns nothing. */
    public Response expectNoContent() {
        return expectStatus(Expect.NO_CONTENT).expectEmptyBody();
    }

    public String header(String name) {
        return headers.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .flatMap(e -> e.getValue().stream())
                .findFirst().orElse(null);
    }

    public JsonNode json() {
        try {
            return Http.JSON.readTree(body);
        } catch (IOException e) {
            return fail("%s%n  body is not JSON: %s", request, body);
        }
    }

    /** The id from a 201 response: {"id": "..."}. */
    public UUID createdId() {
        expectStatus(Expect.CREATED).matchesSchema("created");
        return UUID.fromString(json().get("id").asText());
    }

    /** The items of a page response; the page itself must match {schemaName}.json. */
    public List<JsonNode> items(String pageSchema) {
        matchesSchema(pageSchema);
        List<JsonNode> items = new ArrayList<>();
        json().get("items").forEach(items::add);
        return items;
    }

    public List<String> ids(String pageSchema) {
        return items(pageSchema).stream().map(n -> n.get("id").asText()).toList();
    }
}

package com.dutydesk.contract.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Creates test data through the public API only. Every participant and template gets a unique name, so the
 * suite can run against a database that already holds data and can be re-run without a reset.
 */
public final class Fixtures {

    public static final String PASSWORD = "Passw0rd-";

    private static Session admin;
    private static Optional<Session> guest;

    private Fixtures() {
    }

    public static synchronized Session admin() {
        if (admin == null) {
            admin = login(Config.ADMIN_EMAIL, Config.ADMIN_PASSWORD);
        }
        return admin;
    }

    /** The configured GUEST account, or empty when it cannot log in. */
    public static synchronized Optional<Session> guest() {
        if (guest == null) {
            Response response = loginRequest(Config.GUEST_EMAIL, Config.GUEST_PASSWORD);
            guest = response.status() == Expect.OK
                    ? Optional.of(toSession(response, Config.GUEST_PASSWORD))
                    : Optional.empty();
        }
        return guest;
    }

    public static Response loginRequest(String email, String password) {
        return Http.post("/api/v1/auth/jwt").json(Map.of("email", email, "password", password)).send();
    }

    public static Session login(String email, String password) {
        return toSession(loginRequest(email, password).expectStatus(Expect.OK), password);
    }

    private static Session toSession(Response response, String password) {
        JsonNode body = response.json();
        JsonNode participant = body.get("participant");
        return new Session(UUID.fromString(participant.get("id").asText()), participant.get("email").asText(),
                password, participant.get("fullName").asText(), body.get("token").asText());
    }

    public static Response registerRequest(String fullName, String email, String password) {
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", fullName);
        body.put("email", email);
        body.put("password", password);
        return Http.post("/api/v1/participants").as(admin()).json(body).send();
    }

    /** Registers a new participant (as admin) and logs them in. */
    public static Session newParticipant() {
        String fullName = Unique.name("Participant");
        String email = Unique.email();
        registerRequest(fullName, email, PASSWORD).createdId();
        return login(email, PASSWORD);
    }

    public record TemplateRef(UUID id, String name, String description) {
    }

    public static TemplateRef newTemplate() {
        return newTemplate(Unique.name("Description"));
    }

    public static TemplateRef newTemplate(String description) {
        String name = Unique.name("Template");
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("description", description);
        UUID id = Http.post("/api/v1/templates").as(admin()).json(body).send().createdId();
        return new TemplateRef(id, name, description);
    }

    public static Response recordRequest(Session as, UUID executorId, UUID templateId, String description) {
        Map<String, Object> body = new HashMap<>();
        body.put("executorId", executorId);
        body.put("templateId", templateId);
        body.put("description", description);
        return Http.post("/api/v1/execution-facts").as(as).json(body).send();
    }

    /** The executor records their own fact. */
    public static UUID recordFact(Session executor, UUID templateId, String description) {
        return recordRequest(executor, executor.id(), templateId, description).createdId();
    }

    public static UUID recordFact(Session executor) {
        return recordFact(executor, null, Unique.name("Did something"));
    }

    public static Response finishRequest(Session as, UUID factId) {
        return Http.post("/api/v1/execution-facts/" + factId + "/finish").as(as).send();
    }

    public static void finish(Session as, UUID factId) {
        finishRequest(as, factId).expectNoContent();
    }

    public static Response testifyRequest(Session witness, UUID factId) {
        return Http.post("/api/v1/execution-facts/" + factId + "/testimonies").as(witness).send();
    }

    public static UUID testify(Session witness, UUID factId) {
        return testifyRequest(witness, factId).createdId();
    }

    public static Response getFactRequest(Session as, UUID factId) {
        return Http.get("/api/v1/execution-facts/" + factId).as(as).send();
    }

    public static JsonNode getFact(Session as, UUID factId) {
        return getFactRequest(as, factId).expectStatus(Expect.OK).matchesSchema("execution-fact").json();
    }

    public static JsonNode getTemplate(Session as, UUID id) {
        return Http.get("/api/v1/templates/" + id).as(as).send()
                .expectStatus(Expect.OK).matchesSchema("template").json();
    }

    public static JsonNode getTemplateByName(Session as, String name) {
        return Http.get("/api/v1/templates/by-name/" + Http.segment(name)).as(as).send()
                .expectStatus(Expect.OK).matchesSchema("template").json();
    }
}

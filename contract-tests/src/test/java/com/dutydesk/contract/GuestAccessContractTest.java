package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Unique;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * GUEST accounts may only read, and see personal and descriptive text masked: the first two characters stay,
 * every other character becomes '*' (texts shorter than two characters become "***"). Ids and roles are never
 * masked. Skipped when no guest account is configured (see Config).
 */
class GuestAccessContractTest {

    private Session guest;

    @BeforeEach
    void guestAccount() {
        assumeTrue(Fixtures.guest().isPresent(), "No GUEST account can log in - guest tests skipped");
        guest = Fixtures.guest().orElseThrow();
    }

    static String masked(String text) {
        return text.length() < 2 ? "***" : text.substring(0, 2) + "*".repeat(text.length() - 2);
    }

    @Test
    void guestSeesParticipantsMasked() {
        Session participant = Fixtures.newParticipant();

        JsonNode seen = Http.get("/api/v1/participants/" + participant.id()).as(guest).send()
                .expectStatus(Expect.OK).matchesSchema("participant").json();

        assertThat(seen.get("id").asText()).isEqualTo(participant.id().toString());
        assertThat(seen.get("fullName").asText()).isEqualTo(masked(participant.fullName()));
        assertThat(seen.get("email").asText()).isEqualTo(masked(participant.email()));
        assertThat(seen.get("role").asText()).isEqualTo("PARTICIPANT");
    }

    @Test
    void guestSeesTemplatesMasked() {
        TemplateRef template = Fixtures.newTemplate("Mop the floor");

        JsonNode seen = Fixtures.getTemplate(guest, template.id());

        assertThat(seen.get("name").asText()).isEqualTo(masked(template.name()));
        assertThat(seen.get("description").asText()).isEqualTo(masked("Mop the floor"));
    }

    @Test
    void guestSeesFactsAndTheirTestimoniesMasked() {
        TemplateRef template = Fixtures.newTemplate("Mop the floor");
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, template.id(), null);
        Fixtures.testify(witness, factId);

        JsonNode fact = Fixtures.getFact(guest, factId);

        assertThat(fact.get("executorId").asText()).isEqualTo(executor.id().toString());
        assertThat(fact.get("executorFullName").asText()).isEqualTo(masked(executor.fullName()));
        assertThat(fact.get("templateName").asText()).isEqualTo(masked(template.name()));
        assertThat(fact.get("description").asText()).isEqualTo(masked("Mop the floor"));
        JsonNode testimony = fact.at("/testimonies/0");
        assertThat(testimony.get("witnessId").asText()).isEqualTo(witness.id().toString());
        assertThat(testimony.get("witnessFullName").asText()).isEqualTo(masked(witness.fullName()));

        JsonNode listed = Http.get("/api/v1/execution-facts/" + factId + "/testimonies").as(guest).send()
                .expectStatus(Expect.OK).matchesSchema("testimony-page").json().at("/items/0");
        assertThat(listed.get("witnessFullName").asText()).isEqualTo(masked(witness.fullName()));
    }

    @Test
    void guestCannotWrite() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Http.post("/api/v1/templates").as(guest).json(Map.of("name", Unique.name("Guest"))).send()
                .expectError(Expect.FORBIDDEN);
        Http.post("/api/v1/execution-facts").as(guest)
                .json(Map.of("executorId", guest.id().toString(), "description", "Guest work")).send()
                .expectError(Expect.FORBIDDEN);
        Fixtures.testifyRequest(guest, factId).expectError(Expect.FORBIDDEN);
        Fixtures.finishRequest(guest, factId).expectError(Expect.FORBIDDEN);
    }
}

package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/execution-facts/{id}/testimonies: participants confirm each other's work. */
class TestimonyContractTest {

    private static String testimoniesOf(UUID factId) {
        return "/api/v1/execution-facts/" + factId + "/testimonies";
    }

    @Test
    void witnessTestifiesAFactAndTheTestimonyAppearsOnIt() {
        TemplateRef template = Fixtures.newTemplate();
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, template.id(), null);

        UUID testimonyId = Fixtures.testifyRequest(witness, factId).expectStatus(Expect.CREATED).uuid();

        Eventually.check(() -> {
            JsonNode testimonies = Fixtures.getFact(executor, factId).get("testimonies");
            assertThat(testimonies).hasSize(1);
            assertTestimony(testimonies.get(0), testimonyId, witness, factId, template.name());
        });
    }

    @Test
    void testimoniesCanBeListedPerFact() {
        TemplateRef template = Fixtures.newTemplate();
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, template.id(), null);
        UUID testimonyId = Fixtures.testify(witness, factId);

        Eventually.check(() -> {
            List<JsonNode> testimonies = Http.get(testimoniesOf(factId)).as(executor).send()
                    .expectStatus(Expect.OK).matchesSchema("testimony-list").list();
            assertThat(testimonies).hasSize(1);
            assertTestimony(testimonies.get(0), testimonyId, witness, factId, template.name());
        });
    }

    @Test
    void testimonyListIsPaged() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, Fixtures.newTemplate().id(), null);
        UUID first = Fixtures.testify(Fixtures.newParticipant(), factId);
        UUID second = Fixtures.testify(Fixtures.newParticipant(), factId);

        List<String> ids = new ArrayList<>();
        for (int page = 0; page < 2; page++) {
            ids.addAll(Http.get(testimoniesOf(factId)).as(executor).query("page", page).query("pageSize", 1).send()
                    .expectStatus(Expect.OK).matchesSchema("testimony-list").ids());
        }

        assertThat(ids).containsExactlyInAnyOrder(first.toString(), second.toString());
    }

    @Test
    void sameWitnessCannotTestifyTwice() {
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        Fixtures.testify(witness, factId);

        Fixtures.testifyRequest(witness, factId).expectError(Expect.BAD_REQUEST);
    }

    /** QUIRK Q9: the executor may testify their own fact. */
    @Test
    void executorMayTestifyOwnFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.testifyRequest(executor, factId).expectStatus(Expect.CREATED).uuid();
    }

    @Test
    void testifyingUnknownFactIsRejected() {
        Fixtures.testifyRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    /** QUIRK Q10: testimonies of an unknown fact are an empty list, not "not found". */
    @Test
    void testimoniesOfUnknownFactAreEmpty() {
        assertThat(Http.get(testimoniesOf(UUID.randomUUID())).as(Fixtures.newParticipant()).send()
                .expectStatus(Expect.OK).list())
                .isEmpty();
    }

    private static void assertTestimony(JsonNode testimony, UUID id, Session witness, UUID factId, String templateName) {
        assertThat(testimony.get("id").asText()).isEqualTo(id.toString());
        assertThat(testimony.get("witnessId").asText()).isEqualTo(witness.id().toString());
        assertThat(testimony.get("witnessFullName").asText()).isEqualTo(witness.fullName());
        assertThat(testimony.get("executionFactId").asText()).isEqualTo(factId.toString());
        assertThat(testimony.get("templateName").asText()).isEqualTo(templateName);
        assertThat(testimony.get("timestamp").isTextual()).isTrue();
    }
}

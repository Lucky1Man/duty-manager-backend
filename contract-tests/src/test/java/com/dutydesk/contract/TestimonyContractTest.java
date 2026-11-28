package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/execution-facts/{id}/testimonies: participants confirm each other's work. Oldest testimony first. */
class TestimonyContractTest {

    private static final String PAGE = "testimony-page";

    private static String testimoniesOf(UUID factId) {
        return "/api/v1/execution-facts/" + factId + "/testimonies";
    }

    @Test
    void witnessTestifiesAFactAndTheTestimonyAppearsOnIt() {
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, Fixtures.newTemplate().id(), null);

        UUID testimonyId = Fixtures.testifyRequest(witness, factId).createdId();

        Eventually.check(() -> {
            JsonNode testimonies = Fixtures.getFact(executor, factId).get("testimonies");
            assertThat(testimonies).hasSize(1);
            assertTestimony(testimonies.get(0), testimonyId, witness);
        });
    }

    @Test
    void testimoniesCanBeListedPerFact() {
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor, Fixtures.newTemplate().id(), null);
        UUID testimonyId = Fixtures.testify(witness, factId);

        Eventually.check(() -> {
            List<JsonNode> testimonies = Http.get(testimoniesOf(factId)).as(executor).send()
                    .expectStatus(Expect.OK).items(PAGE);
            assertThat(testimonies).hasSize(1);
            assertTestimony(testimonies.get(0), testimonyId, witness);
        });
    }

    @Test
    void testimoniesOfAFactWithoutTemplateCanBeListed() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        UUID testimonyId = Fixtures.testify(Fixtures.newParticipant(), factId);

        assertThat(Http.get(testimoniesOf(factId)).as(executor).send().expectStatus(Expect.OK).ids(PAGE))
                .containsExactly(testimonyId.toString());
    }

    @Test
    void testimoniesAreSortedOldestFirstAndPaged() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        UUID first = Fixtures.testify(Fixtures.newParticipant(), factId);
        UUID second = Fixtures.testify(Fixtures.newParticipant(), factId);

        List<String> paged = new ArrayList<>();
        for (int page = 0; page < 2; page++) {
            JsonNode body = Http.get(testimoniesOf(factId)).as(executor).query("page", page).query("pageSize", 1)
                    .send().expectStatus(Expect.OK).matchesSchema(PAGE).json();
            assertThat(body.get("totalItems").asLong()).isEqualTo(2);
            assertThat(body.get("totalPages").asInt()).isEqualTo(2);
            body.get("items").forEach(t -> paged.add(t.get("id").asText()));
        }

        assertThat(paged).containsExactly(first.toString(), second.toString());
        List<String> onFact = new ArrayList<>();
        Fixtures.getFact(executor, factId).get("testimonies").forEach(t -> onFact.add(t.get("id").asText()));
        assertThat(onFact).containsExactly(first.toString(), second.toString());
    }

    @Test
    void sameWitnessCannotTestifyTwice() {
        Session executor = Fixtures.newParticipant();
        Session witness = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        Fixtures.testify(witness, factId);

        Fixtures.testifyRequest(witness, factId).expectError(Expect.CONFLICT);
    }

    /** QUIRK Q9: the executor may testify their own fact. */
    @Test
    void executorMayTestifyOwnFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.testifyRequest(executor, factId).createdId();
    }

    @Test
    void testifyingUnknownFactIsNotFound() {
        Fixtures.testifyRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    /** QUIRK Q10: testimonies of an unknown fact are an empty page, not "not found". */
    @Test
    void testimoniesOfUnknownFactAreEmpty() {
        assertThat(Http.get(testimoniesOf(UUID.randomUUID())).as(Fixtures.newParticipant()).send()
                .expectStatus(Expect.OK).items(PAGE))
                .isEmpty();
    }

    private static void assertTestimony(JsonNode testimony, UUID id, Session witness) {
        assertThat(testimony.get("id").asText()).isEqualTo(id.toString());
        assertThat(testimony.get("witnessId").asText()).isEqualTo(witness.id().toString());
        assertThat(testimony.get("witnessFullName").asText()).isEqualTo(witness.fullName());
        assertThat(testimony.get("timestamp").isTextual()).isTrue();
    }
}

package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Response;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Times;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/execution-facts: recording, reading, finishing and deleting a single fact. */
class ExecutionFactContractTest {

    private static final String FACTS = "/api/v1/execution-facts";

    @Test
    void recordingWithATemplateCopiesItsDescription() {
        TemplateRef template = Fixtures.newTemplate("Take out the trash");
        Session participant = Fixtures.newParticipant();

        Response response = Fixtures.recordRequest(participant, participant.id(), template.id(), null);
        UUID factId = response.createdId();

        assertThat(response.header("Location")).isEqualTo(FACTS + "/" + factId);
        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(participant, factId);
            assertThat(fact.get("id").asText()).isEqualTo(factId.toString());
            assertThat(fact.get("executorId").asText()).isEqualTo(participant.id().toString());
            assertThat(fact.get("executorFullName").asText()).isEqualTo(participant.fullName());
            assertThat(fact.get("templateId").asText()).isEqualTo(template.id().toString());
            assertThat(fact.get("templateName").asText()).isEqualTo(template.name());
            assertThat(fact.get("description").asText()).isEqualTo("Take out the trash");
            assertThat(fact.get("finishTime").isNull()).isTrue();
            assertThat(fact.get("testimonies")).isEmpty();
        });
    }

    @Test
    void recordingWithoutATemplateKeepsTheGivenDescription() {
        Session participant = Fixtures.newParticipant();

        UUID factId = Fixtures.recordFact(participant, null, "Fixed the printer");

        JsonNode fact = Fixtures.getFact(participant, factId);
        assertThat(fact.get("templateId").isNull()).isTrue();
        assertThat(fact.get("templateName").isNull()).isTrue();
        assertThat(fact.get("description").asText()).isEqualTo("Fixed the printer");
    }

    @Test
    void explicitDescriptionWinsOverTheTemplateDescription() {
        TemplateRef template = Fixtures.newTemplate("Template text");
        Session participant = Fixtures.newParticipant();

        UUID factId = Fixtures.recordFact(participant, template.id(), "Own text");

        assertThat(Fixtures.getFact(participant, factId).get("description").asText()).isEqualTo("Own text");
    }

    @Test
    void blankDescriptionFallsBackToTheTemplateDescription() {
        TemplateRef template = Fixtures.newTemplate("Template text");
        Session participant = Fixtures.newParticipant();

        UUID factId = Fixtures.recordFact(participant, template.id(), "   ");

        assertThat(Fixtures.getFact(participant, factId).get("description").asText()).isEqualTo("Template text");
    }

    @Test
    void factKeepsItsDescriptionButFollowsTemplateRenames() {
        TemplateRef template = Fixtures.newTemplate("Original text");
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant, template.id(), null);
        String newName = template.name() + " renamed";

        Http.put("/api/v1/templates/" + template.id()).as(Fixtures.admin())
                .json(Map.of("name", newName, "description", "Changed text")).send()
                .expectNoContent();

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(participant, factId);
            assertThat(fact.get("description").asText()).isEqualTo("Original text");
            assertThat(fact.get("templateName").asText()).isEqualTo(newName);
        });
    }

    @Test
    void factNeedsADescriptionOrATemplate() {
        Session participant = Fixtures.newParticipant();

        JsonNode problem = Fixtures.recordRequest(participant, participant.id(), null, null)
                .expectError(Expect.BAD_REQUEST).json();

        assertThat(ParticipantContractTest.fieldsOf(problem)).containsExactly((String) null);
    }

    @Test
    void factNeedsAnExecutor() {
        Session participant = Fixtures.newParticipant();

        JsonNode problem = Fixtures.recordRequest(participant, null, null, "No executor")
                .expectError(Expect.BAD_REQUEST).json();

        assertThat(ParticipantContractTest.fieldsOf(problem)).containsExactly("executorId");
    }

    @Test
    void unknownExecutorIsRejectedWithoutLeakingInternals() {
        String detail = Fixtures.recordRequest(Fixtures.admin(), UUID.randomUUID(), null, "Ghost work")
                .expectError(Expect.UNKNOWN_REFERENCE).json().get("detail").asText();

        assertThat(detail).doesNotContainIgnoringCase("insert into").doesNotContainIgnoringCase("constraint");
    }

    @Test
    void unknownTemplateIsRejected() {
        Session participant = Fixtures.newParticipant();

        Fixtures.recordRequest(participant, participant.id(), UUID.randomUUID(), null)
                .expectError(Expect.UNKNOWN_REFERENCE);
    }

    @Test
    void participantCannotRecordAFactForSomeoneElse() {
        Session recorder = Fixtures.newParticipant();
        Session executor = Fixtures.newParticipant();

        Fixtures.recordRequest(recorder, executor.id(), null, "On behalf").expectError(Expect.NOT_OWNER);
        Fixtures.recordRequest(recorder, UUID.randomUUID(), null, "On behalf").expectError(Expect.NOT_OWNER);
    }

    @Test
    void adminRecordsAFactForAnyone() {
        Session executor = Fixtures.newParticipant();

        UUID factId = Fixtures.recordRequest(Fixtures.admin(), executor.id(), null, "On behalf").createdId();

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(executor, factId);
            assertThat(fact.get("executorId").asText()).isEqualTo(executor.id().toString());
            assertThat(fact.get("executorFullName").asText()).isEqualTo(executor.fullName());
        });
    }

    @Test
    void unknownFactIsNotFound() {
        Fixtures.getFactRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    @Test
    void factIdMustBeAUuid() {
        Http.get(FACTS + "/not-a-uuid").as(Fixtures.newParticipant()).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void executorFinishesOwnFact() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);

        Fixtures.finishRequest(participant, factId).expectNoContent();

        JsonNode fact = Fixtures.getFact(participant, factId);
        assertThat(fact.get("finishTime").isNull()).isFalse();
        assertThat(Times.instant(fact.get("finishTime"))).isAfterOrEqualTo(Times.instant(fact.get("startTime")));
    }

    @Test
    void finishingTwiceIsAConflict() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);
        Fixtures.finish(participant, factId);

        Fixtures.finishRequest(participant, factId).expectError(Expect.CONFLICT);
    }

    @Test
    void participantCannotFinishSomeoneElsesFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.finishRequest(Fixtures.newParticipant(), factId).expectError(Expect.NOT_OWNER);

        assertThat(Fixtures.getFact(executor, factId).get("finishTime").isNull()).isTrue();
    }

    @Test
    void adminFinishesAnyFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.finishRequest(Fixtures.admin(), factId).expectNoContent();

        assertThat(Fixtures.getFact(executor, factId).get("finishTime").isNull()).isFalse();
    }

    @Test
    void finishingUnknownFactIsNotFound() {
        Fixtures.finishRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    @Test
    void executorDeletesOwnFact() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);

        Http.delete(FACTS + "/" + factId).as(participant).send().expectNoContent();

        Fixtures.getFactRequest(participant, factId).expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletingATestifiedFactIsAConflict() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        Fixtures.testify(Fixtures.newParticipant(), factId);

        Http.delete(FACTS + "/" + factId).as(executor).send().expectError(Expect.CONFLICT);

        Fixtures.getFactRequest(executor, factId).expectStatus(Expect.OK);
    }

    @Test
    void participantCannotDeleteSomeoneElsesFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Http.delete(FACTS + "/" + factId).as(Fixtures.newParticipant()).send().expectError(Expect.NOT_OWNER);

        Fixtures.getFactRequest(executor, factId).expectStatus(Expect.OK);
    }

    @Test
    void adminDeletesAnyFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Http.delete(FACTS + "/" + factId).as(Fixtures.admin()).send().expectNoContent();

        Fixtures.getFactRequest(executor, factId).expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletingUnknownFactIsNotFound() {
        Http.delete(FACTS + "/" + UUID.randomUUID()).as(Fixtures.newParticipant()).send()
                .expectError(Expect.NOT_FOUND);
    }
}

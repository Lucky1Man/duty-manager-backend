package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Times;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/execution-facts: recording, reading, finishing and deleting a single fact. */
class ExecutionFactContractTest {

    @Test
    void recordingWithATemplateCopiesItsDescription() {
        TemplateRef template = Fixtures.newTemplate("Take out the trash");
        Session participant = Fixtures.newParticipant();

        UUID factId = Fixtures.recordRequest(participant, participant.id(), template.id(), null)
                .expectStatus(Expect.CREATED)
                .uuid();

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
                .expectStatus(Expect.OK);

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(participant, factId);
            assertThat(fact.get("description").asText()).isEqualTo("Original text");
            assertThat(fact.get("templateName").asText()).isEqualTo(newName);
        });
    }

    @Test
    void factNeedsADescriptionOrATemplate() {
        Session participant = Fixtures.newParticipant();

        Fixtures.recordRequest(participant, participant.id(), null, null).expectError(Expect.BAD_REQUEST);
    }

    @Test
    void factNeedsAnExecutor() {
        Session participant = Fixtures.newParticipant();

        Fixtures.recordRequest(participant, null, null, "No executor").expectError(Expect.BAD_REQUEST);
    }

    @Test
    void unknownExecutorIsRejected() {
        Session participant = Fixtures.newParticipant();

        Fixtures.recordRequest(participant, UUID.randomUUID(), null, "Ghost work")
                .expectError(Expect.UNKNOWN_REFERENCE);
    }

    /** QUIRK Q7: any participant may record a fact for another participant. */
    @Test
    void participantMayRecordAFactForSomeoneElse() {
        Session recorder = Fixtures.newParticipant();
        Session executor = Fixtures.newParticipant();

        UUID factId = Fixtures.recordRequest(recorder, executor.id(), null, "On behalf")
                .expectStatus(Expect.CREATED).uuid();

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(recorder, factId);
            assertThat(fact.get("executorId").asText()).isEqualTo(executor.id().toString());
            assertThat(fact.get("executorFullName").asText()).isEqualTo(executor.fullName());
        });
    }

    @Test
    void unknownFactIsNotFound() {
        Fixtures.getFactRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    @Test
    void executorFinishesOwnFact() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);

        Fixtures.finishRequest(participant, factId).expectStatus(Expect.OK).expectEmptyBody();

        JsonNode fact = Fixtures.getFact(participant, factId);
        assertThat(fact.get("finishTime").isNull()).isFalse();
        assertThat(Times.instant(fact.get("finishTime"))).isAfterOrEqualTo(Times.instant(fact.get("startTime")));
    }

    @Test
    void factCannotBeFinishedTwice() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);
        Fixtures.finish(participant, factId);

        Fixtures.finishRequest(participant, factId).expectError(Expect.BAD_REQUEST);
    }

    @Test
    void participantCannotFinishSomeoneElsesFact() {
        Session executor = Fixtures.newParticipant();
        Session other = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.finishRequest(other, factId).expectError(Expect.NOT_OWNER);

        assertThat(Fixtures.getFact(executor, factId).get("finishTime").isNull()).isTrue();
    }

    @Test
    void adminFinishesAnyFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Fixtures.finishRequest(Fixtures.admin(), factId).expectStatus(Expect.OK);

        assertThat(Fixtures.getFact(executor, factId).get("finishTime").isNull()).isFalse();
    }

    @Test
    void finishingUnknownFactIsNotFound() {
        Fixtures.finishRequest(Fixtures.newParticipant(), UUID.randomUUID()).expectError(Expect.NOT_FOUND);
    }

    @Test
    void finishRequiresAUuidBody() {
        Http.post("/api/v1/execution-facts/finished").as(Fixtures.newParticipant()).json("not-a-uuid").send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void executorDeletesOwnFact() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);

        Http.delete("/api/v1/execution-facts/" + factId).as(participant).send()
                .expectStatus(Expect.OK).expectEmptyBody();

        Fixtures.getFactRequest(participant, factId).expectError(Expect.NOT_FOUND);
    }

    @Test
    void testifiedFactCannotBeDeleted() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        Fixtures.testify(Fixtures.newParticipant(), factId);

        Http.delete("/api/v1/execution-facts/" + factId).as(executor).send().expectError(Expect.BAD_REQUEST);

        Fixtures.getFactRequest(executor, factId).expectStatus(Expect.OK);
    }

    /** QUIRK Q8: deleting someone else's fact answers 200 but deletes nothing. */
    @Test
    void deletingSomeoneElsesFactIsIgnored() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Http.delete("/api/v1/execution-facts/" + factId).as(Fixtures.newParticipant()).send()
                .expectStatus(Expect.OK);

        Fixtures.getFactRequest(executor, factId).expectStatus(Expect.OK);
    }

    @Test
    void adminDeletesAnyFact() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);

        Http.delete("/api/v1/execution-facts/" + factId).as(Fixtures.admin()).send().expectStatus(Expect.OK);

        Fixtures.getFactRequest(executor, factId).expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletingUnknownFactIsNotFound() {
        Http.delete("/api/v1/execution-facts/" + UUID.randomUUID()).as(Fixtures.newParticipant()).send()
                .expectError(Expect.NOT_FOUND);
    }
}

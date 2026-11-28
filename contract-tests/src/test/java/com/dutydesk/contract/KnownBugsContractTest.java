package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Unique;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The intended behavior where the monolith is broken today (crashes, security holes, missing validation).
 * Each test is disabled with the bug id from contract-tests/README.md. Remove @Disabled once the bug is fixed;
 * a new implementation should pass these from the start.
 */
class KnownBugsContractTest {

    @Test
    @Disabled("B1: a malformed JWT gets 200 with an empty body instead of 401")
    void malformedTokenIsRejected() {
        Http.get("/api/v1/participants").bearer("not.a.jwt").send().expectError(Expect.UNAUTHORIZED);
    }

    @Test
    @Disabled("B2: admin-only template rules are shadowed by the generic POST/PUT/DELETE rule")
    void participantCannotCreateTemplates() {
        Http.post("/api/v1/templates").as(Fixtures.newParticipant()).json(Map.of("name", Unique.name("Sneaky"))).send()
                .expectError(Expect.FORBIDDEN);
    }

    @Test
    @Disabled("B2: admin-only template rules are shadowed by the generic POST/PUT/DELETE rule")
    void participantCannotUpdateTemplates() {
        TemplateRef template = Fixtures.newTemplate();

        Http.put("/api/v1/templates/" + template.id()).as(Fixtures.newParticipant())
                .json(Map.of("description", "Hijacked")).send()
                .expectError(Expect.FORBIDDEN);
    }

    @Test
    @Disabled("B2: admin-only template rules are shadowed by the generic POST/PUT/DELETE rule")
    void participantCannotDeleteTemplates() {
        TemplateRef template = Fixtures.newTemplate();

        Http.delete("/api/v1/templates/" + template.id()).as(Fixtures.newParticipant()).send()
                .expectError(Expect.FORBIDDEN);
    }

    @Test
    @Disabled("B3: a body without required fields crashes (NPE in PasswordValidator) and is reported as 401")
    void registrationWithoutFieldsIsABadRequest() {
        Http.post("/api/v1/participants").as(Fixtures.admin()).json(Map.of()).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    @Disabled("B4: an unknown templateId crashes (EntityNotFoundException) and is reported as 401")
    void unknownTemplateIsRejectedWhenRecording() {
        Session participant = Fixtures.newParticipant();

        Fixtures.recordRequest(participant, participant.id(), UUID.randomUUID(), null)
                .expectError(Expect.UNKNOWN_REFERENCE);
    }

    @Test
    @Disabled("B5: listing testimonies of a fact without a template crashes (NPE) and is reported as 401")
    void testimoniesOfAFactWithoutTemplateCanBeListed() {
        Session executor = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(executor);
        Fixtures.testify(Fixtures.newParticipant(), factId);

        assertThat(Http.get("/api/v1/execution-facts/" + factId + "/testimonies").as(executor).send()
                .expectStatus(Expect.OK).matchesSchema("testimony-list").list())
                .hasSize(1)
                .allSatisfy(t -> assertThat(t.get("templateName").isNull()).isTrue());
    }

    @Test
    @Disabled("B6: page and pageSize have defaults but the endpoint only matches when both are given; otherwise 401")
    void templateListWorksWithoutPagingParameters() {
        assertThat(Http.get("/api/v1/templates").as(Fixtures.newParticipant()).send()
                .expectStatus(Expect.OK).matchesSchema("template-list").list())
                .hasSizeLessThanOrEqualTo(50);
    }

    @Test
    @Disabled("B7: TimeZoneFilter never clears its ThreadLocal, so a request without the header reuses an old zone")
    void requestWithoutTimeZoneHeaderIsAnsweredInUtc() {
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant);
        for (int i = 0; i < 20; i++) {
            Http.get("/api/v1/execution-facts/" + factId).as(participant).timeZone("America/New_York").send();
        }

        for (int i = 0; i < 20; i++) {
            assertThat(Http.get("/api/v1/execution-facts/" + factId).as(participant).withoutTimeZone().send()
                    .expectStatus(Expect.OK).json().get("startTime").asText())
                    .endsWith("Z");
        }
    }

    @Test
    @Disabled("B8: the new password is not validated on password change")
    void passwordChangeValidatesTheNewPassword() {
        Session participant = Fixtures.newParticipant();

        Http.post("/api/v1/participants/" + participant.id() + "/password").as(participant)
                .json(Map.of("oldPassword", Fixtures.PASSWORD, "newPassword", "short")).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    @Disabled("B9: anyone who knows the old password can change another participant's password")
    void participantCannotChangeSomeoneElsesPassword() {
        Session victim = Fixtures.newParticipant();

        Http.post("/api/v1/participants/" + victim.id() + "/password").as(Fixtures.newParticipant())
                .json(Map.of("oldPassword", Fixtures.PASSWORD, "newPassword", "N3w-Passw0rd")).send()
                .expectError(Expect.FORBIDDEN);
    }

    @Test
    @Disabled("B10: database errors (SQL text, constraint names) are returned to the client")
    void errorsDoNotLeakSql() {
        Session participant = Fixtures.newParticipant();

        String message = Fixtures.recordRequest(participant, UUID.randomUUID(), null, "Ghost work")
                .expectError(Expect.UNKNOWN_REFERENCE).json().get("message").asText();

        assertThat(message).doesNotContainIgnoringCase("insert into").doesNotContainIgnoringCase("constraint");
    }
}

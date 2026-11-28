package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Unique;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/participants: registration, lookup, listing, password change. */
class ParticipantContractTest {

    private static final String PARTICIPANTS = "/api/v1/participants";

    @Test
    void adminRegistersAParticipantAndGetsItsId() {
        String fullName = Unique.name("Registered");
        String email = Unique.email();

        UUID id = Fixtures.registerRequest(fullName, email, Fixtures.PASSWORD).expectStatus(Expect.CREATED).uuid();

        JsonNode participant = Http.get(PARTICIPANTS + "/" + id).as(Fixtures.admin()).send()
                .expectStatus(Expect.OK)
                .matchesSchema("participant")
                .json();
        assertThat(participant.get("id").asText()).isEqualTo(id.toString());
        assertThat(participant.get("fullName").asText()).isEqualTo(fullName);
        assertThat(participant.get("email").asText()).isEqualTo(email);
        assertThat(participant.at("/role/name").asText()).isEqualTo("PARTICIPANT");
        assertThat(participant.get("jwt").isNull()).isTrue();
    }

    @Test
    void participantCanBeFoundByIdAndByEmail() {
        Session participant = Fixtures.newParticipant();

        JsonNode byId = Http.get(PARTICIPANTS + "/" + participant.id()).as(participant).send()
                .expectStatus(Expect.OK).matchesSchema("participant").json();
        JsonNode byEmail = Http.get(PARTICIPANTS + "/" + Http.segment(participant.email())).as(participant).send()
                .expectStatus(Expect.OK).matchesSchema("participant").json();

        assertThat(byEmail).isEqualTo(byId);
    }

    @Test
    void registeredParticipantCanLogIn() {
        String email = Unique.email();
        Fixtures.registerRequest(Unique.name("Login"), email, Fixtures.PASSWORD).expectStatus(Expect.CREATED);

        Fixtures.loginRequest(email, Fixtures.PASSWORD).expectStatus(Expect.OK).matchesSchema("login-response");
    }

    @Test
    void duplicateEmailIsRejected() {
        Session existing = Fixtures.newParticipant();

        Fixtures.registerRequest(Unique.name("Duplicate"), existing.email(), Fixtures.PASSWORD)
                .expectError(Expect.BAD_REQUEST);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "invalid email             | Valid Name | not-an-email                | Passw0rd-",
            "password shorter than 8   | Valid Name | {email}                     | Pass0-",
            "password longer than 72   | Valid Name | {email}                     | {longPassword}",
            "password with ! character | Valid Name | {email}                     | Passw0rd!",
            "empty full name           | ''         | {email}                     | Passw0rd-",
            "full name over 100 chars  | {longName} | {email}                     | Passw0rd-"
    })
    void invalidRegistrationIsRejected(String caseName, String fullName, String email, String password) {
        Fixtures.registerRequest(
                        fullName.replace("{longName}", "n".repeat(101)),
                        email.replace("{email}", Unique.email()),
                        password.replace("{longPassword}", "P0-" + "a".repeat(70)))
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void onlyAdminCanRegisterParticipants() {
        Session participant = Fixtures.newParticipant();

        Http.post(PARTICIPANTS).as(participant)
                .json(Map.of("fullName", Unique.name("Sneaky"), "email", Unique.email(), "password", Fixtures.PASSWORD))
                .send()
                .expectError(Expect.FORBIDDEN);
    }

    @Test
    void unknownParticipantIsNotFound() {
        Session admin = Fixtures.admin();

        Http.get(PARTICIPANTS + "/" + UUID.randomUUID()).as(admin).send().expectError(Expect.NOT_FOUND);
        Http.get(PARTICIPANTS + "/" + Http.segment(Unique.email())).as(admin).send().expectError(Expect.NOT_FOUND);
    }

    @Test
    void participantListIsPaged() {
        Fixtures.newParticipant();
        Fixtures.newParticipant();
        Session admin = Fixtures.admin();

        assertThat(Http.get(PARTICIPANTS).as(admin).query("page", 0).query("pageSize", 1).send()
                .expectStatus(Expect.OK).matchesSchema("participant-list").list())
                .hasSize(1);
        assertThat(Http.get(PARTICIPANTS).as(admin).send()
                .expectStatus(Expect.OK).matchesSchema("participant-list").list())
                .hasSizeBetween(3, 200);
    }

    @Test
    void participantListRejectsInvalidPaging() {
        Session admin = Fixtures.admin();

        Http.get(PARTICIPANTS).as(admin).query("page", -1).send().expectError(Expect.BAD_REQUEST);
        Http.get(PARTICIPANTS).as(admin).query("pageSize", 201).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void participantChangesOwnPassword() {
        Session participant = Fixtures.newParticipant();
        String newPassword = "N3w-" + Unique.token();

        Http.post(PARTICIPANTS + "/" + Http.segment(participant.email()) + "/password").as(participant)
                .json(Map.of("oldPassword", Fixtures.PASSWORD, "newPassword", newPassword))
                .send()
                .expectStatus(Expect.OK)
                .expectEmptyBody();

        Fixtures.loginRequest(participant.email(), newPassword).expectStatus(Expect.OK);
        Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD).expectError(Expect.UNAUTHORIZED);
    }

    @Test
    void passwordChangeAcceptsIdAsIdentifier() {
        Session participant = Fixtures.newParticipant();
        String newPassword = "N3w-" + Unique.token();

        Http.post(PARTICIPANTS + "/" + participant.id() + "/password").as(participant)
                .json(Map.of("oldPassword", Fixtures.PASSWORD, "newPassword", newPassword))
                .send()
                .expectStatus(Expect.OK);

        Fixtures.loginRequest(participant.email(), newPassword).expectStatus(Expect.OK);
    }

    @Test
    void passwordChangeWithWrongOldPasswordIsRejected() {
        Session participant = Fixtures.newParticipant();

        Http.post(PARTICIPANTS + "/" + participant.id() + "/password").as(participant)
                .json(Map.of("oldPassword", "Wrong-Passw0rd", "newPassword", "N3w-Passw0rd"))
                .send()
                .expectError(Expect.BAD_REQUEST);

        Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD).expectStatus(Expect.OK);
    }
}

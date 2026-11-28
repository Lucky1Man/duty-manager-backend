package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Response;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Unique;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/participants: registration, lookup, listing, password change. */
class ParticipantContractTest {

    private static final String PARTICIPANTS = "/api/v1/participants";

    @Test
    void adminRegistersAParticipant() {
        String fullName = Unique.name("Registered");
        String email = Unique.email();

        Response response = Fixtures.registerRequest(fullName, email, Fixtures.PASSWORD);
        UUID id = response.createdId();

        assertThat(response.header("Location")).isEqualTo(PARTICIPANTS + "/" + id);
        JsonNode participant = Http.get(response.header("Location")).as(Fixtures.admin()).send()
                .expectStatus(Expect.OK)
                .matchesSchema("participant")
                .json();
        assertThat(participant.get("id").asText()).isEqualTo(id.toString());
        assertThat(participant.get("fullName").asText()).isEqualTo(fullName);
        assertThat(participant.get("email").asText()).isEqualTo(email);
        assertThat(participant.get("role").asText()).isEqualTo("PARTICIPANT");
    }

    @Test
    void participantCanBeFoundByEmail() {
        Session participant = Fixtures.newParticipant();

        JsonNode byId = Http.get(PARTICIPANTS + "/" + participant.id()).as(participant).send()
                .expectStatus(Expect.OK).matchesSchema("participant").json();
        JsonNode byEmail = Http.get(PARTICIPANTS + "/by-email/" + Http.segment(participant.email())).as(participant)
                .send().expectStatus(Expect.OK).matchesSchema("participant").json();

        assertThat(byEmail).isEqualTo(byId);
    }

    @Test
    void registeredParticipantCanLogIn() {
        String email = Unique.email();
        Fixtures.registerRequest(Unique.name("Login"), email, Fixtures.PASSWORD).createdId();

        Fixtures.loginRequest(email, Fixtures.PASSWORD).expectStatus(Expect.OK).matchesSchema("login-response");
    }

    @Test
    void duplicateEmailIsAConflict() {
        Session existing = Fixtures.newParticipant();

        Fixtures.registerRequest(Unique.name("Duplicate"), existing.email(), Fixtures.PASSWORD)
                .expectError(Expect.CONFLICT);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "invalid email             | email    | Valid Name | not-an-email | Passw0rd-",
            "password shorter than 8   | password | Valid Name | {email}      | Pass0-",
            "password longer than 72   | password | Valid Name | {email}      | {longPassword}",
            "password with ! character | password | Valid Name | {email}      | Passw0rd!",
            "empty full name           | fullName | ''         | {email}      | Passw0rd-",
            "full name over 100 chars  | fullName | {longName} | {email}      | Passw0rd-"
    })
    void invalidRegistrationNamesTheInvalidField(String caseName, String field, String fullName, String email,
                                                 String password) {
        JsonNode problem = Fixtures.registerRequest(
                        fullName.replace("{longName}", "n".repeat(101)),
                        email.replace("{email}", Unique.email()),
                        password.replace("{longPassword}", "P0-" + "a".repeat(70)))
                .expectError(Expect.BAD_REQUEST)
                .json();

        assertThat(fieldsOf(problem)).containsExactly(field);
    }

    @Test
    void missingFieldsAreAllReported() {
        JsonNode problem = Http.post(PARTICIPANTS).as(Fixtures.admin()).json(Map.of()).send()
                .expectError(Expect.BAD_REQUEST).json();

        assertThat(fieldsOf(problem)).containsExactlyInAnyOrder("email", "fullName", "password");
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
        Http.get(PARTICIPANTS + "/by-email/" + Http.segment(Unique.email())).as(admin).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void idMustBeAUuid() {
        Http.get(PARTICIPANTS + "/not-a-uuid").as(Fixtures.admin()).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void participantListIsPaged() {
        Fixtures.newParticipant();
        Fixtures.newParticipant();
        Session admin = Fixtures.admin();

        JsonNode firstPage = Http.get(PARTICIPANTS).as(admin).query("page", 0).query("pageSize", 1).send()
                .expectStatus(Expect.OK).matchesSchema("participant-page").json();
        assertThat(firstPage.get("items")).hasSize(1);
        assertThat(firstPage.get("page").asInt()).isZero();
        assertThat(firstPage.get("pageSize").asInt()).isEqualTo(1);
        assertThat(firstPage.get("totalItems").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(firstPage.get("totalPages").asLong()).isEqualTo(firstPage.get("totalItems").asLong());

        JsonNode defaults = Http.get(PARTICIPANTS).as(admin).send()
                .expectStatus(Expect.OK).matchesSchema("participant-page").json();
        assertThat(defaults.get("page").asInt()).isZero();
        assertThat(defaults.get("pageSize").asInt()).isEqualTo(50);
    }

    @Test
    void participantListRejectsInvalidPaging() {
        Session admin = Fixtures.admin();

        Http.get(PARTICIPANTS).as(admin).query("page", -1).send().expectError(Expect.BAD_REQUEST);
        Http.get(PARTICIPANTS).as(admin).query("pageSize", 0).send().expectError(Expect.BAD_REQUEST);
        Http.get(PARTICIPANTS).as(admin).query("pageSize", 201).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void participantChangesOwnPassword() {
        Session participant = Fixtures.newParticipant();
        String newPassword = "N3w-" + Unique.token();

        changePassword(participant, participant.id(), Fixtures.PASSWORD, newPassword).expectNoContent();

        Fixtures.loginRequest(participant.email(), newPassword).expectStatus(Expect.OK);
        Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD).expectError(Expect.UNAUTHORIZED);
    }

    @Test
    void adminChangesAnyonesPassword() {
        Session participant = Fixtures.newParticipant();
        String newPassword = "N3w-" + Unique.token();

        changePassword(Fixtures.admin(), participant.id(), Fixtures.PASSWORD, newPassword).expectNoContent();

        Fixtures.loginRequest(participant.email(), newPassword).expectStatus(Expect.OK);
    }

    @Test
    void participantCannotChangeSomeoneElsesPassword() {
        Session victim = Fixtures.newParticipant();

        changePassword(Fixtures.newParticipant(), victim.id(), Fixtures.PASSWORD, "N3w-Passw0rd")
                .expectError(Expect.FORBIDDEN);

        Fixtures.loginRequest(victim.email(), Fixtures.PASSWORD).expectStatus(Expect.OK);
    }

    @Test
    void passwordChangeWithWrongOldPasswordIsRejected() {
        Session participant = Fixtures.newParticipant();

        changePassword(participant, participant.id(), "Wrong-Passw0rd", "N3w-Passw0rd").expectError(Expect.BAD_REQUEST);

        Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD).expectStatus(Expect.OK);
    }

    @Test
    void newPasswordIsValidated() {
        Session participant = Fixtures.newParticipant();

        JsonNode problem = changePassword(participant, participant.id(), Fixtures.PASSWORD, "short")
                .expectError(Expect.BAD_REQUEST).json();

        assertThat(fieldsOf(problem)).containsExactly("newPassword");
        Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD).expectStatus(Expect.OK);
    }

    @Test
    void passwordChangeForUnknownParticipantIsNotFound() {
        changePassword(Fixtures.admin(), UUID.randomUUID(), Fixtures.PASSWORD, "N3w-Passw0rd")
                .expectError(Expect.NOT_FOUND);
    }

    private static Response changePassword(Session as, UUID participantId, String oldPassword, String newPassword) {
        return Http.post(PARTICIPANTS + "/" + participantId + "/password").as(as)
                .json(Map.of("oldPassword", oldPassword, "newPassword", newPassword))
                .send();
    }

    static List<String> fieldsOf(JsonNode problem) {
        List<String> fields = new ArrayList<>();
        problem.get("errors").forEach(e -> fields.add(e.get("field").isNull() ? null : e.get("field").asText()));
        return fields;
    }
}

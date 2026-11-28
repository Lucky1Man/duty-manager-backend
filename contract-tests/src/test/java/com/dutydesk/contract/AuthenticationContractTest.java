package com.dutydesk.contract;

import com.dutydesk.contract.support.Config;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** POST /api/v1/auth/jwt and token handling. */
class AuthenticationContractTest {

    @Test
    void loginReturnsTheParticipantAndAJwt() {
        Session participant = Fixtures.newParticipant();

        JsonNode body = Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD)
                .expectStatus(Expect.OK)
                .matchesSchema("login-response")
                .json();

        assertThat(body.get("id").asText()).isEqualTo(participant.id().toString());
        assertThat(body.get("email").asText()).isEqualTo(participant.email());
        assertThat(body.get("fullName").asText()).isEqualTo(participant.fullName());
        assertThat(body.at("/role/name").asText()).isEqualTo("PARTICIPANT");
    }

    @Test
    void adminLoginCarriesTheAdminRole() {
        JsonNode body = Fixtures.loginRequest(Config.ADMIN_EMAIL, Config.ADMIN_PASSWORD)
                .expectStatus(Expect.OK)
                .matchesSchema("login-response")
                .json();

        assertThat(body.at("/role/name").asText()).isEqualTo("ADMIN");
        assertThat(body.at("/role/authority").asText()).isEqualTo("ROLE_ADMIN");
    }

    @Test
    void issuedJwtAuthorizesFollowingRequests() {
        Session participant = Fixtures.newParticipant();

        Http.get("/api/v1/participants/" + participant.id()).as(participant).send()
                .expectStatus(Expect.OK)
                .matchesSchema("participant");
    }

    @Test
    void wrongPasswordIsRejected() {
        Session participant = Fixtures.newParticipant();

        Fixtures.loginRequest(participant.email(), "Wrong-Passw0rd").expectError(Expect.UNAUTHORIZED);
    }

    @Test
    void unknownEmailIsRejected() {
        Fixtures.loginRequest("nobody-" + UUID.randomUUID() + "@contract.test", Fixtures.PASSWORD)
                .expectError(Expect.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/participants",
            "/api/v1/templates/quantity",
            "/api/v1/execution-facts/00000000-0000-4000-8000-0000000000ff"
    })
    void protectedEndpointsRequireAToken(String path) {
        Http.get(path).send().expectError(Expect.UNAUTHORIZED);
    }
}

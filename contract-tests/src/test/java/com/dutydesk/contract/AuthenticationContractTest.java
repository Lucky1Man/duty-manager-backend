package com.dutydesk.contract;

import com.dutydesk.contract.support.Config;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Times;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** POST /api/v1/auth/jwt and token handling. */
class AuthenticationContractTest {

    @Test
    void loginReturnsATokenItsExpiryAndTheParticipant() {
        Session participant = Fixtures.newParticipant();

        JsonNode body = Fixtures.loginRequest(participant.email(), Fixtures.PASSWORD)
                .expectStatus(Expect.OK)
                .matchesSchema("login-response")
                .json();

        assertThat(body.at("/participant/id").asText()).isEqualTo(participant.id().toString());
        assertThat(body.at("/participant/email").asText()).isEqualTo(participant.email());
        assertThat(body.at("/participant/fullName").asText()).isEqualTo(participant.fullName());
        assertThat(body.at("/participant/role").asText()).isEqualTo("PARTICIPANT");
        assertThat(Times.instant(body.get("expiresAt"))).isAfter(Instant.now().plus(Duration.ofHours(1)));
    }

    @Test
    void expiryIsShownInTheRequestTimeZone() {
        JsonNode body = Http.post("/api/v1/auth/jwt").timeZone("Asia/Tokyo")
                .json(Map.of("email", Config.ADMIN_EMAIL, "password", Config.ADMIN_PASSWORD))
                .send().expectStatus(Expect.OK).json();

        assertThat(OffsetDateTime.parse(body.get("expiresAt").asText()).getOffset().getTotalSeconds())
                .isEqualTo(9 * 3600);
    }

    @Test
    void adminLoginCarriesTheAdminRole() {
        Fixtures.loginRequest(Config.ADMIN_EMAIL, Config.ADMIN_PASSWORD)
                .expectStatus(Expect.OK)
                .matchesSchema("login-response");

        assertThat(Fixtures.loginRequest(Config.ADMIN_EMAIL, Config.ADMIN_PASSWORD).json().at("/participant/role")
                .asText()).isEqualTo("ADMIN");
    }

    @Test
    void issuedTokenAuthorizesFollowingRequests() {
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
            "/api/v1/templates",
            "/api/v1/execution-facts/00000000-0000-4000-8000-0000000000ff"
    })
    void protectedEndpointsRequireAToken(String path) {
        Http.get(path).send().expectError(Expect.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not.a.jwt", "garbage", "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.c2lnbmF0dXJl"})
    void invalidTokenIsRejected(String token) {
        Http.get("/api/v1/participants").bearer(token).send().expectError(Expect.UNAUTHORIZED);
    }
}

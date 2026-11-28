package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Response;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Times;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Date-range queries. "All" matches facts that started or finished in the range, "active" matches unfinished facts
 * that started in the range, "finished" matches facts that finished in the range. The range is read in the zone of
 * the Time-Zone header and "to" defaults to now.
 */
class ExecutionFactQueryContractTest {

    private static final String FACTS = "/api/v1/execution-facts";

    private Session executor;
    private UUID activeFact;
    private UUID finishedFact;
    private String from;

    @BeforeEach
    void recordOneActiveAndOneFinishedFact() {
        executor = Fixtures.newParticipant();
        activeFact = Fixtures.recordFact(executor);
        finishedFact = Fixtures.recordFact(executor);
        Fixtures.finish(executor, finishedFact);
        Instant firstStart = Times.instant(Fixtures.getFact(executor, activeFact).get("startTime"));
        from = Times.utc(firstStart.minusSeconds(1));
    }

    private Response query(String path, Object executorId) {
        Http.Request request = Http.get(FACTS + path).as(executor).query("from", from);
        if (executorId != null) {
            request.query("executorId", executorId);
        }
        return request.send().expectStatus(Expect.OK).matchesSchema("execution-fact-list");
    }

    @Test
    void allRangeReturnsActiveAndFinishedFacts() {
        assertThat(query("", executor.id()).ids())
                .containsExactlyInAnyOrder(activeFact.toString(), finishedFact.toString());
    }

    @Test
    void activeRangeReturnsOnlyUnfinishedFacts() {
        assertThat(query("/active", executor.id()).ids()).containsExactly(activeFact.toString());
    }

    @Test
    void finishedRangeReturnsOnlyFinishedFacts() {
        assertThat(query("/finished", executor.id()).ids()).containsExactly(finishedFact.toString());
    }

    @Test
    void rangesWithoutExecutorIncludeEveryonesFacts() {
        Session other = Fixtures.newParticipant();
        UUID othersFact = Fixtures.recordFact(other);

        assertThat(query("", null).ids())
                .contains(activeFact.toString(), finishedFact.toString(), othersFact.toString());
        assertThat(query("/active", null).ids())
                .contains(activeFact.toString(), othersFact.toString())
                .doesNotContain(finishedFact.toString());
        assertThat(query("/finished", null).ids())
                .contains(finishedFact.toString())
                .doesNotContain(activeFact.toString(), othersFact.toString());
    }

    @Test
    void executorFilterExcludesOtherParticipants() {
        Session other = Fixtures.newParticipant();
        UUID othersFact = Fixtures.recordFact(other);

        assertThat(query("", executor.id()).ids()).doesNotContain(othersFact.toString());
        assertThat(query("", other.id()).ids()).containsExactly(othersFact.toString());
    }

    @Test
    void listedFactsHaveTheSameShapeAsSingleFacts() {
        JsonNode single = Fixtures.getFact(executor, activeFact);

        JsonNode listed = query("", executor.id()).list().stream()
                .filter(f -> f.get("id").asText().equals(activeFact.toString()))
                .findFirst().orElseThrow();

        assertThat(listed).isEqualTo(single);
    }

    @Test
    void toExcludesLaterFacts() {
        Instant start = Times.instant(Fixtures.getFact(executor, activeFact).get("startTime"));

        assertThat(Http.get(FACTS).as(executor)
                .query("from", Times.utc(start.minusSeconds(60)))
                .query("to", Times.utc(start.minusSeconds(1)))
                .query("executorId", executor.id())
                .send().expectStatus(Expect.OK).matchesSchema("execution-fact-list").list())
                .isEmpty();
    }

    @Test
    void pageSizeLimitsTheResult() {
        assertThat(Http.get(FACTS).as(executor).query("from", from).query("executorId", executor.id())
                .query("pageSize", 1).send().expectStatus(Expect.OK).list())
                .hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/active", "/finished"})
    void pageSizeAbove200IsRejected(String path) {
        Http.get(FACTS + path).as(executor).query("from", from).query("pageSize", 201).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void fromAfterToIsRejected() {
        Http.get(FACTS).as(executor).query("from", "2026-01-02T00:00:00").query("to", "2026-01-01T00:00:00").send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void rangeInTheFutureIsEmpty() {
        assertThat(Http.get(FACTS).as(executor).query("from", "2099-01-01T00:00:00").query("to", "2099-02-01T00:00:00")
                .send().expectStatus(Expect.OK).list())
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"garbage", "2026-01-01", "2026-01-01T00:00:00Z"})
    void fromMustBeALocalDateTime(String value) {
        Http.get(FACTS).as(executor).query("from", value).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void timeZoneHeaderControlsTheOffsetOfReturnedTimes() {
        JsonNode utc = Fixtures.getFact(executor, activeFact);
        JsonNode kyiv = Http.get(FACTS + "/" + activeFact).as(executor).timeZone("Europe/Kyiv")
                .send().expectStatus(Expect.OK).matchesSchema("execution-fact").json();

        assertThat(utc.get("startTime").asText()).endsWith("Z");
        assertThat(OffsetDateTime.parse(kyiv.get("startTime").asText()).getOffset().getTotalSeconds())
                .isIn(2 * 3600, 3 * 3600);
        assertThat(Times.instant(kyiv.get("startTime"))).isEqualTo(Times.instant(utc.get("startTime")));
    }

    @Test
    void timeZoneHeaderControlsHowRangeParametersAreRead() {
        Instant start = Times.instant(Fixtures.getFact(executor, activeFact).get("startTime"));
        String kyivLocalFrom = Times.local(start.minusSeconds(1), "Europe/Kyiv");
        String kyivLocalTo = Times.local(start.plusSeconds(3600), "Europe/Kyiv");

        assertThat(Http.get(FACTS + "/active").as(executor).timeZone("Europe/Kyiv")
                .query("from", kyivLocalFrom).query("to", kyivLocalTo).query("executorId", executor.id())
                .send().expectStatus(Expect.OK).ids())
                .containsExactly(activeFact.toString());

        // The same wall-clock values read as UTC lie hours later, after the fact, so nothing matches.
        assertThat(Http.get(FACTS + "/active").as(executor).timeZone("UTC")
                .query("from", kyivLocalFrom).query("to", kyivLocalTo).query("executorId", executor.id())
                .send().expectStatus(Expect.OK).list())
                .isEmpty();
    }

    @Test
    void fromInTheFutureWithoutToIsRejected() {
        // "to" defaults to now, so a future "from" makes an inverted range.
        Http.get(FACTS).as(executor).query("from", "2099-01-01T00:00:00").send().expectError(Expect.BAD_REQUEST);
    }
}

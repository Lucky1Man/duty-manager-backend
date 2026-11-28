package com.dutydesk.contract;

import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Times;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Date-range queries. "All" matches facts that started or finished in the range, "active" matches unfinished facts
 * that started in the range, "finished" matches facts that finished in the range. The range is read in the zone of
 * the Time-Zone header (UTC when absent), "to" defaults to now and results are sorted newest start time first.
 */
class ExecutionFactQueryContractTest {

    private static final String FACTS = "/api/v1/execution-facts";
    private static final String PAGE = "execution-fact-page";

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

    private Http.Request query(String path, UUID executorId) {
        Http.Request request = Http.get(FACTS + path).as(executor).query("from", from);
        return executorId == null ? request : request.query("executorId", executorId);
    }

    private List<String> ids(String path, UUID executorId) {
        return query(path, executorId).send().expectStatus(Expect.OK).ids(PAGE);
    }

    @Test
    void allRangeReturnsActiveAndFinishedFactsNewestFirst() {
        assertThat(ids("", executor.id())).containsExactly(finishedFact.toString(), activeFact.toString());
    }

    @Test
    void activeRangeReturnsOnlyUnfinishedFacts() {
        assertThat(ids("/active", executor.id())).containsExactly(activeFact.toString());
    }

    @Test
    void finishedRangeReturnsOnlyFinishedFacts() {
        assertThat(ids("/finished", executor.id())).containsExactly(finishedFact.toString());
    }

    @Test
    void rangesWithoutExecutorIncludeEveryonesFacts() {
        Session other = Fixtures.newParticipant();
        UUID othersFact = Fixtures.recordFact(other);

        assertThat(query("", null).query("pageSize", 200).send().expectStatus(Expect.OK).ids(PAGE))
                .contains(activeFact.toString(), finishedFact.toString(), othersFact.toString());
        assertThat(query("/active", null).query("pageSize", 200).send().expectStatus(Expect.OK).ids(PAGE))
                .contains(activeFact.toString(), othersFact.toString())
                .doesNotContain(finishedFact.toString());
        assertThat(query("/finished", null).query("pageSize", 200).send().expectStatus(Expect.OK).ids(PAGE))
                .contains(finishedFact.toString())
                .doesNotContain(activeFact.toString(), othersFact.toString());
    }

    @Test
    void executorFilterExcludesOtherParticipants() {
        Session other = Fixtures.newParticipant();
        UUID othersFact = Fixtures.recordFact(other);

        assertThat(ids("", executor.id())).doesNotContain(othersFact.toString());
        assertThat(ids("", other.id())).containsExactly(othersFact.toString());
    }

    @Test
    void listedFactsHaveTheSameShapeAsSingleFacts() {
        JsonNode single = Fixtures.getFact(executor, activeFact);

        JsonNode listed = query("", executor.id()).send().expectStatus(Expect.OK).items(PAGE).stream()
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
                .send().expectStatus(Expect.OK).items(PAGE))
                .isEmpty();
    }

    @Test
    void resultsArePagedWithTotals() {
        List<String> seen = new ArrayList<>();
        for (int page = 0; page < 2; page++) {
            JsonNode body = query("", executor.id()).query("page", page).query("pageSize", 1).send()
                    .expectStatus(Expect.OK).matchesSchema(PAGE).json();
            assertThat(body.get("page").asInt()).isEqualTo(page);
            assertThat(body.get("pageSize").asInt()).isEqualTo(1);
            assertThat(body.get("totalItems").asLong()).isEqualTo(2);
            assertThat(body.get("totalPages").asInt()).isEqualTo(2);
            body.get("items").forEach(item -> seen.add(item.get("id").asText()));
        }

        assertThat(seen).containsExactly(finishedFact.toString(), activeFact.toString());
    }

    @Test
    void defaultPageSizeIs50() {
        JsonNode body = query("", executor.id()).send().expectStatus(Expect.OK).matchesSchema(PAGE).json();

        assertThat(body.get("page").asInt()).isZero();
        assertThat(body.get("pageSize").asInt()).isEqualTo(50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/active", "/finished"})
    void invalidPagingIsRejected(String path) {
        query(path, null).query("pageSize", 201).send().expectError(Expect.BAD_REQUEST);
        query(path, null).query("pageSize", 0).send().expectError(Expect.BAD_REQUEST);
        query(path, null).query("page", -1).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void fromIsRequired() {
        Http.get(FACTS).as(executor).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void fromAfterToIsRejected() {
        Http.get(FACTS).as(executor).query("from", "2026-01-02T00:00:00").query("to", "2026-01-01T00:00:00").send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void fromInTheFutureWithoutToIsRejected() {
        // "to" defaults to now, so a future "from" makes an inverted range.
        Http.get(FACTS).as(executor).query("from", "2099-01-01T00:00:00").send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void rangeInTheFutureIsEmpty() {
        JsonNode body = Http.get(FACTS).as(executor).query("from", "2099-01-01T00:00:00")
                .query("to", "2099-02-01T00:00:00").send().expectStatus(Expect.OK).matchesSchema(PAGE).json();

        assertThat(body.get("items")).isEmpty();
        assertThat(body.get("totalItems").asLong()).isZero();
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
                .send().expectStatus(Expect.OK).ids(PAGE))
                .containsExactly(activeFact.toString());

        // The same wall-clock values read as UTC lie hours later, after the fact, so nothing matches.
        assertThat(Http.get(FACTS + "/active").as(executor).timeZone("UTC")
                .query("from", kyivLocalFrom).query("to", kyivLocalTo).query("executorId", executor.id())
                .send().expectStatus(Expect.OK).items(PAGE))
                .isEmpty();
    }

    @Test
    void requestsWithoutTimeZoneHeaderUseUtc() {
        for (int i = 0; i < 20; i++) {
            Http.get(FACTS + "/" + activeFact).as(executor).timeZone("America/New_York").send();
        }

        for (int i = 0; i < 20; i++) {
            assertThat(Http.get(FACTS + "/" + activeFact).as(executor).withoutTimeZone().send()
                    .expectStatus(Expect.OK).json().get("startTime").asText())
                    .endsWith("Z");
        }
    }

    @Test
    void invalidTimeZoneHeaderIsRejected() {
        Http.get(FACTS + "/" + activeFact).as(executor).timeZone("Mars/Olympus_Mons").send()
                .expectError(Expect.BAD_REQUEST);
    }
}

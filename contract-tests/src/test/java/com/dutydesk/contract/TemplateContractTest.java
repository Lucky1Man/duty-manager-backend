package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
import com.dutydesk.contract.support.Response;
import com.dutydesk.contract.support.Session;
import com.dutydesk.contract.support.Unique;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/v1/templates: duty templates, managed by admins and readable by everyone logged in. */
class TemplateContractTest {

    private static final String TEMPLATES = "/api/v1/templates";

    @Test
    void adminCreatesATemplate() {
        String name = Unique.name("Template");

        Response response = Http.post(TEMPLATES).as(Fixtures.admin())
                .json(Map.of("name", name, "description", "Clean the kitchen")).send();
        UUID id = response.createdId();

        assertThat(response.header("Location")).isEqualTo(TEMPLATES + "/" + id);
        JsonNode template = Fixtures.getTemplate(Fixtures.admin(), id);
        assertThat(template.get("id").asText()).isEqualTo(id.toString());
        assertThat(template.get("name").asText()).isEqualTo(name);
        assertThat(template.get("description").asText()).isEqualTo("Clean the kitchen");
    }

    @Test
    void descriptionIsOptional() {
        UUID id = Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", Unique.name("NoDescription"))).send()
                .createdId();

        assertThat(Fixtures.getTemplate(Fixtures.admin(), id).get("description").isNull()).isTrue();
    }

    @Test
    void templateCanBeFoundByName() {
        TemplateRef template = Fixtures.newTemplate();
        Session participant = Fixtures.newParticipant();

        assertThat(Fixtures.getTemplateByName(participant, template.name()))
                .isEqualTo(Fixtures.getTemplate(participant, template.id()));
    }

    @Test
    void duplicateNameIsAConflict() {
        TemplateRef existing = Fixtures.newTemplate();

        Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", existing.name())).send()
                .expectError(Expect.CONFLICT);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "missing name                | name        | null       | Some description",
            "empty name                  | name        | ''         | Some description",
            "name over 100 chars         | name        | {longName} | Some description",
            "empty description           | description | {name}     | ''",
            "description over 500 chars  | description | {name}     | {longDescription}"
    })
    void invalidTemplateNamesTheInvalidField(String caseName, String field, String name, String description) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name == null ? null : name
                .replace("{longName}", "n".repeat(101))
                .replace("{name}", Unique.name("Invalid")));
        body.put("description", description.replace("{longDescription}", "d".repeat(501)));

        JsonNode problem = Http.post(TEMPLATES).as(Fixtures.admin()).json(body).send()
                .expectError(Expect.BAD_REQUEST).json();

        assertThat(ParticipantContractTest.fieldsOf(problem)).containsExactly(field);
    }

    @Test
    void participantsCannotManageTemplates() {
        Session participant = Fixtures.newParticipant();
        TemplateRef template = Fixtures.newTemplate();

        Http.post(TEMPLATES).as(participant).json(Map.of("name", Unique.name("Sneaky"))).send()
                .expectError(Expect.FORBIDDEN);
        Http.put(TEMPLATES + "/" + template.id()).as(participant).json(Map.of("description", "Hijacked")).send()
                .expectError(Expect.FORBIDDEN);
        Http.delete(TEMPLATES + "/" + template.id()).as(participant).send()
                .expectError(Expect.FORBIDDEN);

        assertThat(Fixtures.getTemplate(participant, template.id()).get("description").asText())
                .isEqualTo(template.description());
    }

    @Test
    void unknownTemplateIsNotFound() {
        Session admin = Fixtures.admin();

        Http.get(TEMPLATES + "/" + UUID.randomUUID()).as(admin).send().expectError(Expect.NOT_FOUND);
        Http.get(TEMPLATES + "/by-name/" + Http.segment(Unique.name("Missing"))).as(admin).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void templateListIsPaged() {
        Fixtures.newTemplate();
        Fixtures.newTemplate();
        Session participant = Fixtures.newParticipant();

        JsonNode page = Http.get(TEMPLATES).as(participant).query("page", 0).query("pageSize", 1).send()
                .expectStatus(Expect.OK).matchesSchema("template-page").json();
        assertThat(page.get("items")).hasSize(1);
        assertThat(page.get("totalItems").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(page.get("totalPages").asLong()).isEqualTo(page.get("totalItems").asLong());

        JsonNode defaults = Http.get(TEMPLATES).as(participant).send()
                .expectStatus(Expect.OK).matchesSchema("template-page").json();
        assertThat(defaults.get("page").asInt()).isZero();
        assertThat(defaults.get("pageSize").asInt()).isEqualTo(50);
    }

    @Test
    void templateListRejectsInvalidPaging() {
        Session participant = Fixtures.newParticipant();

        Http.get(TEMPLATES).as(participant).query("pageSize", 201).send().expectError(Expect.BAD_REQUEST);
        Http.get(TEMPLATES).as(participant).query("page", -1).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void totalItemsCountsTemplates() {
        Session admin = Fixtures.admin();
        long before = Http.get(TEMPLATES).as(admin).query("pageSize", 1).send()
                .expectStatus(Expect.OK).json().get("totalItems").asLong();

        Fixtures.newTemplate();

        long after = Http.get(TEMPLATES).as(admin).query("pageSize", 1).send()
                .expectStatus(Expect.OK).json().get("totalItems").asLong();
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void fuzzySearchFindsTemplatesBySimilarName() {
        String token = Unique.token();
        UUID id = Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", "CT Fuzzy " + token)).send()
                .createdId();
        Session participant = Fixtures.newParticipant();

        assertThat(Http.get(TEMPLATES).as(participant).query("fuzzyName", token).send()
                .expectStatus(Expect.OK).ids("template-page"))
                .first().isEqualTo(id.toString());

        String typo = token.substring(0, 5) + (token.charAt(5) == 'x' ? 'y' : 'x') + token.substring(6);
        assertThat(Http.get(TEMPLATES).as(participant).query("fuzzyName", typo).query("pageSize", 200).send()
                .expectStatus(Expect.OK).ids("template-page"))
                .contains(id.toString());
    }

    @Test
    void updateChangesOnlyTheGivenFields() {
        TemplateRef template = Fixtures.newTemplate("Old description");

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin())
                .json(Map.of("description", "New description")).send()
                .expectNoContent();

        JsonNode updated = Fixtures.getTemplate(Fixtures.admin(), template.id());
        assertThat(updated.get("name").asText()).isEqualTo(template.name());
        assertThat(updated.get("description").asText()).isEqualTo("New description");
    }

    @Test
    void renamedTemplateIsFoundByItsNewName() {
        TemplateRef template = Fixtures.newTemplate();
        String newName = Unique.name("Renamed");

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).json(Map.of("name", newName)).send()
                .expectNoContent();

        assertThat(Fixtures.getTemplateByName(Fixtures.admin(), newName).get("id").asText())
                .isEqualTo(template.id().toString());
        Http.get(TEMPLATES + "/by-name/" + Http.segment(template.name())).as(Fixtures.admin()).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void renamingToATakenNameIsAConflict() {
        TemplateRef template = Fixtures.newTemplate();
        TemplateRef other = Fixtures.newTemplate();

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).json(Map.of("name", other.name())).send()
                .expectError(Expect.CONFLICT);

        assertThat(Fixtures.getTemplate(Fixtures.admin(), template.id()).get("name").asText())
                .isEqualTo(template.name());
    }

    @Test
    void keepingTheSameNameIsNotAConflict() {
        TemplateRef template = Fixtures.newTemplate("Old description");

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin())
                .json(Map.of("name", template.name(), "description", "New description")).send()
                .expectNoContent();

        assertThat(Fixtures.getTemplate(Fixtures.admin(), template.id()).get("description").asText())
                .isEqualTo("New description");
    }

    @Test
    void invalidUpdateIsRejected() {
        TemplateRef template = Fixtures.newTemplate();

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).json(Map.of("name", "")).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void updatingUnknownTemplateIsNotFound() {
        Http.put(TEMPLATES + "/" + UUID.randomUUID()).as(Fixtures.admin()).json(Map.of("description", "x")).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletedTemplateIsGone() {
        TemplateRef template = Fixtures.newTemplate();

        Http.delete(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).send().expectNoContent();

        Http.get(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).send().expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletingUnknownTemplateIsNotFound() {
        Http.delete(TEMPLATES + "/" + UUID.randomUUID()).as(Fixtures.admin()).send().expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletingATemplateKeepsItsFactsButDetachesThem() {
        TemplateRef template = Fixtures.newTemplate("Water the plants");
        Session participant = Fixtures.newParticipant();
        UUID factId = Fixtures.recordFact(participant, template.id(), null);

        Http.delete(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).send().expectNoContent();

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(participant, factId);
            assertThat(fact.get("templateId").isNull()).isTrue();
            assertThat(fact.get("templateName").isNull()).isTrue();
            assertThat(fact.get("description").asText()).isEqualTo("Water the plants");
        });
    }
}

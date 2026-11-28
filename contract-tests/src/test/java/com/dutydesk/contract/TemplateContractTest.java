package com.dutydesk.contract;

import com.dutydesk.contract.support.Eventually;
import com.dutydesk.contract.support.Expect;
import com.dutydesk.contract.support.Fixtures;
import com.dutydesk.contract.support.Fixtures.TemplateRef;
import com.dutydesk.contract.support.Http;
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

/** /api/v1/templates: duty templates managed by admins. */
class TemplateContractTest {

    private static final String TEMPLATES = "/api/v1/templates";

    @Test
    void adminCreatesATemplate() {
        String name = Unique.name("Template");

        UUID id = Http.post(TEMPLATES).as(Fixtures.admin())
                .json(Map.of("name", name, "description", "Clean the kitchen"))
                .send()
                .expectStatus(Expect.CREATED)
                .uuid();

        JsonNode template = Fixtures.getTemplate(Fixtures.admin(), id);
        assertThat(template.get("id").asText()).isEqualTo(id.toString());
        assertThat(template.get("name").asText()).isEqualTo(name);
        assertThat(template.get("description").asText()).isEqualTo("Clean the kitchen");
    }

    @Test
    void descriptionIsOptional() {
        String name = Unique.name("NoDescription");

        UUID id = Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", name)).send()
                .expectStatus(Expect.CREATED).uuid();

        assertThat(Fixtures.getTemplate(Fixtures.admin(), id).get("description").isNull()).isTrue();
    }

    @Test
    void templateCanBeFoundByIdAndByName() {
        TemplateRef template = Fixtures.newTemplate();
        Session participant = Fixtures.newParticipant();

        assertThat(Fixtures.getTemplate(participant, template.name()))
                .isEqualTo(Fixtures.getTemplate(participant, template.id()));
    }

    @Test
    void duplicateNameIsRejected() {
        TemplateRef existing = Fixtures.newTemplate();

        Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", existing.name())).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "missing name                | null       | Some description",
            "empty name                  | ''         | Some description",
            "name over 100 chars         | {longName} | Some description",
            "empty description           | {name}     | ''",
            "description over 500 chars  | {name}     | {longDescription}"
    })
    void invalidTemplateIsRejected(String caseName, String name, String description) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name == null ? null : name
                .replace("{longName}", "n".repeat(101))
                .replace("{name}", Unique.name("Invalid")));
        body.put("description", description.replace("{longDescription}", "d".repeat(501)));

        Http.post(TEMPLATES).as(Fixtures.admin()).json(body).send().expectError(Expect.BAD_REQUEST);
    }

    @Test
    void unknownTemplateIsNotFound() {
        Session admin = Fixtures.admin();

        Http.get(TEMPLATES + "/" + UUID.randomUUID()).as(admin).send().expectError(Expect.NOT_FOUND);
        Http.get(TEMPLATES + "/" + Http.segment(Unique.name("Missing"))).as(admin).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void templateListIsPaged() {
        Fixtures.newTemplate();
        Fixtures.newTemplate();
        Session participant = Fixtures.newParticipant();

        assertThat(Http.get(TEMPLATES).as(participant).query("page", 0).query("pageSize", 1).send()
                .expectStatus(Expect.OK).matchesSchema("template-list").list())
                .hasSize(1);
        assertThat(Http.get(TEMPLATES).as(participant).query("page", 0).query("pageSize", 50).send()
                .expectStatus(Expect.OK).matchesSchema("template-list").list())
                .hasSizeBetween(2, 50);
    }

    @Test
    void templateListRejectsInvalidPaging() {
        Session participant = Fixtures.newParticipant();

        Http.get(TEMPLATES).as(participant).query("page", 0).query("pageSize", 51).send()
                .expectError(Expect.BAD_REQUEST);
        Http.get(TEMPLATES).as(participant).query("page", -1).query("pageSize", 10).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void quantityCountsTemplates() {
        Session admin = Fixtures.admin();
        long before = Http.get(TEMPLATES + "/quantity").as(admin).send()
                .expectStatus(Expect.OK).matchesSchema("count").json().asLong();

        Fixtures.newTemplate();

        long after = Http.get(TEMPLATES + "/quantity").as(admin).send()
                .expectStatus(Expect.OK).matchesSchema("count").json().asLong();
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void fuzzySearchFindsTemplatesBySimilarName() {
        String token = Unique.token();
        String name = "CT Fuzzy " + token;
        UUID id = Http.post(TEMPLATES).as(Fixtures.admin()).json(Map.of("name", name)).send()
                .expectStatus(Expect.CREATED).uuid();
        Session participant = Fixtures.newParticipant();

        assertThat(Http.get(TEMPLATES).as(participant).query("fuzzyName", token).send()
                .expectStatus(Expect.OK).matchesSchema("template-list").ids())
                .hasSizeLessThanOrEqualTo(50)
                .first().isEqualTo(id.toString());

        String typo = token.substring(0, 5) + (token.charAt(5) == 'x' ? 'y' : 'x') + token.substring(6);
        assertThat(Http.get(TEMPLATES).as(participant).query("fuzzyName", typo).send()
                .expectStatus(Expect.OK).matchesSchema("template-list").ids())
                .contains(id.toString());
    }

    @Test
    void updateChangesOnlyTheGivenFields() {
        TemplateRef template = Fixtures.newTemplate("Old description");

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin())
                .json(Map.of("description", "New description")).send()
                .expectStatus(Expect.OK).expectEmptyBody();

        JsonNode updated = Fixtures.getTemplate(Fixtures.admin(), template.id());
        assertThat(updated.get("name").asText()).isEqualTo(template.name());
        assertThat(updated.get("description").asText()).isEqualTo("New description");
    }

    @Test
    void renamedTemplateIsFoundByItsNewName() {
        TemplateRef template = Fixtures.newTemplate();
        String newName = Unique.name("Renamed");

        Http.put(TEMPLATES + "/" + Http.segment(template.name())).as(Fixtures.admin())
                .json(Map.of("name", newName)).send()
                .expectStatus(Expect.OK);

        assertThat(Fixtures.getTemplate(Fixtures.admin(), newName).get("id").asText())
                .isEqualTo(template.id().toString());
        Http.get(TEMPLATES + "/" + Http.segment(template.name())).as(Fixtures.admin()).send()
                .expectError(Expect.NOT_FOUND);
    }

    /** QUIRK Q6: renaming to a name that is already taken answers 200 and silently keeps the old name. */
    @Test
    void renameToATakenNameIsIgnored() {
        TemplateRef template = Fixtures.newTemplate();
        TemplateRef other = Fixtures.newTemplate();

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin())
                .json(Map.of("name", other.name())).send()
                .expectStatus(Expect.OK);

        assertThat(Fixtures.getTemplate(Fixtures.admin(), template.id()).get("name").asText())
                .isEqualTo(template.name());
    }

    @Test
    void invalidUpdateIsRejected() {
        TemplateRef template = Fixtures.newTemplate();

        Http.put(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).json(Map.of("name", "")).send()
                .expectError(Expect.BAD_REQUEST);
    }

    @Test
    void updatingUnknownTemplateIsNotFound() {
        Http.put(TEMPLATES + "/" + UUID.randomUUID()).as(Fixtures.admin())
                .json(Map.of("description", "x")).send()
                .expectError(Expect.NOT_FOUND);
    }

    @Test
    void deletedTemplateIsGone() {
        TemplateRef byId = Fixtures.newTemplate();
        TemplateRef byName = Fixtures.newTemplate();

        Http.delete(TEMPLATES + "/" + byId.id()).as(Fixtures.admin()).send()
                .expectStatus(Expect.OK).expectEmptyBody();
        Http.delete(TEMPLATES + "/" + Http.segment(byName.name())).as(Fixtures.admin()).send()
                .expectStatus(Expect.OK);

        Http.get(TEMPLATES + "/" + byId.id()).as(Fixtures.admin()).send().expectError(Expect.NOT_FOUND);
        Http.get(TEMPLATES + "/" + byName.id()).as(Fixtures.admin()).send().expectError(Expect.NOT_FOUND);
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

        Http.delete(TEMPLATES + "/" + template.id()).as(Fixtures.admin()).send().expectStatus(Expect.OK);

        Eventually.check(() -> {
            JsonNode fact = Fixtures.getFact(participant, factId);
            assertThat(fact.get("templateId").isNull()).isTrue();
            assertThat(fact.get("templateName").isNull()).isTrue();
            assertThat(fact.get("description").asText()).isEqualTo("Water the plants");
        });
    }
}

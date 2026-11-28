package com.duty.manager.controller;

import com.duty.manager.dto.CreateTemplateDTO;
import com.duty.manager.dto.CreatedDTO;
import com.duty.manager.dto.GetTemplateDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.UpdateTemplateDTO;
import com.duty.manager.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/templates")
public class TemplateController {

    private final TemplateService templateService;

    @GetMapping
    @Operation(description = """
            Returns templates sorted by name, or, with fuzzyName, the most similar names first.
            page >= 0, 1 <= pageSize <= 200. totalItems is the number of templates.""")
    public PageResponse<GetTemplateDTO> getTemplates(
            @RequestParam(required = false) String fuzzyName,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "" + PageResponse.DEFAULT_PAGE_SIZE) Integer pageSize) {
        return fuzzyName == null
                ? templateService.getTemplates(page, pageSize)
                : templateService.getTemplatesByFuzzyName(fuzzyName, page, pageSize);
    }

    @GetMapping("/{id}")
    @Operation(description = "Returns a template by id. 404 if not found.")
    public GetTemplateDTO getTemplate(@PathVariable UUID id) {
        return templateService.getTemplate(id);
    }

    @GetMapping("/by-name/{name}")
    @Operation(description = "Returns a template by its exact name. 404 if not found.")
    public GetTemplateDTO getTemplateByName(@PathVariable String name) {
        return templateService.getTemplateByName(name);
    }

    @PostMapping
    @Operation(description = "Creates a template (ADMIN only). 409 if the name is taken.")
    public ResponseEntity<CreatedDTO> addTemplate(@RequestBody CreateTemplateDTO addTemplateDto) {
        UUID id = templateService.createTemplate(addTemplateDto);
        return ResponseEntity.created(URI.create("/api/v1/templates/" + id)).body(new CreatedDTO(id));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Updates the given fields of a template (ADMIN only); null fields are left unchanged.")
    public void updateTemplate(@PathVariable UUID id, @RequestBody UpdateTemplateDTO updateTemplateDTO) {
        templateService.updateTemplate(id, updateTemplateDTO);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Deletes a template (ADMIN only). Facts recorded from it are kept without a template.")
    public void deleteTemplate(@PathVariable UUID id) {
        templateService.deleteTemplate(id);
    }

}

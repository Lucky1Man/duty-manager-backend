package com.duty.manager.service;

import com.duty.manager.dto.CreateTemplateDTO;
import com.duty.manager.dto.GetTemplateDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.UpdateTemplateDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.Length;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

@Validated
public interface TemplateService {

    UUID createTemplate(@NotNull @Valid CreateTemplateDTO templateDTO);

    /** Sorted by name. */
    PageResponse<GetTemplateDTO> getTemplates(@NotNull @Min(0) Integer page,
                                              @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) Integer pageSize);

    /** Most similar names first. */
    PageResponse<GetTemplateDTO> getTemplatesByFuzzyName(@NotNull @Length(min = 1, max = 100) String fuzzyName,
                                                         @NotNull @Min(0) Integer page,
                                                         @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE)
                                                         Integer pageSize);

    GetTemplateDTO getTemplate(@NotNull UUID id);

    GetTemplateDTO getTemplateByName(@NotNull String name);

    void updateTemplate(@NotNull UUID id, @NotNull @Valid UpdateTemplateDTO updateTemplateDTO);

    void deleteTemplate(@NotNull UUID id);

}

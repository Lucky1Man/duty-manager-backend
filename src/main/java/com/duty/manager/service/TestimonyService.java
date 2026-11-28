package com.duty.manager.service;

import com.duty.manager.dto.GetTestimonyDTO;
import com.duty.manager.dto.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

@Validated
public interface TestimonyService {

    UUID testifyExecutionFact(@NotNull UUID executionFactId, @NotNull Authentication authentication);

    /** Oldest first. */
    PageResponse<GetTestimonyDTO> getTestimoniesForExecutionFact(@NotNull UUID executionFactId,
                                                                 @NotNull @Min(0) Integer page,
                                                                 @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE)
                                                                 Integer pageSize);

}

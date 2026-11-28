package com.duty.manager.service;

import com.duty.manager.dto.GetExecutionFactDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RecordExecutionFactDTO;
import jakarta.annotation.Nullable;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Range queries read {@code from}/{@code to} in the request time zone; {@code to} defaults to now and
 * {@code executorId} is optional. Results are sorted newest start time first.
 */
@Validated
public interface ExecutionFactService {

    UUID recordExecutionFact(@NotNull @Valid RecordExecutionFactDTO factDTO);

    GetExecutionFactDTO getById(@NotNull UUID id);

    /** Facts that started or finished in the range. */
    PageResponse<GetExecutionFactDTO> getInRange(@NotNull LocalDateTime from, @Nullable LocalDateTime to,
                                                 @Nullable UUID executorId, @NotNull @Min(0) Integer page,
                                                 @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) Integer pageSize);

    /** Unfinished facts that started in the range. */
    PageResponse<GetExecutionFactDTO> getActiveInRange(@NotNull LocalDateTime from, @Nullable LocalDateTime to,
                                                       @Nullable UUID executorId, @NotNull @Min(0) Integer page,
                                                       @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE)
                                                       Integer pageSize);

    /** Facts that finished in the range. */
    PageResponse<GetExecutionFactDTO> getFinishedInRange(@NotNull LocalDateTime from, @Nullable LocalDateTime to,
                                                         @Nullable UUID executorId, @NotNull @Min(0) Integer page,
                                                         @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE)
                                                         Integer pageSize);

    void finishExecution(@NotNull UUID id, @NotNull Authentication authentication);

    void deleteExecutionFact(@NotNull UUID factId);

}

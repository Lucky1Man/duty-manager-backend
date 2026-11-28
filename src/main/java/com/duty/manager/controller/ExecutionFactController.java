package com.duty.manager.controller;

import com.duty.manager.dto.CreatedDTO;
import com.duty.manager.dto.GetExecutionFactDTO;
import com.duty.manager.dto.GetTestimonyDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RecordExecutionFactDTO;
import com.duty.manager.service.ExecutionFactService;
import com.duty.manager.service.TestimonyService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Range queries take "from" (required) and "to" (default: now) as local date-times like 2026-11-28T09:00:00,
 * read in the zone of the Time-Zone header (UTC when absent), and an optional executorId. Results are sorted
 * newest start time first. page >= 0, 1 <= pageSize <= 200.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/execution-facts")
public class ExecutionFactController {

    private static final String DEFAULT_PAGE_SIZE = "" + PageResponse.DEFAULT_PAGE_SIZE;

    private final ExecutionFactService executionFactService;
    private final TestimonyService testimonyService;

    @PostMapping
    @Operation(description = "Records an execution fact. Needs a description or a templateId; without a description"
            + " the template's description is copied. 422 if the executor or template does not exist.")
    public ResponseEntity<CreatedDTO> recordExecutionFact(@RequestBody RecordExecutionFactDTO factDTO) {
        UUID id = executionFactService.recordExecutionFact(factDTO);
        return ResponseEntity.created(URI.create("/api/v1/execution-facts/" + id)).body(new CreatedDTO(id));
    }

    @GetMapping("/{id}")
    @Operation(description = "Returns an execution fact with its testimonies. 404 if not found.")
    public GetExecutionFactDTO getById(@PathVariable UUID id) {
        return executionFactService.getById(id);
    }

    @GetMapping
    @Operation(description = "Facts that started or finished in the range.")
    public PageResponse<GetExecutionFactDTO> getInRange(@RequestParam LocalDateTime from,
                                                        @RequestParam(required = false) LocalDateTime to,
                                                        @RequestParam(required = false) UUID executorId,
                                                        @RequestParam(defaultValue = "0") Integer page,
                                                        @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) Integer pageSize) {
        return executionFactService.getInRange(from, to, executorId, page, pageSize);
    }

    @GetMapping("/active")
    @Operation(description = "Unfinished facts that started in the range.")
    public PageResponse<GetExecutionFactDTO> getActiveInRange(@RequestParam LocalDateTime from,
                                                              @RequestParam(required = false) LocalDateTime to,
                                                              @RequestParam(required = false) UUID executorId,
                                                              @RequestParam(defaultValue = "0") Integer page,
                                                              @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
                                                              Integer pageSize) {
        return executionFactService.getActiveInRange(from, to, executorId, page, pageSize);
    }

    @GetMapping("/finished")
    @Operation(description = "Facts that finished in the range.")
    public PageResponse<GetExecutionFactDTO> getFinishedInRange(@RequestParam LocalDateTime from,
                                                                @RequestParam(required = false) LocalDateTime to,
                                                                @RequestParam(required = false) UUID executorId,
                                                                @RequestParam(defaultValue = "0") Integer page,
                                                                @RequestParam(defaultValue = DEFAULT_PAGE_SIZE)
                                                                Integer pageSize) {
        return executionFactService.getFinishedInRange(from, to, executorId, page, pageSize);
    }

    @PostMapping("/{id}/finish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Sets the finish time to now. Only the executor or an ADMIN. 409 if already finished.")
    public void finishExecution(@PathVariable UUID id, Authentication authentication) {
        executionFactService.finishExecution(id, authentication);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Deletes an execution fact of the caller (ADMIN: any). 409 if it was testified.")
    public void deleteExecutionFact(@PathVariable UUID id) {
        executionFactService.deleteExecutionFact(id);
    }

    @PostMapping("/{id}/testimonies")
    @Operation(description = "The caller testifies the execution fact. 404 if it does not exist,"
            + " 409 if the caller already testified it.")
    public ResponseEntity<CreatedDTO> testifyExecutionFact(@PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new CreatedDTO(testimonyService.testifyExecutionFact(id, authentication)));
    }

    @GetMapping("/{id}/testimonies")
    @Operation(description = "Testimonies of the execution fact, oldest first.")
    public PageResponse<GetTestimonyDTO> getTestimoniesForExecutionFact(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) Integer pageSize) {
        return testimonyService.getTestimoniesForExecutionFact(id, page, pageSize);
    }

}

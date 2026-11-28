package com.duty.manager.controller;

import com.duty.manager.dto.ChangePasswordDTO;
import com.duty.manager.dto.CreatedDTO;
import com.duty.manager.dto.GetParticipantDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RegisterParticipantDTO;
import com.duty.manager.service.ParticipantService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/participants")
public class ParticipantController {

    private final ParticipantService participantService;

    @PostMapping
    @Operation(description = "Registers a participant (ADMIN only). 409 if the email is taken.")
    public ResponseEntity<CreatedDTO> register(@RequestBody RegisterParticipantDTO participantDTO) {
        UUID id = participantService.registerParticipant(participantDTO);
        return ResponseEntity.created(URI.create("/api/v1/participants/" + id)).body(new CreatedDTO(id));
    }

    @GetMapping("/{id}")
    @Operation(description = "Returns a participant by id. 404 if not found.")
    public GetParticipantDTO getParticipant(@PathVariable UUID id) {
        return participantService.getParticipant(id);
    }

    @GetMapping("/by-email/{email}")
    @Operation(description = "Returns a participant by email. 404 if not found.")
    public GetParticipantDTO getParticipantByEmail(@PathVariable String email) {
        return participantService.getParticipantByEmail(email);
    }

    @GetMapping
    @Operation(description = "Returns participants sorted by full name. page >= 0, 1 <= pageSize <= 200.")
    public PageResponse<GetParticipantDTO> getParticipants(
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "" + PageResponse.DEFAULT_PAGE_SIZE) Integer pageSize) {
        return participantService.getParticipants(page, pageSize);
    }

    @PostMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(description = "Changes a password. Only the participant or an ADMIN; the old password must match.")
    public void changePassword(@PathVariable UUID id, @RequestBody ChangePasswordDTO passwordDTO,
                               Authentication authentication) {
        participantService.changePassword(id, passwordDTO, authentication);
    }

}

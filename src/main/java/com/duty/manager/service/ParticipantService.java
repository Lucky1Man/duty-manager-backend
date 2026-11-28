package com.duty.manager.service;

import com.duty.manager.dto.ChangePasswordDTO;
import com.duty.manager.dto.GetParticipantDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RegisterParticipantDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

@Validated
public interface ParticipantService {

    UUID registerParticipant(@NotNull @Valid RegisterParticipantDTO registerParticipantDTO);

    GetParticipantDTO getParticipant(@NotNull UUID id);

    GetParticipantDTO getParticipantByEmail(@NotNull String email);

    PageResponse<GetParticipantDTO> getParticipants(@NotNull @Min(0) Integer page,
                                                    @NotNull @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) Integer pageSize);

    /** Only the participant themselves or an admin may change a password, and the old password must match. */
    void changePassword(@NotNull UUID id, @NotNull @Valid ChangePasswordDTO changePasswordDTO,
                        @NotNull Authentication authentication);

}

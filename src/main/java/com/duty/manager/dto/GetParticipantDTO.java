package com.duty.manager.dto;

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

@SuperBuilder(setterPrefix = "with")
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonPropertyOrder({"id", "fullName", "email", "role"})
public class GetParticipantDTO extends GetSecuredDTO {

    private UUID id;

    private String fullName;

    private String email;

    /** ADMIN, PARTICIPANT or GUEST. */
    private String role;

    @JsonGetter
    public String getFullName() {
        return super.getSecuredString(fullName);
    }

    @JsonGetter
    public String getEmail() {
        return super.getSecuredString(email);
    }

}

package com.duty.manager.dto;

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.ZonedDateTime;
import java.util.UUID;

/** A testimony is always read in the context of its execution fact, so it does not repeat the fact's data. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonPropertyOrder({"id", "witnessId", "witnessFullName", "timestamp"})
public class GetTestimonyDTO extends GetSecuredDTO {

    private UUID id;

    private UUID witnessId;

    private String witnessFullName;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private ZonedDateTime timestamp;

    @JsonGetter
    public String getWitnessFullName() {
        return super.getSecuredString(witnessFullName);
    }

}

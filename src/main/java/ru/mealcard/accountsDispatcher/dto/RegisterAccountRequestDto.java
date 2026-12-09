package ru.mealcard.accountsDispatcher.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
public class RegisterAccountRequestDto {
    @JsonProperty("batchUuid")
    private String batchUuid;

    @JsonProperty("sourceSystem")
    private String sourceSystem;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("targets")
    private List<Target> targets;

}

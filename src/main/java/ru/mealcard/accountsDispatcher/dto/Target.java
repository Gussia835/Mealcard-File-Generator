package ru.mealcard.accountsDispatcher.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
public class Target {
    @JsonProperty("jdbcUrl")
    private String jdbcUrl;

    @JsonProperty("type")
    private String type;

    @JsonProperty("accounts")
    private List<String> accounts;

}

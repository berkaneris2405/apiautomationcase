package com.meatec.automation.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class TutorialResponse {

    private String id;
    private String title;
    private String description;
    private Boolean published;
    private String createdAt;
    private String updatedAt;
}

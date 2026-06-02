package com.meatec.automation.model.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class LoginResponse {

    private String id;
    private String username;
    private String email;
    private List<String> roles;
    private String accessToken;
    private String refreshToken;
}

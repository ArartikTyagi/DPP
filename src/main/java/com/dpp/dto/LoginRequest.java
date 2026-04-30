package com.dpp.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Login request */
@Data
public class LoginRequest {

    @NotBlank
    private String username;

    @NotBlank
    private String password;
}

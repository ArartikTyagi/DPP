package com.dpp.dto;

import com.dpp.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Set;

/** User registration request */
@Data
public class RegisterRequest {

    @NotBlank
    private String username;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    private String password;

    private String organizationName;
    private String organizationCountry;

    // Default role if not specified: CONSUMER
    private Set<User.UserRole> roles;
}

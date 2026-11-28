package com.procureflow.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record CreateUserRequest(
        @Email @NotBlank @Size(max = 320) String email,
        @NotBlank @Size(min = 12, max = 72, message = "Password must be 12 to 72 characters") String password,
        @Size(max = 100) String firstName,
        @Size(max = 100) String lastName,
        @NotEmpty Set<String> roleNames) {
}

package com.procureflow.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record CreateInviteRequest(
        @Email @NotBlank @Size(max = 320) String email,
        @NotEmpty Set<String> roleNames) {
}

package com.procureflow.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Registration payload. {@code tenantSlug} is always required: an unknown
 * slug creates the workspace (then {@code tenantName} is required and the
 * caller becomes admin), a known slug joins it — but only with a live
 * invite token for the registrant's address.
 */
public record RegisterRequest(
        @Email @NotBlank @Size(max = 320) String email,
        @NotBlank @Size(min = 12, max = 72, message = "Password must be 12 to 72 characters") String password,
        @Size(max = 100) String firstName,
        @Size(max = 100) String lastName,
        @NotBlank
                @Size(max = 100)
                @Pattern(regexp = "[a-z0-9][a-z0-9-]*", message = "Workspace slug may contain lowercase letters, digits and hyphens")
                String tenantSlug,
        @Size(max = 200) String tenantName,
        @Size(max = 200) String inviteToken) {
}

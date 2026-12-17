package com.shoploc.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.shoploc.user.validation.PasswordUtf8Size;

/** Same length rule for the new password as at sign-up (12 to 72 characters, 72 bytes max for BCrypt). */
public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 12, max = 72) @PasswordUtf8Size String newPassword) {

    /** Never print the passwords, even if the object ends up in a log. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[****]";
    }
}

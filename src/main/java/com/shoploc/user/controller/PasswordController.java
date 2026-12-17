package com.shoploc.user.controller;

import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.shoploc.user.dto.ChangePasswordRequest;
import com.shoploc.user.dto.LoginResponse;
import com.shoploc.user.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Password of the logged-in user. Only route allowed with a restricted token (see PasswordChangeRequiredFilter). */
@RestController
@RequestMapping("/api/users/me")
@Tag(name = "Authentication")
@SecurityRequirement(name = "bearerAuth")
public class PasswordController {

    private final AuthService authService;

    public PasswordController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/password")
    @Operation(summary = "Change my password",
            description = "Required at first login when the password was chosen by someone else (passwordChangeRequired: true). "
                    + "Returns a new token without the pwd_change_required claim: no need to log in again.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Password changed, new token in the body"),
        @ApiResponse(responseCode = "400", description = "VALIDATION_ERROR (new password not 12-72 characters), "
                + "INVALID_CURRENT_PASSWORD or PASSWORD_UNCHANGED"),
        @ApiResponse(responseCode = "401", description = "No valid token"),
        @ApiResponse(responseCode = "403", description = "ACCOUNT_DISABLED or ACCOUNT_PENDING")
    })
    public LoginResponse changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return authService.changePassword(UUID.fromString(jwt.getSubject()), request);
    }
}

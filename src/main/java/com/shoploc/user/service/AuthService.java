package com.shoploc.user.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.shoploc.user.dto.ChangePasswordRequest;
import com.shoploc.user.dto.LoginRequest;
import com.shoploc.user.dto.LoginResponse;
import com.shoploc.user.entity.AppUser;
import com.shoploc.user.entity.MerchantRequest;
import com.shoploc.user.entity.UserRole;
import com.shoploc.user.entity.UserStatus;
import com.shoploc.user.exception.AccountNotActiveException;
import com.shoploc.user.exception.InvalidCredentialsException;
import com.shoploc.user.exception.PasswordChangeException;
import com.shoploc.user.repository.AppUserRepository;
import com.shoploc.user.repository.MerchantRequestRepository;
import com.shoploc.user.repository.UserPermissionRepository;
import com.shoploc.user.security.JwtService;

@Service
public class AuthService {

    private final AppUserRepository appUserRepository;
    private final UserPermissionRepository userPermissionRepository;
    private final MerchantRequestRepository merchantRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    // Fake hash, compared when the email does not exist, so the response time stays similar.
    private final String dummyHash;

    public AuthService(AppUserRepository appUserRepository,
                       UserPermissionRepository userPermissionRepository,
                       MerchantRequestRepository merchantRequestRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.appUserRepository = appUserRepository;
        this.userPermissionRepository = userPermissionRepository;
        this.merchantRequestRepository = merchantRequestRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<AppUser> found = appUserRepository.findByEmail(email);

        // We always compare with a hash (the real one, or a fake one).
        String hash = found.map(AppUser::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);

        if (found.isEmpty() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        AppUser user = found.get();
        checkAccountCanLogin(user);
        return jwtService.createToken(user, permissionsOf(user));
    }

    /**
     * Changes the password of the logged-in user (id from the "sub" claim) and returns a new token.
     * After success the flag passwordChangeRequired is false, so the new token gives normal access.
     */
    @Transactional
    public LoginResponse changePassword(UUID userId, ChangePasswordRequest request) {
        // Token valid but account deleted: same answer as wrong credentials.
        AppUser user = appUserRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
        checkAccountCanLogin(user);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new PasswordChangeException("INVALID_CURRENT_PASSWORD", "The current password is incorrect");
        }
        // Compared with the stored hash: the old password itself is never kept in clear.
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new PasswordChangeException("PASSWORD_UNCHANGED", "The new password must be different from the current one");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangeRequired(false);
        // Flush now: updated_at and version are written, and a concurrent change fails here (optimistic lock).
        AppUser saved = appUserRepository.saveAndFlush(user);
        return jwtService.createToken(saved, permissionsOf(saved));
    }

    private List<String> permissionsOf(AppUser user) {
        return userPermissionRepository.findByUser_Id(user.getId()).stream()
                .map(permission -> permission.getPermission().name())
                .toList();
    }

    private void checkAccountCanLogin(AppUser user) {
        if (user.getStatus() == UserStatus.DISABLED) {
            throw new AccountNotActiveException("ACCOUNT_DISABLED", null, null);
        }
        if (user.getStatus() == UserStatus.PENDING) {
            if (user.getRole() == UserRole.MERCHANT) {
                Optional<MerchantRequest> lastRequest =
                        merchantRequestRepository.findFirstByUser_IdOrderByCreatedAtDesc(user.getId());
                if (lastRequest.isPresent()) {
                    throw new AccountNotActiveException("ACCOUNT_PENDING",
                            lastRequest.get().getStatus(), lastRequest.get().getRefusalReason());
                }
            }
            throw new AccountNotActiveException("ACCOUNT_PENDING", null, null);
        }
    }
}

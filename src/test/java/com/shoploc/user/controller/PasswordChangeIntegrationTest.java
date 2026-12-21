package com.shoploc.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.jayway.jsonpath.JsonPath;
import com.shoploc.user.entity.AppUser;
import com.shoploc.user.entity.UserRole;
import com.shoploc.user.entity.UserStatus;
import com.shoploc.user.repository.AppUserRepository;
import com.shoploc.user.security.JwtService;
import com.shoploc.user.service.AssociationInitializationService;
import com.shoploc.user.testcontainers.TestcontainersConfiguration;

/**
 * GLOP-164, integration test: real database (Testcontainers), real security chain and real tokens
 * (we log in through the API, we do not fake the JWT). Not @Transactional: every change is really committed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
    "ASSOCIATION_ADMIN_EMAIL=" + PasswordChangeIntegrationTest.ADMIN_EMAIL,
    "ASSOCIATION_ADMIN_PASSWORD=" + PasswordChangeIntegrationTest.INITIAL_PASSWORD
})
class PasswordChangeIntegrationTest {

    static final String ADMIN_EMAIL = "first-login-admin@example.org";
    static final String INITIAL_PASSWORD = "initial-password-from-env";
    private static final String NEW_PASSWORD = "chosen-by-the-owner-42";

    private static final String LOGIN_URL = "/api/users/auth/login";
    private static final String CHANGE_URL = "/api/users/me/password";
    private static final String PROTECTED_URL = "/api/users/merchant-requests";
    private static final String CODE = "$.code";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private AssociationInitializationService initializationService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private JwtEncoder jwtEncoder;

    private AppUser admin;

    /** Same as a first startup of the service: the association account is created from the environment. */
    @BeforeEach
    void startService() {
        initializationService.initializeFirstAssociationAccount();
        admin = appUserRepository.findByEmail(ADMIN_EMAIL).orElseThrow();
    }

    @AfterEach
    void cleanUp() {
        // Permissions and merchant requests are deleted with the account (ON DELETE CASCADE).
        appUserRepository.deleteById(admin.getId());
    }

    // ---------- value of the flag ----------

    @Test
    void associationAccountCreatedAtStartupMustChangeItsPassword() {
        assertThat(admin.getPasswordChangeRequired()).isTrue();
    }

    @Test
    void customerAndMerchantChooseTheirPasswordSoTheFlagIsFalse() throws Exception {
        AppUser customer = new AppUser();
        customer.setEmail("customer-" + UUID.randomUUID() + "@example.org");
        customer.setPasswordHash(passwordEncoder.encode(NEW_PASSWORD));
        customer.setFirstName("Test");
        customer.setLastName("Customer");
        customer.setRole(UserRole.CUSTOMER);
        customer.setStatus(UserStatus.ACTIVE);
        customer = appUserRepository.save(customer);

        String merchantEmail = "merchant-" + UUID.randomUUID() + "@example.org";
        mockMvc.perform(post("/api/users/merchants").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","firstName":"Test","lastName":"Merchant",
                 "storeName":"Bakery","storeAddress":"1 rue de Lille"}""".formatted(merchantEmail, NEW_PASSWORD)))
                .andExpect(status().isCreated());
        AppUser merchant = appUserRepository.findByEmail(merchantEmail).orElseThrow();

        try {
            assertThat(customer.getPasswordChangeRequired()).isFalse();
            assertThat(merchant.getPasswordChangeRequired()).isFalse();
        } finally {
            appUserRepository.deleteById(customer.getId());
            appUserRepository.deleteById(merchant.getId());
        }
    }

    // ---------- first login and blocking ----------

    @Test
    void firstLoginGivesARestrictedToken() throws Exception {
        String body = login(INITIAL_PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true))
                .andExpect(jsonPath("$.expiresIn").value(15 * 60))
                .andReturn().getResponse().getContentAsString();

        String token = JsonPath.read(body, "$.accessToken");
        assertThat(jwtDecoder.decode(token).getClaimAsBoolean(JwtService.PASSWORD_CHANGE_REQUIRED_CLAIM)).isTrue();
    }

    @Test
    void restrictedTokenIsRefusedEverywhereExceptThePasswordChange() throws Exception {
        String token = firstLoginToken();

        // The association has VALIDATE_MERCHANTS, so without the restriction this call would give 200.
        mockMvc.perform(get(PROTECTED_URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath(CODE).value("PASSWORD_CHANGE_REQUIRED"));
        mockMvc.perform(post(PROTECTED_URL + "/" + UUID.randomUUID() + "/accept").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath(CODE).value("PASSWORD_CHANGE_REQUIRED"));
        // Same path with another method: still refused.
        mockMvc.perform(get(CHANGE_URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath(CODE).value("PASSWORD_CHANGE_REQUIRED"));
    }

    // ---------- password change ----------

    @Test
    void validChangeResetsTheFlagAndTheNewTokenGivesNormalAccess(CapturedOutput output) throws Exception {
        long versionBefore = admin.getVersion();

        String body = changePassword(firstLoginToken(), INITIAL_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                .andReturn().getResponse().getContentAsString();

        String newToken = JsonPath.read(body, "$.accessToken");
        assertThat(jwtDecoder.decode(newToken).hasClaim(JwtService.PASSWORD_CHANGE_REQUIRED_CLAIM)).isFalse();
        mockMvc.perform(get(PROTECTED_URL).header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());

        AppUser saved = reloadedAdmin();
        assertThat(saved.getPasswordChangeRequired()).isFalse();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, saved.getPasswordHash())).isTrue();
        assertThat(saved.getVersion()).isGreaterThan(versionBefore);
        assertThat(saved.getUpdatedAt()).isAfter(admin.getUpdatedAt());

        // The old password no longer works, the new one gives a normal token.
        login(INITIAL_PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(false));

        // No password in the responses or in the logs.
        assertThat(body).doesNotContain(INITIAL_PASSWORD).doesNotContain(NEW_PASSWORD);
        assertThat(output.getAll()).doesNotContain(INITIAL_PASSWORD).doesNotContain(NEW_PASSWORD);
    }

    @Test
    void samePasswordIsRefused() throws Exception {
        changePassword(firstLoginToken(), INITIAL_PASSWORD, INITIAL_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("PASSWORD_UNCHANGED"));

        assertThat(reloadedAdmin().getPasswordChangeRequired()).isTrue();
    }

    @Test
    void wrongCurrentPasswordIsRefused() throws Exception {
        changePassword(firstLoginToken(), "not-the-current-password", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("INVALID_CURRENT_PASSWORD"));

        assertThat(reloadedAdmin().getPasswordChangeRequired()).isTrue();
    }

    @Test
    void newPasswordOf11CharactersIsRefused() throws Exception {
        changePassword(firstLoginToken(), INITIAL_PASSWORD, "a".repeat(11))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("VALIDATION_ERROR"));

        assertThat(reloadedAdmin().getPasswordChangeRequired()).isTrue();
    }

    @Test
    void newPasswordOf73CharactersIsRefused() throws Exception {
        changePassword(firstLoginToken(), INITIAL_PASSWORD, "a".repeat(73))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("VALIDATION_ERROR"));

        assertThat(reloadedAdmin().getPasswordChangeRequired()).isTrue();
    }

    @Test
    void withoutTokenGives401() throws Exception {
        mockMvc.perform(post(CHANGE_URL).contentType(MediaType.APPLICATION_JSON)
                        .content(changeBody(INITIAL_PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    // ---------- two cities ----------

    @Test
    void restrictedTokenFromAnotherCityIsRejected() throws Exception {
        // Same account id, same secret, but the token was issued for Paris: the Lille instance refuses it.
        String parisToken = token(admin.getId(), "paris");

        changePassword(parisToken, INITIAL_PASSWORD, NEW_PASSWORD).andExpect(status().isUnauthorized());

        assertThat(reloadedAdmin().getPasswordChangeRequired()).isTrue();
        assertThat(passwordEncoder.matches(INITIAL_PASSWORD, reloadedAdmin().getPasswordHash())).isTrue();
    }

    // ---------- restart ----------

    @Test
    void restartDoesNotResetTheChangedPasswordNorTheFlag() throws Exception {
        changePassword(firstLoginToken(), INITIAL_PASSWORD, NEW_PASSWORD).andExpect(status().isOk());
        String hashAfterChange = reloadedAdmin().getPasswordHash();

        // Second startup, ASSOCIATION_ADMIN_PASSWORD still set to the initial value.
        initializationService.initializeFirstAssociationAccount();

        AppUser afterRestart = reloadedAdmin();
        assertThat(afterRestart.getPasswordHash()).isEqualTo(hashAfterChange);
        assertThat(afterRestart.getPasswordChangeRequired()).isFalse();
        login(NEW_PASSWORD).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post(LOGIN_URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(ADMIN_EMAIL, password)));
    }

    private String firstLoginToken() throws Exception {
        String body = login(INITIAL_PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mockMvc.perform(post(CHANGE_URL).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(changeBody(current, next)));
    }

    private static String changeBody(String current, String next) {
        return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
    }

    /** Restricted token signed with the shared secret, for the given city. */
    private String token(UUID userId, String city) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(userId.toString())
                .claim("city", city)
                .claim("role", "ASSOCIATION")
                .claim("permissions", List.of("VALIDATE_MERCHANTS"))
                .claim(JwtService.PASSWORD_CHANGE_REQUIRED_CLAIM, true)
                .issuedAt(now)
                .expiresAt(now.plus(15, ChronoUnit.MINUTES))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private AppUser reloadedAdmin() {
        return appUserRepository.findById(admin.getId()).orElseThrow();
    }
}

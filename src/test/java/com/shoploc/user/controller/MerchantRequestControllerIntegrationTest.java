package com.shoploc.user.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import com.shoploc.user.entity.AppUser;
import com.shoploc.user.entity.MerchantRequest;
import com.shoploc.user.entity.MerchantRequestStatus;
import com.shoploc.user.entity.PermissionType;
import com.shoploc.user.entity.UserPermission;
import com.shoploc.user.entity.UserRole;
import com.shoploc.user.entity.UserStatus;
import com.shoploc.user.repository.AppUserRepository;
import com.shoploc.user.repository.MerchantRequestRepository;
import com.shoploc.user.repository.UserPermissionRepository;
import com.shoploc.user.security.JwtService;
import com.shoploc.user.testcontainers.TestcontainersConfiguration;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Transactional
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
	"ASSOCIATION_ADMIN_EMAIL=admin@association.com",
	"ASSOCIATION_ADMIN_PASSWORD=SecurePassword123!"
})
class MerchantRequestControllerIntegrationTest {

	@LocalServerPort
	private int port;

	@Autowired
	private TestRestTemplate restTemplate;

	@Autowired
	private AppUserRepository appUserRepository;

	@Autowired
	private MerchantRequestRepository merchantRequestRepository;

	@Autowired
	private UserPermissionRepository userPermissionRepository;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private AppUser associationUser;
	private String associationToken;
	private AppUser merchantUser;
	private MerchantRequest merchantRequest;

	@BeforeEach
	void setUp() {
		merchantRequestRepository.deleteAll();
		userPermissionRepository.deleteAll();
		appUserRepository.deleteAll();

		associationUser = new AppUser();
		associationUser.setEmail("association@example.com");
		associationUser.setPasswordHash(passwordEncoder.encode("SecurePassword123!"));
		associationUser.setFirstName("Association");
		associationUser.setLastName("Admin");
		associationUser.setRole(UserRole.ASSOCIATION);
		associationUser.setStatus(UserStatus.ACTIVE);
		associationUser.setEmailVerified(true);
		associationUser = appUserRepository.save(associationUser);

		UserPermission permission = new UserPermission();
		permission.setUser(associationUser);
		permission.setPermission(PermissionType.VALIDATE_MERCHANTS);
		userPermissionRepository.save(permission);

		associationToken = jwtService.createToken(associationUser, List.of("VALIDATE_MERCHANTS")).accessToken();

		merchantUser = new AppUser();
		merchantUser.setEmail("merchant@example.com");
		merchantUser.setPasswordHash(passwordEncoder.encode("MerchantPassword123!"));
		merchantUser.setFirstName("John");
		merchantUser.setLastName("Merchant");
		merchantUser.setRole(UserRole.MERCHANT);
		merchantUser.setStatus(UserStatus.PENDING);
		merchantUser.setEmailVerified(false);
		merchantUser = appUserRepository.save(merchantUser);

		merchantRequest = new MerchantRequest();
		merchantRequest.setUser(merchantUser);
		merchantRequest.setStoreName("John's Store");
		merchantRequest.setStoreAddress("123 Main Street");
		merchantRequest.setStatus(MerchantRequestStatus.PENDING);
		merchantRequest = merchantRequestRepository.save(merchantRequest);
	}

	@Test
	void shouldListPendingMerchantRequestsWithValidPermission() {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=PENDING",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains(merchantRequest.getId().toString()));
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains("John's Store"));
	}

	@Test
	void shouldNotExposeEmailOrPasswordInResponse() {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=PENDING",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertFalse(response.getBody().contains("merchant@example.com"));
		org.junit.jupiter.api.Assertions.assertFalse(response.getBody().contains("passwordHash"));
	}

	@Test
	void shouldReturn401WithoutToken() {
		ResponseEntity<String> response = restTemplate.getForEntity(
			"http://localhost:" + port + "/api/users/merchant-requests?status=PENDING",
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
	}

	@Test
	void shouldReturn403WithoutValidatePermission() {
		AppUser userWithoutPermission = new AppUser();
		userWithoutPermission.setEmail("merchant2@example.com");
		userWithoutPermission.setPasswordHash(passwordEncoder.encode("Password123!"));
		userWithoutPermission.setFirstName("John");
		userWithoutPermission.setLastName("NoPerms");
		userWithoutPermission.setRole(UserRole.MERCHANT);
		userWithoutPermission.setStatus(UserStatus.ACTIVE);
		userWithoutPermission.setEmailVerified(true);
		userWithoutPermission = appUserRepository.save(userWithoutPermission);

		String tokenWithoutPermission = jwtService.createToken(userWithoutPermission, List.of()).accessToken();

		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + tokenWithoutPermission);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=PENDING",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
	}

	@Test
	void shouldFilterByAcceptedStatus() {
		MerchantRequest acceptedRequest = new MerchantRequest();
		acceptedRequest.setUser(merchantUser);
		acceptedRequest.setStoreName("Another Store");
		acceptedRequest.setStoreAddress("456 Oak Avenue");
		acceptedRequest.setStatus(MerchantRequestStatus.ACCEPTED);
		merchantRequestRepository.save(acceptedRequest);

		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=ACCEPTED",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains("Another Store"));
	}

	@Test
	void shouldReturnEmptyListWhenNoMatches() {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=ACCEPTED",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains("\"content\":[]"));
	}

	@Test
	void shouldEnforceSizeLimit() {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests?status=PENDING&size=100",
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains("\"size\":50"));
	}

	@Test
	void shouldGetMerchantRequestDetail() {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests/" + merchantRequest.getId(),
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains(merchantRequest.getId().toString()));
		org.junit.jupiter.api.Assertions.assertTrue(response.getBody().contains("John"));
	}

	@Test
	void shouldReturn404WhenRequestDetailNotFound() {
		UUID nonExistentId = UUID.randomUUID();
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "Bearer " + associationToken);
		ResponseEntity<String> response = restTemplate.exchange(
			"http://localhost:" + port + "/api/users/merchant-requests/" + nonExistentId,
			org.springframework.http.HttpMethod.GET,
			new org.springframework.http.HttpEntity<>(headers),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
	}

	@Test
	void shouldReturn401OnDetailEndpointWithoutToken() {
		ResponseEntity<String> response = restTemplate.getForEntity(
			"http://localhost:" + port + "/api/users/merchant-requests/" + merchantRequest.getId(),
			String.class
		);
		org.junit.jupiter.api.Assertions.assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
	}
}

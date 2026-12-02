package com.shoploc.user.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import com.shoploc.user.dto.MerchantSignUpRequest;
import com.shoploc.user.entity.AppUser;
import com.shoploc.user.entity.MerchantRequest;
import com.shoploc.user.entity.MerchantRequestStatus;
import com.shoploc.user.entity.PermissionType;
import com.shoploc.user.entity.UserRole;
import com.shoploc.user.entity.UserStatus;
import com.shoploc.user.repository.AppUserRepository;
import com.shoploc.user.repository.MerchantRequestRepository;
import com.shoploc.user.security.JwtService;
import com.shoploc.user.service.MerchantService;
import com.shoploc.user.testcontainers.TestcontainersConfiguration;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class MerchantRequestControllerIntegrationTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private MerchantService merchantService;

	@Autowired
	private AppUserRepository appUserRepository;

	@Autowired
	private MerchantRequestRepository merchantRequestRepository;

	@Autowired
	private JwtService jwtService;

	private MockMvc mockMvc;
	private String agentTokenWithPermission;
	private String merchantToken;
	private String customerToken;
	private String agentTokenWithoutPermission;
	private AppUser agentWithPermission;
	private AppUser merchant;
	private AppUser customer;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context)
			.apply(SecurityMockMvcConfigurers.springSecurity())
			.build();

		merchantRequestRepository.deleteAll();
		appUserRepository.deleteAll();

		agentWithPermission = new AppUser();
		agentWithPermission.setEmail("agent@test.com");
		agentWithPermission.setPasswordHash("hashed");
		agentWithPermission.setFirstName("Agent");
		agentWithPermission.setLastName("Valid");
		agentWithPermission.setRole(UserRole.ASSOCIATION);
		agentWithPermission.setStatus(UserStatus.ACTIVE);
		agentWithPermission.setEmailVerified(true);
		agentWithPermission = appUserRepository.save(agentWithPermission);
		agentTokenWithPermission = jwtService.createToken(agentWithPermission,
			List.of(PermissionType.VALIDATE_MERCHANTS.name())).accessToken();

		AppUser agentWithoutPermission = new AppUser();
		agentWithoutPermission.setEmail("agent-no-perm@test.com");
		agentWithoutPermission.setPasswordHash("hashed");
		agentWithoutPermission.setFirstName("Agent");
		agentWithoutPermission.setLastName("NoPermission");
		agentWithoutPermission.setRole(UserRole.ASSOCIATION);
		agentWithoutPermission.setStatus(UserStatus.ACTIVE);
		agentWithoutPermission.setEmailVerified(true);
		agentWithoutPermission = appUserRepository.save(agentWithoutPermission);
		agentTokenWithoutPermission = jwtService.createToken(agentWithoutPermission, List.of()).accessToken();

		merchant = new AppUser();
		merchant.setEmail("merchant@test.com");
		merchant.setPasswordHash("hashed");
		merchant.setFirstName("John");
		merchant.setLastName("Merchant");
		merchant.setRole(UserRole.MERCHANT);
		merchant.setStatus(UserStatus.PENDING);
		merchant.setEmailVerified(false);
		merchant = appUserRepository.save(merchant);
		merchantToken = jwtService.createToken(merchant, List.of()).accessToken();

		customer = new AppUser();
		customer.setEmail("customer@test.com");
		customer.setPasswordHash("hashed");
		customer.setFirstName("Jane");
		customer.setLastName("Customer");
		customer.setRole(UserRole.CUSTOMER);
		customer.setStatus(UserStatus.ACTIVE);
		customer.setEmailVerified(true);
		customer = appUserRepository.save(customer);
		customerToken = jwtService.createToken(customer, List.of()).accessToken();

		createTestMerchantRequests();
	}

	private void createTestMerchantRequests() {
		for (int i = 0; i < 5; i++) {
			AppUser m = new AppUser();
			m.setEmail("merchant" + i + "@test.com");
			m.setPasswordHash("hashed");
			m.setFirstName("Merchant");
			m.setLastName("Test" + i);
			m.setRole(UserRole.MERCHANT);
			m.setStatus(UserStatus.PENDING);
			m.setEmailVerified(false);
			m = appUserRepository.save(m);

			MerchantRequest req = new MerchantRequest();
			req.setUser(m);
			req.setStoreName("Store " + i);
			req.setStoreAddress("Address " + i);
			if (i < 2) {
				req.setStatus(MerchantRequestStatus.PENDING);
			} else if (i < 4) {
				req.setStatus(MerchantRequestStatus.ACCEPTED);
				req.setReviewedAt(OffsetDateTime.now());
				req.setReviewedBy(agentWithPermission);
			} else {
				req.setStatus(MerchantRequestStatus.REFUSED);
				req.setRefusalReason("Address not found");
				req.setReviewedAt(OffsetDateTime.now());
				req.setReviewedBy(agentWithPermission);
			}
			merchantRequestRepository.save(req);
		}
	}

	@Test
	void list_returns401WhenNoToken() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void list_returns403WhenMissingPermission() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests")
			.header("Authorization", "Bearer " + agentTokenWithoutPermission))
			.andExpect(status().isForbidden());
	}

	@Test
	void list_returns403ForMerchantRole() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests")
			.header("Authorization", "Bearer " + merchantToken))
			.andExpect(status().isForbidden());
	}

	@Test
	void list_returns403ForCustomerRole() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests")
			.header("Authorization", "Bearer " + customerToken))
			.andExpect(status().isForbidden());
	}

	@Test
	void list_returns200ForValidAgent() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(2)))
			.andExpect(jsonPath("$.totalElements").value(2));
	}

	@Test
	void list_filtersByStatus() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?status=ACCEPTED")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(2)))
			.andExpect(jsonPath("$.totalElements").value(2));

		mockMvc.perform(get("/api/users/merchant-requests?status=REFUSED")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void list_sortsByCreatedAtAscending() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?status=PENDING")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].storeName").value("Store 0"))
			.andExpect(jsonPath("$.content[1].storeName").value("Store 1"));
	}

	@Test
	void list_limitsPageSize() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?size=100")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.size").value(50));
	}

	@Test
	void list_enforcesMinimumPageSize() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?size=0")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.size").value(1));
	}

	@Test
	void list_enforcesNonNegativePage() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?page=-1")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.number").value(0));
	}

	@Test
	void list_returnsEmptyPageWhenOutOfRange() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests?page=10")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(0)))
			.andExpect(jsonPath("$.totalElements").value(2));
	}

	@Test
	void list_doesNotExposeEmailOrPassword() throws Exception {
		mockMvc.perform(get("/api/users/merchant-requests")
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0]").exists())
			.andExpect(jsonPath("$.content[0].email").doesNotExist())
			.andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
			.andExpect(jsonPath("$.content[0].firstName").value("Merchant"))
			.andExpect(jsonPath("$.content[0].lastName").value("Test0"));
	}

	@Test
	void detail_returns401WhenNoToken() throws Exception {
		UUID id = merchantRequestRepository.findByStatusOrderByCreatedAtAsc(
			MerchantRequestStatus.PENDING, org.springframework.data.domain.PageRequest.of(0, 1))
			.getContent().stream().findFirst().map(MerchantRequest::getId).orElseThrow();

		mockMvc.perform(get("/api/users/merchant-requests/" + id))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void detail_returns403WhenMissingPermission() throws Exception {
		UUID id = merchantRequestRepository.findByStatusOrderByCreatedAtAsc(
			MerchantRequestStatus.PENDING, org.springframework.data.domain.PageRequest.of(0, 1))
			.getContent().stream().findFirst().map(MerchantRequest::getId).orElseThrow();

		mockMvc.perform(get("/api/users/merchant-requests/" + id)
			.header("Authorization", "Bearer " + agentTokenWithoutPermission))
			.andExpect(status().isForbidden());
	}

	@Test
	void detail_returns404WhenNotFound() throws Exception {
		UUID nonExistentId = UUID.randomUUID();

		mockMvc.perform(get("/api/users/merchant-requests/" + nonExistentId)
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isNotFound());
	}

	@Test
	void detail_returns200ForValidAgent() throws Exception {
		UUID id = merchantRequestRepository.findByStatusOrderByCreatedAtAsc(
			MerchantRequestStatus.PENDING, org.springframework.data.domain.PageRequest.of(0, 1))
			.getContent().stream().findFirst().map(MerchantRequest::getId).orElseThrow();

		mockMvc.perform(get("/api/users/merchant-requests/" + id)
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.firstName").value("Merchant"))
			.andExpect(jsonPath("$.storeName").value("Store 0"));
	}

	@Test
	void detail_doesNotExposeEmailOrPassword() throws Exception {
		UUID id = merchantRequestRepository.findByStatusOrderByCreatedAtAsc(
			MerchantRequestStatus.PENDING, org.springframework.data.domain.PageRequest.of(0, 1))
			.getContent().stream().findFirst().map(MerchantRequest::getId).orElseThrow();

		mockMvc.perform(get("/api/users/merchant-requests/" + id)
			.header("Authorization", "Bearer " + agentTokenWithPermission))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").doesNotExist())
			.andExpect(jsonPath("$.passwordHash").doesNotExist())
			.andExpect(jsonPath("$.firstName").value("Merchant"));
	}
}

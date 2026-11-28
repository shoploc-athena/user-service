package com.shoploc.user.controller;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import com.shoploc.user.dto.MerchantRequestResponse;
import com.shoploc.user.dto.MerchantSignUpRequest;
import com.shoploc.user.dto.MerchantSignUpResponse;
import com.shoploc.user.entity.MerchantRequestStatus;
import com.shoploc.user.service.MerchantService;

@RestController
@RequestMapping("/api/users")
@Tag(name = "User Management", description = "User registration and management endpoints")
public class UserController {

	private final MerchantService merchantService;

	public UserController(MerchantService merchantService) {
		this.merchantService = merchantService;
	}

	@PostMapping("/merchants")
	@Operation(summary = "Register a new merchant", description = "Create a new merchant account and pending merchant request. Email is normalized (trimmed and lowercased).")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "201", description = "Merchant registered successfully", content = @Content(schema = @Schema(implementation = MerchantSignUpResponse.class))),
		@ApiResponse(responseCode = "400", description = "Validation error (invalid email, weak password, etc.)"),
		@ApiResponse(responseCode = "409", description = "Email already exists")
	})
	public ResponseEntity<MerchantSignUpResponse> signUpMerchant(@Valid @RequestBody MerchantSignUpRequest request) {
		MerchantSignUpResponse response = merchantService.signUpMerchant(request);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@GetMapping("/merchant-requests")
	@PreAuthorize("hasAuthority('PERM_VALIDATE_MERCHANTS')")
	@Operation(summary = "List merchant subscription requests", description = "Retrieve paginated list of merchant requests filtered by status (default: PENDING), sorted by creation date ascending (oldest first). Size limited to 50.")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "200", description = "List retrieved successfully", content = @Content(schema = @Schema(implementation = Page.class))),
		@ApiResponse(responseCode = "401", description = "Unauthorized - no valid JWT"),
		@ApiResponse(responseCode = "403", description = "Forbidden - missing VALIDATE_MERCHANTS permission")
	})
	public ResponseEntity<Page<MerchantRequestResponse>> listMerchantRequests(
		@RequestParam(defaultValue = "PENDING") MerchantRequestStatus status,
		@PageableDefault(size = 20, page = 0, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
		if (pageable.getPageSize() > 50) {
			pageable = PageRequest.of(pageable.getPageNumber(), 50, pageable.getSort());
		}
		Page<MerchantRequestResponse> requests = merchantService.listMerchantRequests(status, pageable);
		return ResponseEntity.ok(requests);
	}

	@GetMapping("/merchant-requests/{id}")
	@PreAuthorize("hasAuthority('PERM_VALIDATE_MERCHANTS')")
	@Operation(summary = "Get merchant subscription request detail", description = "Retrieve details of a specific merchant subscription request by ID.")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "200", description = "Request found", content = @Content(schema = @Schema(implementation = MerchantRequestResponse.class))),
		@ApiResponse(responseCode = "401", description = "Unauthorized - no valid JWT"),
		@ApiResponse(responseCode = "403", description = "Forbidden - missing VALIDATE_MERCHANTS permission"),
		@ApiResponse(responseCode = "404", description = "Request not found")
	})
	public ResponseEntity<MerchantRequestResponse> getMerchantRequest(@PathVariable UUID id) {
		MerchantRequestResponse request = merchantService.getMerchantRequest(id);
		if (request == null) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok(request);
	}
}

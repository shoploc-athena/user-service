package com.shoploc.user.controller;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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
import com.shoploc.user.dto.MerchantRequestSummary;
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
	@SecurityRequirement(name = "bearerAuth")
	@Operation(summary = "List merchant subscription requests", description = "Retrieve paginated list of merchant requests filtered by status (default: PENDING), sorted by creation date ascending (oldest first). Page and size are clamped: page ≥ 0, 1 ≤ size ≤ 50.")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "200", description = "List retrieved successfully", content = @Content(schema = @Schema(implementation = Page.class))),
		@ApiResponse(responseCode = "400", description = "Bad request - invalid status or non-numeric pagination parameters"),
		@ApiResponse(responseCode = "401", description = "Unauthorized - no valid JWT"),
		@ApiResponse(responseCode = "403", description = "Forbidden - missing VALIDATE_MERCHANTS permission")
	})
	public ResponseEntity<Page<MerchantRequestSummary>> listMerchantRequests(
		@RequestParam(defaultValue = "PENDING") MerchantRequestStatus status,
		@RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		page = Math.max(page, 0);
		page = Math.min(page, Integer.MAX_VALUE / 2);
		size = Math.max(size, 1);
		size = Math.min(size, 50);
		Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
		Page<MerchantRequestSummary> requests = merchantService.listMerchantRequests(status, pageable);
		return ResponseEntity.ok(requests);
	}

	@GetMapping("/merchant-requests/{id}")
	@SecurityRequirement(name = "bearerAuth")
	@Operation(summary = "Get merchant subscription request detail", description = "Retrieve details of a specific merchant subscription request by ID.")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "200", description = "Request found", content = @Content(schema = @Schema(implementation = MerchantRequestSummary.class))),
		@ApiResponse(responseCode = "401", description = "Unauthorized - no valid JWT"),
		@ApiResponse(responseCode = "403", description = "Forbidden - missing VALIDATE_MERCHANTS permission"),
		@ApiResponse(responseCode = "404", description = "Request not found")
	})
	public ResponseEntity<MerchantRequestSummary> getMerchantRequest(@PathVariable UUID id) {
		MerchantRequestSummary request = merchantService.getMerchantRequest(id);
		return ResponseEntity.ok(request);
	}
}

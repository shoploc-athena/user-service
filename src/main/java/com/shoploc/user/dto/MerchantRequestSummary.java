package com.shoploc.user.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import com.shoploc.user.entity.MerchantRequest;
import com.shoploc.user.entity.MerchantRequestStatus;

public record MerchantRequestSummary(
        UUID id,
        String firstName,
        String lastName,
        String storeName,
        String storeAddress,
        MerchantRequestStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime reviewedAt,
        String refusalReason) {

    public static MerchantRequestSummary from(MerchantRequest request) {
        return new MerchantRequestSummary(
                request.getId(),
                request.getUser().getFirstName(),
                request.getUser().getLastName(),
                request.getStoreName(),
                request.getStoreAddress(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getReviewedAt(),
                request.getRefusalReason());
    }
}

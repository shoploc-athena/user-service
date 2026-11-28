package com.shoploc.user.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import com.shoploc.user.entity.MerchantRequestStatus;

public class MerchantRequestResponse {
    private UUID id;
    private String firstName;
    private String lastName;
    private String storeName;
    private String storeAddress;
    private MerchantRequestStatus status;
    private OffsetDateTime createdAt;
    private OffsetDateTime reviewedAt;
    private String refusalReason;

    public MerchantRequestResponse(UUID id, String firstName, String lastName, String storeName, String storeAddress, MerchantRequestStatus status, OffsetDateTime createdAt, OffsetDateTime reviewedAt, String refusalReason) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.storeName = storeName;
        this.storeAddress = storeAddress;
        this.status = status;
        this.createdAt = createdAt;
        this.reviewedAt = reviewedAt;
        this.refusalReason = refusalReason;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getStoreName() { return storeName; }
    public void setStoreName(String storeName) { this.storeName = storeName; }
    public String getStoreAddress() { return storeAddress; }
    public void setStoreAddress(String storeAddress) { this.storeAddress = storeAddress; }
    public MerchantRequestStatus getStatus() { return status; }
    public void setStatus(MerchantRequestStatus status) { this.status = status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(OffsetDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getRefusalReason() { return refusalReason; }
    public void setRefusalReason(String refusalReason) { this.refusalReason = refusalReason; }
}

package com.shoploc.user.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.shoploc.user.entity.AppUser;
import com.shoploc.user.entity.MerchantRequest;
import com.shoploc.user.entity.MerchantRequestStatus;

@Repository
public interface MerchantRequestRepository extends JpaRepository<MerchantRequest, UUID> {
    Optional<MerchantRequest> findFirstByUser_IdOrderByCreatedAtDesc(UUID userId);
    Optional<MerchantRequest> findByUser(AppUser user);

    @EntityGraph(attributePaths = "user")
    Page<MerchantRequest> findByStatusOrderByCreatedAtAsc(MerchantRequestStatus status, Pageable pageable);
}
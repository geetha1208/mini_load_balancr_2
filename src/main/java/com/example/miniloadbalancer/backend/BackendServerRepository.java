package com.example.miniloadbalancer.backend;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface BackendServerRepository extends JpaRepository<BackendServer, UUID> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByBaseUrl(String baseUrl);

    List<BackendServer> findByHealthyTrueOrderByIdAsc();

    @Modifying
    @Transactional
    @Query("update BackendServer b set b.healthy = :healthy where b.id = :id")
    void updateHealth(@Param("id") UUID id, @Param("healthy") boolean healthy);

    @Modifying
    @Transactional
    @Query("update BackendServer b set b.successfulRequests = b.successfulRequests + 1 where b.id = :id")
    void incrementSuccessfulRequests(@Param("id") UUID id);

    @Modifying
    @Transactional
    @Query("update BackendServer b set b.failedRequests = b.failedRequests + 1 where b.id = :id")
    void incrementFailedRequests(@Param("id") UUID id);
}

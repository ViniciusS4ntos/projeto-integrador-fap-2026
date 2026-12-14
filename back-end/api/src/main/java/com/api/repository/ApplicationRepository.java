
package com.api.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.api.entity.Application;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    Optional<Application> findBySlug(String slug);

    Optional<Application> findByExternalPort(Integer externalPort);

    boolean existsBySlug(String slug);

    boolean existsByExternalPort(Integer externalPort);

    List<Application> findByOwner(User owner);

    List<Application> findByOwnerId(Long ownerId);

    List<Application> findByStatus(ApplicationStatus status);

    Optional<Application> findByIdAndOwnerId(
        Long id,
        Long ownerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a FROM Application a
        WHERE a.id = :applicationId
        AND a.owner.id = :ownerId
        """)
    Optional<Application> findByIdAndOwnerIdForUpdate(
        @Param("applicationId") Long applicationId,
        @Param("ownerId") Long ownerId
    );
}

package com.procureflow.approval.infrastructure;

import com.procureflow.approval.domain.ApprovalDelegation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence adapter for approval delegations. Used only by the approval module. */
public interface ApprovalDelegationRepository extends JpaRepository<ApprovalDelegation, UUID> {

    Optional<ApprovalDelegation> findByIdAndTenantId(UUID id, UUID tenantId);

    /** Bounded read: live delegations are capped at creation time. */
    List<ApprovalDelegation> findTop200ByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    long countByTenantIdAndEndsAtAfter(UUID tenantId, Instant now);

    @Modifying
    @Query("delete from ApprovalDelegation d where d.tenantId = :tenantId and d.endsAt <= :now")
    int deleteExpired(@Param("tenantId") UUID tenantId, @Param("now") Instant now);

    @Query("select d from ApprovalDelegation d where d.tenantId = :tenantId"
            + " and d.delegateId = :delegateId and d.startsAt <= :now and d.endsAt > :now")
    List<ApprovalDelegation> findActiveForDelegate(
            @Param("tenantId") UUID tenantId, @Param("delegateId") UUID delegateId, @Param("now") Instant now);

    /** True only for the grant that names this delegator and delegate. */
    @Query("select count(d) > 0 from ApprovalDelegation d where d.tenantId = :tenantId"
            + " and d.delegatorId = :delegatorId and d.delegateId = :delegateId"
            + " and d.startsAt <= :now and d.endsAt > :now")
    boolean existsActiveForDelegator(
            @Param("tenantId") UUID tenantId,
            @Param("delegatorId") UUID delegatorId,
            @Param("delegateId") UUID delegateId,
            @Param("now") Instant now);
}

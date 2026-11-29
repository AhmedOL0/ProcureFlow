package com.procureflow.approval.infrastructure;

import com.procureflow.approval.domain.ApprovalAssignment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence adapter for per-request approval assignments. Used only by the approval module. */
public interface ApprovalAssignmentRepository extends JpaRepository<ApprovalAssignment, UUID> {

    Optional<ApprovalAssignment> findByTenantIdAndRequestId(UUID tenantId, UUID requestId);

    boolean existsByRequestId(UUID requestId);

    /**
     * Overdue rows that still have a next step, locked for one escalation
     * batch. The EXISTS subquery excludes terminal assignments, so a sweep
     * cannot spin forever on rows that have nowhere left to go.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ApprovalAssignment a where a.dueAt <= :now"
            + " and exists (select 1 from ApprovalStep s where s.workflowId = a.workflowId"
            + " and s.stepOrder > a.currentStepOrder) order by a.dueAt asc")
    List<ApprovalAssignment> findEscalatable(@Param("now") Instant now, Pageable pageable);
}

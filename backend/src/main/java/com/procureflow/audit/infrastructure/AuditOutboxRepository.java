package com.procureflow.audit.infrastructure;

import com.procureflow.audit.domain.AuditOutboxEvent;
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

/** Persistence adapter for pending audit writes. Rows delete once relayed. */
public interface AuditOutboxRepository extends JpaRepository<AuditOutboxEvent, UUID> {

    /**
     * Due ids only: the relay claim is bounded and does not load payloads
     * just to discover that another instance already delivered them.
     */
    @Query("select e.id from AuditOutboxEvent e where e.nextAttemptAt <= :now" + " order by e.occurredAt asc")
    List<UUID> findDueIds(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from AuditOutboxEvent e where e.id = :id")
    Optional<AuditOutboxEvent> lockById(@Param("id") UUID id);

    @Query("select min(e.occurredAt) from AuditOutboxEvent e")
    Instant oldestOccurredAt();
}

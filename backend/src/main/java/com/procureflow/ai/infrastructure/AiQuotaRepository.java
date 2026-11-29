package com.procureflow.ai.infrastructure;

import com.procureflow.ai.domain.AiQuota;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Atomic budget operations. The conditional UPDATE is the concurrency
 * control: no read-then-act, no row lock held while the provider call runs.
 */
public interface AiQuotaRepository extends JpaRepository<AiQuota, UUID> {

    @Modifying
    @Query(value = "insert into ai_quota (id, tenant_id, period_start, used_tokens, reserved_tokens, updated_at)"
            + " values (:id, :tenantId, :periodStart, 0, 0, :now)"
            + " on conflict (tenant_id, period_start) do nothing", nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("tenantId") UUID tenantId,
            @Param("periodStart") LocalDate periodStart,
            @Param("now") Instant now);

    /**
     * Reserves {@code tokens} only while used + reserved + tokens stays at or
     * below the cap. Returns 0 when the caller is over budget.
     */
    @Modifying
    @Query(value = "update ai_quota set reserved_tokens = reserved_tokens + :tokens, updated_at = :now"
            + " where tenant_id = :tenantId and period_start = :periodStart"
            + " and used_tokens + reserved_tokens + :tokens <= :cap", nativeQuery = true)
    int reserve(
            @Param("tenantId") UUID tenantId,
            @Param("periodStart") LocalDate periodStart,
            @Param("tokens") long tokens,
            @Param("cap") long cap,
            @Param("now") Instant now);

    /** Replaces the reservation with the provider's real token counts. */
    @Modifying
    @Query(value = "update ai_quota set reserved_tokens = greatest(reserved_tokens - :reserved, 0),"
            + " used_tokens = used_tokens + :actual, updated_at = :now"
            + " where tenant_id = :tenantId and period_start = :periodStart", nativeQuery = true)
    int settle(
            @Param("tenantId") UUID tenantId,
            @Param("periodStart") LocalDate periodStart,
            @Param("reserved") long reserved,
            @Param("actual") long actual,
            @Param("now") Instant now);

    /** Releases a reservation when the provider call failed before billing. */
    @Modifying
    @Query(value = "update ai_quota set reserved_tokens = greatest(reserved_tokens - :reserved, 0), updated_at = :now"
            + " where tenant_id = :tenantId and period_start = :periodStart", nativeQuery = true)
    int release(
            @Param("tenantId") UUID tenantId,
            @Param("periodStart") LocalDate periodStart,
            @Param("reserved") long reserved,
            @Param("now") Instant now);
}

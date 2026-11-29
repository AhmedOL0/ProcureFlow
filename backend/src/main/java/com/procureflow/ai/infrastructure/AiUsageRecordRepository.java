package com.procureflow.ai.infrastructure;

import com.procureflow.ai.domain.AiUsageRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence adapter for metered AI calls. Writes only; reads serve the usage endpoint. */
public interface AiUsageRecordRepository extends JpaRepository<AiUsageRecord, UUID> {

    List<AiUsageRecord> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    @Query("select coalesce(sum(u.promptTokens + u.completionTokens), 0) from AiUsageRecord u"
            + " where u.tenantId = :tenantId and u.createdAt >= :since")
    long sumTokensSince(@Param("tenantId") UUID tenantId, @Param("since") Instant since);

    /**
     * One row per feature for the all-time usage view. The previous version
     * loaded every metered call and aggregated in Java, which grows without
     * bound for an active tenant.
     */
    @Query("select u.feature, count(u), coalesce(sum(u.promptTokens), 0),"
            + " coalesce(sum(u.completionTokens), 0) from AiUsageRecord u"
            + " where u.tenantId = :tenantId group by u.feature order by u.feature")
    List<Object[]> aggregateByFeature(@Param("tenantId") UUID tenantId);

    /** Same aggregate, bounded to a half-open month. */
    @Query("select u.feature, count(u), coalesce(sum(u.promptTokens), 0),"
            + " coalesce(sum(u.completionTokens), 0) from AiUsageRecord u"
            + " where u.tenantId = :tenantId and u.createdAt >= :from and u.createdAt < :to"
            + " group by u.feature order by u.feature")
    List<Object[]> aggregateByFeatureBetween(
            @Param("tenantId") UUID tenantId, @Param("from") Instant from, @Param("to") Instant to);
}

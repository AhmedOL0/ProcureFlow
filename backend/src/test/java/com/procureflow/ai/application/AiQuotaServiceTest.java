package com.procureflow.ai.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.ai.domain.AiUsageRecord;
import com.procureflow.ai.infrastructure.AiQuotaRepository;
import com.procureflow.ai.infrastructure.AiUsageRecordRepository;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.shared.web.ApiException;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Quota policy and metering without Spring: the conditional update is the gate. */
class AiQuotaServiceTest {

    private final AiQuotaRepository quotas = mock(AiQuotaRepository.class);
    private final AiUsageRecordRepository usage = mock(AiUsageRecordRepository.class);
    private final TenantProvisioning tenants = mock(TenantProvisioning.class);
    private final AiQuotaService service = new AiQuotaService(quotas, usage, tenants, 1_000_000L);

    @Test
    void estimateUsesPromptBytesOutputBudgetAndOverhead() {
        assertEquals(533, AiQuotaService.estimate("abc", "de", 400));
        assertEquals(528, AiQuotaService.estimate(null, null, 400));
    }

    @Test
    void reserveRejectsWhenTheConditionalUpdateFindsNoRoom() {
        UUID tenantId = UUID.randomUUID();
        when(tenants.requireTenantId("acme")).thenReturn(tenantId);
        when(quotas.reserve(any(), any(), anyLong(), anyLong(), any())).thenReturn(0);

        ApiException blocked =
                assertThrows(ApiException.class, () -> service.reserve("acme", "system", "user", 500));

        assertEquals(429, blocked.getStatus().value());
        assertEquals("AI_QUOTA_EXCEEDED", blocked.getCode());
    }

    @Test
    void recordMetersAndSettlesTheRealTokenCounts() {
        UUID tenantId = UUID.randomUUID();
        LocalDate period = LocalDate.now();
        AiQuotaService.Reservation reservation = new AiQuotaService.Reservation(tenantId, period, 700);
        AiCompletionResult result = new AiCompletionResult("answer", "model", 12, 30);

        service.record(reservation, "copilot", result);

        verify(usage).save(any(AiUsageRecord.class));
        verify(quotas).settle(eq(tenantId), eq(period), eq(700L), eq(42L), any());
    }

    @Test
    void releaseReturnsTheReservedBudget() {
        UUID tenantId = UUID.randomUUID();
        LocalDate period = LocalDate.now();
        AiQuotaService.Reservation reservation = new AiQuotaService.Reservation(tenantId, period, 700);

        service.release(reservation);

        verify(quotas).release(eq(tenantId), eq(period), eq(700L), any());
    }
}

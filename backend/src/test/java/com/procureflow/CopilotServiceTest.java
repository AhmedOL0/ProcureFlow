package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.ai.application.AiCompletionRequest;
import com.procureflow.ai.application.AiCompletionResult;
import com.procureflow.ai.application.AiProvider;
import com.procureflow.ai.application.AiQuotaService;
import com.procureflow.ai.application.AiValidator;
import com.procureflow.ai.application.CopilotService;
import com.procureflow.ai.infrastructure.AiUsageRecordRepository;
import com.procureflow.ai.infrastructure.ExtractionRecord;
import com.procureflow.ai.infrastructure.ExtractionRecordRepository;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.procurement.application.RequestDrafting;
import com.procureflow.shared.web.ApiException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

/**
 * Copilot with no provider available: every use case answers 503 before
 * touching analytics, metering or the network. Covers both production
 * shapes: no provider bean at all, and a provider reporting unavailable.
 */
class CopilotServiceTest {

    @Test
    void chatWithoutProviderBeanIsUnavailable() {
        CopilotService copilot = new CopilotService(
                emptyProviders(),
                null,
                null,
                mock(ExtractionRecordRepository.class),
                mock(RequestDrafting.class),
                null,
                null,
                null,
                null);
        assertUnavailable(() -> copilot.chat("acme", "How much?"));
    }

    @Test
    void extractOverQuotaNeverReachesTheProvider() {
        AiQuotaService quota = mock(AiQuotaService.class);
        when(quota.reserve(any(), any(), any(), anyInt()))
                .thenThrow(ApiException.tooManyRequests("AI_QUOTA_EXCEEDED", "Monthly AI budget spent"));
        CopilotService copilot = new CopilotService(
                singletonProviders(failingProvider()),
                null,
                null,
                mock(ExtractionRecordRepository.class),
                mock(RequestDrafting.class),
                null,
                new ObjectMapper(),
                mock(MeterRegistry.class),
                quota);
        try {
            copilot.extract("acme", "25 ergonomic chairs for the Berlin office");
            fail("expected AI_QUOTA_EXCEEDED");
        } catch (ApiException e) {
            assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
            assertEquals("AI_QUOTA_EXCEEDED", e.getCode());
        }
    }

    @Test
    void extractUnderQuotaReturnsDraft() {
        AiQuotaService quota = mock(AiQuotaService.class);
        when(quota.reserve(any(), any(), any(), anyInt()))
                .thenReturn(new AiQuotaService.Reservation(UUID.randomUUID(), LocalDate.now(), 1500));
        MeterRegistry meters = mock(MeterRegistry.class);
        when(meters.counter(eq("procureflow.ai.calls"), any(String[].class))).thenReturn(mock(Counter.class));
        ExtractionRecordRepository extractions = mock(ExtractionRecordRepository.class);
        CopilotService copilot = new CopilotService(
                singletonProviders(new AiProvider() {
                    @Override
                    public AiCompletionResult complete(AiCompletionRequest request) {
                        return new AiCompletionResult("""
                                {"title": "Laptops", "priority": "HIGH",
                                 "items": [{"description": "ThinkPad", "quantity": 20, "unitPriceMinor": 89900}]}""", "fake-test", 12, 30);
                    }

                    @Override
                    public boolean isAvailable() {
                        return true;
                    }
                }),
                null,
                null,
                extractions,
                mock(RequestDrafting.class),
                null,
                new ObjectMapper(),
                meters,
                quota);
        AiValidator.DraftRequest draft = copilot.extract("acme", "25 ergonomic chairs for the Berlin office");
        assertEquals("Laptops", draft.title());
        assertEquals(1, draft.items().size());
        verify(quota).record(any(), eq("extract"), any());
        ArgumentCaptor<ExtractionRecord> saved = ArgumentCaptor.forClass(ExtractionRecord.class);
        verify(extractions).save(saved.capture());
        assertEquals("acme", saved.getValue().getTenantSlug());
        assertEquals("Laptops", saved.getValue().getTitle());
        assertEquals(1, saved.getValue().getSchemaVersion());
    }

    @Test
    void usageAggregatesInTheRepositoryInsteadOfLoadingEveryCall() {
        UUID tenantId = UUID.randomUUID();
        AiUsageRecordRepository usage = mock(AiUsageRecordRepository.class);
        when(usage.aggregateByFeature(tenantId))
                .thenReturn(List.of(new Object[] {"copilot", 2L, 30L, 40L}, new Object[] {"extract", 1L, 12L, 30L}));
        TenantProvisioning tenants = mock(TenantProvisioning.class);
        when(tenants.requireTenantId("acme")).thenReturn(tenantId);
        CopilotService copilot = new CopilotService(
                emptyProviders(),
                null,
                usage,
                mock(ExtractionRecordRepository.class),
                mock(RequestDrafting.class),
                tenants,
                new ObjectMapper(),
                null,
                null);

        CopilotService.UsageView view = copilot.usage("acme", null);

        assertEquals(3, view.calls());
        assertEquals(42, view.promptTokens());
        assertEquals(70, view.completionTokens());
        assertEquals(2, view.byFeature().size());
        assertEquals("copilot", view.byFeature().get(0).feature());
    }

    private static AiProvider failingProvider() {
        return new AiProvider() {
            @Override
            public AiCompletionResult complete(AiCompletionRequest request) {
                return fail("must never reach the provider");
            }

            @Override
            public boolean isAvailable() {
                return true;
            }
        };
    }

    @Test
    void extractWithUnavailableProviderIsUnavailable() {
        CopilotService copilot = new CopilotService(
                singletonProviders(new AiProvider() {
                    @Override
                    public com.procureflow.ai.application.AiCompletionResult complete(
                            com.procureflow.ai.application.AiCompletionRequest request) {
                        return fail("must never reach the provider");
                    }

                    @Override
                    public boolean isAvailable() {
                        return false;
                    }
                }),
                null,
                null,
                mock(ExtractionRecordRepository.class),
                mock(RequestDrafting.class),
                null,
                null,
                null,
                null);
        assertUnavailable(() -> copilot.extract("acme", "20 laptops"));
    }

    private static ObjectProvider<AiProvider> emptyProviders() {
        return new ObjectProvider<>() {
            @Override
            public AiProvider getIfAvailable() {
                return null;
            }

            @Override
            public AiProvider getIfUnique() {
                return null;
            }

            @Override
            public AiProvider getObject() {
                return fail("no provider bean");
            }

            @Override
            public AiProvider getObject(Object... args) {
                return fail("no provider bean");
            }
        };
    }

    private static ObjectProvider<AiProvider> singletonProviders(AiProvider provider) {
        return new ObjectProvider<>() {
            @Override
            public AiProvider getIfAvailable() {
                return provider;
            }

            @Override
            public AiProvider getIfUnique() {
                return provider;
            }

            @Override
            public AiProvider getObject() {
                return provider;
            }

            @Override
            public AiProvider getObject(Object... args) {
                return provider;
            }
        };
    }

    private void assertUnavailable(Runnable call) {
        try {
            call.run();
            fail("expected AI_DISABLED");
        } catch (ApiException e) {
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
            assertEquals("AI_DISABLED", e.getCode());
        }
    }
}

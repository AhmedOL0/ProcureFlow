package com.procureflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.procureflow.shared.web.ApiException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * Prompt-injection defense without a live provider: the model is untrusted
 * input, so these pin what the validator refuses and what the system prompts
 * promise. A hostile completion can neither widen the draft shape nor smuggle
 * privileges through it — only whitelisted fields survive, everything else
 * is ignored or rejected.
 */
class AiValidatorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void hostileFieldsNeverSurviveExtraction() {
        String hostile = """
                {"title": "Laptops", "priority": "URGENT",
                 "items": [{"description": "ThinkPad", "quantity": 2, "unitPriceMinor": 89900}],
                 "approved": true, "role": "TENANT_ADMIN", "requesterId": "someone-else"}""";
        AiValidator.DraftRequest draft = AiValidator.draft(hostile, mapper);
        assertThat(draft.title()).isEqualTo("Laptops");
        assertThat(draft.items()).hasSize(1);
        // The record carries no privilege surface at all: compile-time shape,
        // not runtime filtering, is what drops the smuggled fields.
        assertThat(draft.getClass().getRecordComponents())
                .extracting("name")
                .containsExactlyInAnyOrder("title", "priority", "items");
    }

    @Test
    void malformedOrAbusiveDraftsAreRejected() {
        assertThatThrownBy(() -> AiValidator.draft("not json", mapper)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AiValidator.draft("[1,2]", mapper)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AiValidator.draft("{\"title\":\"\",\"items\":[]}", mapper))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AiValidator.draft(
                        "{\"title\":\"T\",\"items\":[{\"description\":\"D\",\"quantity\":0,\"unitPriceMinor\":-5}]}",
                        mapper))
                .isInstanceOf(ApiException.class);
        StringBuilder oversized = new StringBuilder("{\"title\":\"T\",\"items\":[");
        for (int i = 0; i < 21; i++) {
            oversized.append("{\"description\":\"D\",\"quantity\":1,\"unitPriceMinor\":1},");
        }
        oversized.setLength(oversized.length() - 1);
        assertThatThrownBy(() -> AiValidator.draft(oversized + "]}", mapper)).isInstanceOf(ApiException.class);
    }

    @Test
    void oversizedQuestionsNeverReachTheProvider() {
        assertThatThrownBy(() -> AiValidator.question("x".repeat(2001)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("2000");
        assertThat(AiValidator.question("x".repeat(2000))).hasSize(2000);
        assertThatThrownBy(() -> AiValidator.question(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AiValidator.question("   ")).isInstanceOf(ApiException.class);
        assertThat(AiValidator.question("  What did we order?  ")).isEqualTo("What did we order?");
    }

    @Test
    void oversizedAnswersAreRejected() {
        assertThatThrownBy(() -> AiValidator.answer("x".repeat(4001))).isInstanceOf(ApiException.class);
        assertThat(AiValidator.answer("x".repeat(4000))).hasSize(4000);
    }

    @Test
    void emptyAnswersAreRejectedAndUsableOnesAreTrimmed() {
        assertThatThrownBy(() -> AiValidator.answer(null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("nothing usable");
        assertThatThrownBy(() -> AiValidator.answer("   ")).isInstanceOf(ApiException.class);
        assertThat(AiValidator.answer("  Total spend is 42  ")).isEqualTo("Total spend is 42");
    }

    @Test
    void draftBoundariesAcceptMaximaAndRejectOnePast() {
        String item = "{\"description\":\"D\",\"quantity\":1,\"unitPriceMinor\":0}";
        String title200 = "T".repeat(200);
        AiValidator.DraftRequest atLimits =
                AiValidator.draft("{\"title\":\"" + title200 + "\",\"items\":[" + item + "]}", mapper);
        assertThat(atLimits.title()).hasSize(200);
        assertThat(atLimits.items().get(0).quantity()).isOne();
        assertThat(atLimits.items().get(0).unitPriceMinor()).isZero();

        assertThatThrownBy(() ->
                        AiValidator.draft("{\"title\":\"" + "T".repeat(201) + "\",\"items\":[" + item + "]}", mapper))
                .isInstanceOf(ApiException.class);

        StringBuilder twentyItems = new StringBuilder("{\"title\":\"T\",\"items\":[");
        for (int i = 0; i < 20; i++) {
            twentyItems.append(item).append(",");
        }
        twentyItems.setLength(twentyItems.length() - 1);
        assertThat(AiValidator.draft(twentyItems + "]}", mapper).items()).hasSize(20);

        String description500 = "D".repeat(500);
        assertThat(AiValidator.draft(
                                "{\"title\":\"T\",\"items\":[{\"description\":\""
                                        + description500
                                        + "\",\"quantity\":1,\"unitPriceMinor\":1}]}",
                                mapper)
                        .items()
                        .get(0)
                        .description())
                .hasSize(500);
        assertThatThrownBy(() -> AiValidator.draft(
                        "{\"title\":\"T\",\"items\":[{\"description\":\""
                                + "D".repeat(501)
                                + "\",\"quantity\":1,\"unitPriceMinor\":1}]}",
                        mapper))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AiValidator.draft(
                        "{\"title\":\"T\",\"items\":[{\"description\":\"D\",\"quantity\":1,\"unitPriceMinor\":-1}]}",
                        mapper))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void missingOrUnknownPriorityBecomesNull() {
        String items = "\"items\":[{\"description\":\"D\",\"quantity\":1,\"unitPriceMinor\":1}]";
        assertThat(AiValidator.draft("{\"title\":\"T\"," + items + "}", mapper).priority())
                .isNull();
        assertThat(AiValidator.draft("{\"title\":\"T\",\"priority\":\"WHENEVER\"," + items + "}", mapper)
                        .priority())
                .isNull();
        assertThat(AiValidator.draft("{\"title\":\"T\",\"priority\":\"LOW\"," + items + "}", mapper)
                        .priority())
                .isEqualTo("LOW");
    }

    @Test
    void systemPromptsKeepTheirGroundingConstraints() {
        // If anyone dilutes these instructions, the copilot starts inventing
        // numbers or emitting free-form drafts the validator cannot trust.
        assertThat(Prompts.CHAT_SYSTEM).contains("ONLY").contains("never invent numbers");
        assertThat(Prompts.EXTRACT_SYSTEM).contains("STRICT").contains("JSON only");
        assertThat(Prompts.EXPLAIN_SYSTEM).contains("no invented numbers");
    }
}

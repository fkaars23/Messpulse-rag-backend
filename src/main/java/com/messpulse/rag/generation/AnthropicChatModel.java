package com.messpulse.rag.generation;

import java.util.Locale;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;

/**
 * Claude via the official Anthropic Java SDK.
 *
 * <p>One non-streaming Messages API call per question: the fixed system prompt carries the
 * grounding rules, the user turn carries the retrieved documents and the question. Thinking is
 * left at the model default (adaptive on Claude Opus 5) and the {@code effort} setting controls
 * how much of it happens. The client reads {@code ANTHROPIC_API_KEY} from the environment.
 */
public final class AnthropicChatModel implements ChatModel {

    private final AnthropicClient client;
    private final String model;
    private final long maxTokens;
    private final OutputConfig.Effort effort;

    public AnthropicChatModel(AnthropicClient client, String model, long maxTokens, String effort) {
        this.client = client;
        this.model = model;
        this.maxTokens = maxTokens;
        this.effort = parseEffort(effort);
    }

    static OutputConfig.Effort parseEffort(String value) {
        String normalised = value == null ? "medium" : value.strip().toLowerCase(Locale.ROOT);
        return switch (normalised) {
            case "low" -> OutputConfig.Effort.LOW;
            case "medium" -> OutputConfig.Effort.MEDIUM;
            case "high" -> OutputConfig.Effort.HIGH;
            case "xhigh" -> OutputConfig.Effort.XHIGH;
            case "max" -> OutputConfig.Effort.MAX;
            default -> throw new IllegalArgumentException(
                    "rag.chat.effort must be one of low, medium, high, xhigh, max; got '" + value + "'");
        };
    }

    @Override
    public ChatResponse generate(String systemPrompt, String userPrompt) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .system(systemPrompt)
                .addUserMessage(userPrompt)
                .outputConfig(OutputConfig.builder().effort(effort).build())
                .build();

        Message message;
        try {
            message = client.messages().create(params);
        } catch (RateLimitException e) {
            throw new GenerationException("Claude API rate limit reached; retry shortly", e);
        } catch (AnthropicServiceException e) {
            throw new GenerationException("Claude API returned HTTP " + e.statusCode() + ": " + e.getMessage(), e);
        } catch (AnthropicIoException e) {
            throw new GenerationException("Could not reach the Claude API", e);
        } catch (AnthropicException e) {
            throw new GenerationException("Claude API call failed: " + e.getMessage(), e);
        }

        StopReason stopReason = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stopReason)) {
            String explanation = message.stopDetails()
                    .flatMap(details -> details.explanation())
                    .map(text -> ": " + text)
                    .orElse("");
            throw new GenerationException("Claude declined to answer this question" + explanation);
        }

        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
        if (text.isBlank()) {
            throw new GenerationException("Claude returned no text (stop reason: " + stopReason + ")");
        }
        return new ChatResponse(text, message.model().asString(), message.usage().inputTokens(),
                message.usage().outputTokens(), String.valueOf(stopReason));
    }

    @Override
    public String name() {
        return model;
    }
}

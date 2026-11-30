package com.messpulse.rag.generation;

/**
 * Placeholder used when no LLM is configured. It never calls a network and simply reflects the
 * grounded prompt back, which is enough to check that ingestion and retrieval behave before an
 * API key is involved.
 */
public final class StubChatModel implements ChatModel {

    @Override
    public ChatResponse generate(String systemPrompt, String userPrompt) {
        String text = "No LLM is configured (rag.chat.provider=stub), so here is the grounded prompt "
                + "that would have been sent to the model:\n\n" + userPrompt;
        return new ChatResponse(text, name(), 0, 0, "stub");
    }

    @Override
    public String name() {
        return "stub";
    }
}

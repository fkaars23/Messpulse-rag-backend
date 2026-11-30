package com.messpulse.rag.generation;

/** Online pipeline step 4: the LLM that writes the final answer from the grounded prompt. */
public interface ChatModel {

    ChatResponse generate(String systemPrompt, String userPrompt);

    /** Identifier reported in API responses, e.g. {@code claude-opus-5}. */
    String name();
}

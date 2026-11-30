package com.messpulse.rag.generation;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.messpulse.rag.domain.ScoredChunk;
import com.messpulse.rag.retrieval.Retriever;

/**
 * The online pipeline end to end: retrieve, build the grounded prompt, generate.
 *
 * <p>When retrieval comes back empty the LLM is skipped entirely: there is nothing to ground an
 * answer in, so calling the model would only invite a confident guess and cost tokens.
 */
@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final Retriever retriever;
    private final PromptBuilder promptBuilder;
    private final ChatModel chatModel;

    public RagService(Retriever retriever, PromptBuilder promptBuilder, ChatModel chatModel) {
        this.retriever = retriever;
        this.promptBuilder = promptBuilder;
        this.chatModel = chatModel;
    }

    public RagAnswer ask(String question, Integer topK) {
        int k = topK == null ? retriever.defaultTopK() : topK;
        List<ScoredChunk> hits = retriever.retrieve(question, k);
        if (hits.isEmpty()) {
            log.info("No chunks retrieved for question; skipping generation");
            return RagAnswer.withoutContext(question);
        }

        String userPrompt = promptBuilder.buildUserPrompt(question, hits);
        ChatResponse response = chatModel.generate(PromptBuilder.SYSTEM_PROMPT, userPrompt);
        log.info("Answered with {} chunks via {} ({} in / {} out tokens, stop={})", hits.size(), response.model(),
                response.inputTokens(), response.outputTokens(), response.stopReason());
        return new RagAnswer(question, response.text(), hits, response.model(), true, response.inputTokens(),
                response.outputTokens());
    }

    /** Retrieval only, for inspecting what the LLM would see. */
    public List<ScoredChunk> search(String question, Integer topK) {
        return retriever.retrieve(question, topK == null ? retriever.defaultTopK() : topK);
    }
}

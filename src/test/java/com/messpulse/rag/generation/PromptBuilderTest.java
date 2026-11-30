package com.messpulse.rag.generation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.ScoredChunk;

class PromptBuilderTest {

    private final PromptBuilder builder = new PromptBuilder();

    @Test
    void numbersDocumentsAndAppendsQuestion() {
        List<ScoredChunk> hits = List.of(
                new ScoredChunk(new Chunk("a:0", "a", "timings.pdf", 0, "Dinner is at 7:30 PM.", null), 0.9),
                new ScoredChunk(new Chunk("b:3", "b", "rules \"v2\".docx", 3, "No outside food.", null), 0.4));

        String prompt = builder.buildUserPrompt("  When is dinner?  ", hits);

        assertThat(prompt)
                .startsWith("<documents>")
                .contains("<document index=\"1\" source=\"timings.pdf\" chunk=\"0\">\nDinner is at 7:30 PM.\n</document>")
                .contains("<document index=\"2\" source=\"rules &quot;v2&quot;.docx\" chunk=\"3\">\nNo outside food.\n</document>")
                .endsWith("</documents>\n\nQuestion: When is dinner?");
    }

    @Test
    void systemPromptDemandsGroundingAndCitations() {
        assertThat(PromptBuilder.SYSTEM_PROMPT).contains("only those documents").contains("[2]");
    }
}

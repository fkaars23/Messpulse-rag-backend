package com.messpulse.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class RecursiveTextChunkerTest {

    @Test
    void blankTextProducesNoChunks() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(500, 50);
        assertThat(chunker.chunk("")).isEmpty();
        assertThat(chunker.chunk("   \n\n  ")).isEmpty();
        assertThat(chunker.chunk(null)).isEmpty();
    }

    @Test
    void shortTextIsOneChunk() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(500, 50);
        assertThat(chunker.chunk("Dinner is served from 7:30 PM.")).containsExactly("Dinner is served from 7:30 PM.");
    }

    @Test
    void noChunkExceedsTheConfiguredSize() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(120, 20);
        String text = IntStream.rangeClosed(1, 40)
                .mapToObj(i -> "Paragraph " + i + " talks about the weekday menu and the rating trend. It has two sentences.")
                .collect(Collectors.joining("\n\n"));

        List<String> chunks = chunker.chunk(text);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.length()).isLessThanOrEqualTo(120));
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk).isNotBlank());
    }

    @Test
    void everyWordSurvivesChunking() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(60, 10);
        String text = IntStream.rangeClosed(1, 80).mapToObj(i -> "word" + i).collect(Collectors.joining(" "));

        String joined = String.join(" ", chunker.chunk(text));

        for (int i = 1; i <= 80; i++) {
            assertThat(joined).contains("word" + i);
        }
    }

    @Test
    void consecutiveChunksOverlap() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(60, 20);
        String text = IntStream.rangeClosed(1, 80).mapToObj(i -> "word" + i).collect(Collectors.joining(" "));

        List<String> chunks = chunker.chunk(text);

        assertThat(chunks.size()).isGreaterThan(3);
        for (int i = 0; i + 1 < chunks.size(); i++) {
            String firstWordOfNext = chunks.get(i + 1).split(" ")[0];
            assertThat(chunks.get(i)).as("chunk %d should share its tail with chunk %d", i, i + 1)
                    .contains(firstWordOfNext);
        }
    }

    @Test
    void prefersParagraphBoundaries() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(80, 0);
        String text = "First paragraph about breakfast.\n\nSecond paragraph about lunch.\n\nThird paragraph about dinner.";

        List<String> chunks = chunker.chunk(text);

        assertThat(chunks).containsExactly(
                "First paragraph about breakfast.\n\nSecond paragraph about lunch.",
                "Third paragraph about dinner.");
    }

    @Test
    void fallsBackToCharactersForUnbrokenText() {
        RecursiveTextChunker chunker = new RecursiveTextChunker(10, 0);

        List<String> chunks = chunker.chunk("abcdefghijklmnopqrstuvwxyz");

        assertThat(chunks).containsExactly("abcdefghij", "klmnopqrst", "uvwxyz");
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new RecursiveTextChunker(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecursiveTextChunker(100, 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecursiveTextChunker(100, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}

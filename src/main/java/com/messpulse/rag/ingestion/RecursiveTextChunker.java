package com.messpulse.rag.ingestion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Splits text along natural boundaries, preferring the coarsest one that fits.
 *
 * <p>The separators are tried in order: paragraph breaks, line breaks, sentence ends, spaces,
 * and finally individual characters. Pieces are then greedily packed into chunks of at most
 * {@code chunkSize} characters. When a chunk is closed, its tail (up to {@code overlap}
 * characters, always on a piece boundary) is carried into the next chunk so that a sentence
 * that straddles a boundary is still retrievable in one piece.
 *
 * <p>Separators are kept at the end of the piece they terminate, so joining pieces back
 * together reproduces the original text exactly.
 */
public final class RecursiveTextChunker implements TextChunker {

    private static final List<String> SEPARATORS = List.of("\n\n", "\n", ". ", " ", "");

    private final int chunkSize;
    private final int overlap;

    public RecursiveTextChunker(int chunkSize, int overlap) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive, got " + chunkSize);
        }
        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("overlap must be in [0, chunkSize), got " + overlap);
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public int chunkSize() {
        return chunkSize;
    }

    public int overlap() {
        return overlap;
    }

    @Override
    public List<String> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> chunks = new ArrayList<>();
        split(text.replace("\r\n", "\n").replace('\r', '\n').strip(), 0, chunks);
        return chunks;
    }

    private void split(String text, int firstSeparator, List<String> out) {
        int level = SEPARATORS.size() - 1;
        for (int i = firstSeparator; i < SEPARATORS.size(); i++) {
            if (SEPARATORS.get(i).isEmpty() || text.contains(SEPARATORS.get(i))) {
                level = i;
                break;
            }
        }
        List<String> pending = new ArrayList<>();
        for (String piece : splitKeepingSeparator(text, SEPARATORS.get(level))) {
            if (piece.isBlank()) {
                continue;
            }
            if (piece.length() <= chunkSize) {
                pending.add(piece);
            } else {
                // Flush what fits, then break the oversized piece with the next finer separator.
                merge(pending, out);
                pending.clear();
                split(piece, level + 1, out);
            }
        }
        merge(pending, out);
    }

    private static List<String> splitKeepingSeparator(String text, String separator) {
        if (separator.isEmpty()) {
            List<String> chars = new ArrayList<>(text.length());
            text.codePoints().forEach(cp -> chars.add(new String(Character.toChars(cp))));
            return chars;
        }
        // Positive lookbehind splits *after* the separator, so each piece keeps its own terminator.
        return List.of(text.split("(?<=" + Pattern.quote(separator) + ")"));
    }

    /** Packs pieces into chunks of at most {@code chunkSize}, carrying an overlap window forward. */
    private void merge(List<String> pieces, List<String> out) {
        Deque<String> window = new ArrayDeque<>();
        int total = 0;
        for (String piece : pieces) {
            if (!window.isEmpty() && total + piece.length() > chunkSize) {
                emit(window, out);
                // Shrink from the front until the tail fits the overlap budget and leaves room for the piece.
                while (!window.isEmpty() && (total > overlap || total + piece.length() > chunkSize)) {
                    total -= window.pollFirst().length();
                }
            }
            window.addLast(piece);
            total += piece.length();
        }
        if (!window.isEmpty()) {
            emit(window, out);
        }
    }

    private static void emit(Deque<String> window, List<String> out) {
        String chunk = String.join("", window).strip();
        if (!chunk.isEmpty()) {
            out.add(chunk);
        }
    }
}

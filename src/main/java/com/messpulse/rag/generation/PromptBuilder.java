package com.messpulse.rag.generation;

import java.util.List;

import org.springframework.stereotype.Component;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.ScoredChunk;

/**
 * Online pipeline step 3: assembles the grounded prompt.
 *
 * <p>The system prompt is fixed text (so it can be cached by the provider) and carries the
 * rules: answer only from the supplied passages, cite them by number, admit when they do not
 * cover the question. The user prompt wraps each retrieved chunk in a numbered
 * {@code <document>} block followed by the question.
 */
@Component
public class PromptBuilder {

    public static final String SYSTEM_PROMPT = """
            You are the MessPulse assistant, answering questions for students and staff of a campus dining mess.

            You will receive a set of numbered documents retrieved from the mess's own records \
            (menus, rules, notices, FAQs) followed by a question. Answer using only those documents.

            Rules:
            - Every factual claim must come from the documents. Cite the supporting document inline \
            with its number in square brackets, e.g. "Dinner starts at 7:30 PM [2]."
            - If the documents do not contain enough information to answer, say so plainly and \
            tell the user what is missing. Never guess or use outside knowledge.
            - Prefer the most specific passage when documents overlap; if they conflict, point out the conflict.
            - Be concise and direct. Use plain sentences, or a short list when the answer has several parts.
            """;

    public String buildUserPrompt(String question, List<ScoredChunk> hits) {
        StringBuilder sb = new StringBuilder("<documents>\n");
        for (int i = 0; i < hits.size(); i++) {
            Chunk chunk = hits.get(i).chunk();
            sb.append("<document index=\"").append(i + 1)
                    .append("\" source=\"").append(escapeAttribute(chunk.documentName()))
                    .append("\" chunk=\"").append(chunk.index()).append("\">\n")
                    .append(chunk.text().strip())
                    .append("\n</document>\n");
        }
        sb.append("</documents>\n\nQuestion: ").append(question.strip());
        return sb.toString();
    }

    private static String escapeAttribute(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }
}

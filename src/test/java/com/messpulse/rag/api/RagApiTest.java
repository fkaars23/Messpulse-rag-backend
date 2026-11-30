package com.messpulse.rag.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.generation.ChatModel;
import com.messpulse.rag.generation.ChatResponse;
import com.messpulse.rag.store.VectorStore;

/**
 * Drives both pipelines through the HTTP API with the offline components (hashing embeddings,
 * in-memory store) and a recording chat model, so no network or API key is needed.
 */
@SpringBootTest(properties = {
        "rag.embedding.provider=hashing",
        "rag.embedding.dimensions=512",
        "rag.vector-store.type=memory",
        "rag.chat.provider=stub",
        // 100 chars splits the three-sentence timings text into two chunks at a sentence boundary
        "rag.chunking.size=100",
        "rag.chunking.overlap=20" })
@AutoConfigureMockMvc
@Import(RagApiTest.RecordingChatModelConfig.class)
class RagApiTest {

    private static final String TIMINGS = "Breakfast is served from 7:30 AM to 9:30 AM. "
            + "Lunch runs from 12:30 PM to 2:30 PM. "
            + "Dinner is served from 7:30 PM to 9:30 PM in the hostel mess.";
    private static final String LAUNDRY = "The laundry room accepts clothes on Tuesday and Friday mornings. "
            + "Each student may hand in one bag per visit.";

    @TestConfiguration
    static class RecordingChatModelConfig {
        @Bean
        @Primary
        RecordingChatModel recordingChatModel() {
            return new RecordingChatModel();
        }
    }

    static class RecordingChatModel implements ChatModel {
        final List<String> userPrompts = new ArrayList<>();

        @Override
        public ChatResponse generate(String systemPrompt, String userPrompt) {
            userPrompts.add(userPrompt);
            return new ChatResponse("Dinner is served from 7:30 PM to 9:30 PM [1].", "recording", 120, 15, "end_turn");
        }

        @Override
        public String name() {
            return "recording";
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    VectorStore vectorStore;
    @Autowired
    RecordingChatModel chatModel;

    @BeforeEach
    void resetStore() {
        for (DocumentSummary doc : vectorStore.listDocuments()) {
            vectorStore.deleteDocument(doc.id());
        }
        chatModel.userPrompts.clear();
    }

    @Test
    void ingestThenAnswerWithCitedSources() throws Exception {
        ingestText("mess-timings", TIMINGS);
        ingestText("laundry", LAUNDRY);

        mvc.perform(post("/api/query").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"When is dinner served in the mess?\",\"topK\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andExpect(jsonPath("$.model").value("recording"))
                .andExpect(jsonPath("$.answer", containsString("[1]")))
                .andExpect(jsonPath("$.sources", hasSize(2)))
                .andExpect(jsonPath("$.sources[0].index").value(1))
                .andExpect(jsonPath("$.sources[0].documentName").value("mess-timings"))
                .andExpect(jsonPath("$.sources[0].text", containsString("Dinner is served")))
                .andExpect(jsonPath("$.usage.inputTokens").value(120));

        assertThat(chatModel.userPrompts).hasSize(1);
        assertThat(chatModel.userPrompts.get(0))
                .contains("<document index=\"1\" source=\"mess-timings\"")
                .contains("Dinner is served from 7:30 PM")
                .endsWith("Question: When is dinner served in the mess?");
    }

    @Test
    void searchExposesRetrievalWithoutCallingTheModel() throws Exception {
        ingestText("mess-timings", TIMINGS);
        ingestText("laundry", LAUNDRY);

        mvc.perform(get("/api/search").param("q", "laundry bag").param("k", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].documentName").value("laundry"));

        assertThat(chatModel.userPrompts).isEmpty();
    }

    @Test
    void skipsTheModelWhenNothingIsIngested() throws Exception {
        mvc.perform(post("/api/query").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"When is dinner served?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(false))
                .andExpect(jsonPath("$.sources", hasSize(0)))
                .andExpect(jsonPath("$.answer", containsString("could not find anything")));

        assertThat(chatModel.userPrompts).isEmpty();
    }

    @Test
    void uploadsFilesThroughTheParser() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "rules.html", "text/html",
                "<html><body><h1>Mess rules</h1><p>Outside food is not allowed inside the mess.</p></body></html>"
                        .getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/documents").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("rules.html"))
                .andExpect(jsonPath("$.contentType", containsString("text/html")))
                .andExpect(jsonPath("$.chunkCount").value(1))
                .andExpect(jsonPath("$.replaced").value(false));

        mvc.perform(get("/api/search").param("q", "outside food allowed"))
                .andExpect(jsonPath("$[0].text", containsString("Outside food is not allowed")))
                .andExpect(jsonPath("$[0].text", org.hamcrest.Matchers.not(containsString("<p>"))));
    }

    @Test
    void reingestingIdenticalTextReplacesInsteadOfDuplicating() throws Exception {
        String first = ingestText("timings-v1", TIMINGS);
        mvc.perform(post("/api/documents/text").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Body("timings-v2", TIMINGS))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentId").value(first))
                .andExpect(jsonPath("$.replaced").value(true));

        mvc.perform(get("/api/documents"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("timings-v2"));
    }

    @Test
    void listsAndDeletesDocuments() throws Exception {
        String id = ingestText("mess-timings", TIMINGS);

        mvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].chunkCount").value(2));

        mvc.perform(delete("/api/documents/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/documents/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/documents")).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void validatesRequests() throws Exception {
        mvc.perform(post("/api/query").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details[0]", containsString("question")));

        mvc.perform(post("/api/query").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"hi\",\"topK\":50}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/documents/text").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"text\":\"\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("file is empty"));
    }

    record Body(String name, String text) {
    }

    private String ingestText(String name, String text) throws Exception {
        String response = mvc.perform(post("/api/documents/text").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new Body(name, text))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(response);
        assertThat(node.get("chunkCount").asInt()).isGreaterThan(0);
        return node.get("documentId").asText();
    }
}

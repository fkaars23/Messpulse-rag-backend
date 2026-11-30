package com.messpulse.rag.api;

import java.util.List;
import java.util.stream.IntStream;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.messpulse.rag.api.dto.QueryRequest;
import com.messpulse.rag.api.dto.QueryResponse;
import com.messpulse.rag.api.dto.SourceDto;
import com.messpulse.rag.domain.ScoredChunk;
import com.messpulse.rag.generation.RagService;

import jakarta.validation.Valid;

/** Retrieval and generation endpoints. */
@RestController
@RequestMapping("/api")
public class QueryController {

    private final RagService ragService;

    public QueryController(RagService ragService) {
        this.ragService = ragService;
    }

    /** Full RAG: retrieve the closest chunks, then let the LLM answer from them with citations. */
    @PostMapping("/query")
    public QueryResponse query(@Valid @RequestBody QueryRequest request) {
        return QueryResponse.from(ragService.ask(request.question().strip(), request.topK()));
    }

    /** Retrieval only. Handy for checking what the model would be shown for a question. */
    @GetMapping("/search")
    public List<SourceDto> search(@RequestParam("q") String question,
            @RequestParam(value = "k", required = false) Integer topK) {
        List<ScoredChunk> hits = ragService.search(question, topK);
        return IntStream.range(0, hits.size()).mapToObj(i -> SourceDto.from(i + 1, hits.get(i))).toList();
    }
}

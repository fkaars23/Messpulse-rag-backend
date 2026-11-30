package com.messpulse.rag.api;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.messpulse.rag.api.dto.IngestResponse;
import com.messpulse.rag.api.dto.TextIngestRequest;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.ingestion.IngestionService;
import com.messpulse.rag.store.VectorStore;

import jakarta.validation.Valid;

/** Ingestion pipeline endpoints: upload, list and remove documents. */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final IngestionService ingestionService;
    private final VectorStore vectorStore;

    public DocumentController(IngestionService ingestionService, VectorStore vectorStore) {
        this.ingestionService = ingestionService;
        this.vectorStore = vectorStore;
    }

    /** Multipart upload of any file Tika can read: PDF, DOCX, PPTX, HTML, Markdown, TXT, ... */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IngestResponse> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("file is empty");
        }
        String name = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "upload" : file.getOriginalFilename();
        var result = ingestionService.ingestFile(name, file.getInputStream());
        return ResponseEntity.status(HttpStatus.CREATED).body(IngestResponse.from(result));
    }

    /** Plain text that is already clean (notices, FAQ entries, database rows rendered as text). */
    @PostMapping(path = "/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<IngestResponse> ingestText(@Valid @RequestBody TextIngestRequest request) {
        var result = ingestionService.ingestText(request.name().strip(), request.text());
        return ResponseEntity.status(HttpStatus.CREATED).body(IngestResponse.from(result));
    }

    @GetMapping
    public List<DocumentSummary> list() {
        return vectorStore.listDocuments();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        return vectorStore.deleteDocument(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }
}

package com.messpulse.rag.ingestion;

import java.util.List;

/** Ingestion step 2: splits a document's text into pieces small enough to embed and retrieve precisely. */
public interface TextChunker {

    List<String> chunk(String text);
}

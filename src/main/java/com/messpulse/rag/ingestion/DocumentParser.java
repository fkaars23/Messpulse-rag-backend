package com.messpulse.rag.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Pattern;

import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/**
 * Ingestion step 1: document parsing.
 *
 * <p>Apache Tika sniffs the file type from its bytes (and file name), picks the matching parser
 * (PDFBox for PDF, POI for Word/Excel, an HTML parser for web pages, ...) and hands back the
 * body text with all formatting stripped. We then normalise whitespace so the chunker sees
 * consistent paragraph breaks regardless of the source format.
 */
@Component
public class DocumentParser {

    // \h is any horizontal whitespace (space, tab, NBSP, ...); \x0B and \f cover vertical tab and form feed
    private static final Pattern HORIZONTAL_WHITESPACE = Pattern.compile("[\\h\\x0B\\f]+");
    private static final Pattern SPACE_AROUND_NEWLINE = Pattern.compile(" *\\n *");
    private static final Pattern EXCESS_NEWLINES = Pattern.compile("\\n{3,}");

    private final Parser parser = new AutoDetectParser();

    /**
     * @param in       raw bytes; closed when this method returns
     * @param fileName original file name, used as a hint for type detection (may be null)
     */
    public ParsedDocument parse(InputStream in, String fileName) {
        Metadata metadata = new Metadata();
        if (fileName != null && !fileName.isBlank()) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
        }
        // -1 lifts the default 100k character cap so large PDFs are not truncated.
        BodyContentHandler handler = new BodyContentHandler(-1);
        try (in) {
            parser.parse(in, handler, metadata, new ParseContext());
        } catch (IOException | SAXException | TikaException e) {
            throw new DocumentParseException("Could not extract text from " + fileName, e);
        } catch (RuntimeException e) {
            // Tika wraps some parser failures (encrypted PDFs, zip bombs) in unchecked exceptions
            throw new DocumentParseException("Could not extract text from " + fileName + ": " + e.getMessage(), e);
        }

        String text = normalise(handler.toString());
        if (text.isEmpty()) {
            throw new DocumentParseException("No text could be extracted from " + fileName
                    + " (scanned image without OCR, empty file, or unsupported format)");
        }
        return new ParsedDocument(text, metadata.get(HttpHeaders.CONTENT_TYPE), metadata.get(TikaCoreProperties.TITLE));
    }

    /** Collapses runs of spaces and blank lines so paragraph boundaries are exactly one empty line. */
    public static String normalise(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\r\n", "\n").replace('\r', '\n');
        text = HORIZONTAL_WHITESPACE.matcher(text).replaceAll(" ");
        text = SPACE_AROUND_NEWLINE.matcher(text).replaceAll("\n");
        text = EXCESS_NEWLINES.matcher(text).replaceAll("\n\n");
        return text.strip();
    }
}

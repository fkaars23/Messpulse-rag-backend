package com.messpulse.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

class DocumentParserTest {

    private final DocumentParser parser = new DocumentParser();

    @Test
    void parsesPlainText() {
        ParsedDocument doc = parser.parse(bytes("Breakfast is served from 7:30 AM.\r\n\r\n\r\nLunch at 12:30 PM."),
                "timings.txt");

        assertThat(doc.text()).isEqualTo("Breakfast is served from 7:30 AM.\n\nLunch at 12:30 PM.");
        assertThat(doc.contentType()).startsWith("text/plain");
    }

    @Test
    void stripsHtmlMarkup() {
        String html = "<html><head><title>Mess rules</title><style>p{color:red}</style></head>"
                + "<body><h1>Rules</h1><p>Outside food is <b>not</b> allowed.</p><script>alert(1)</script></body></html>";

        ParsedDocument doc = parser.parse(bytes(html), "rules.html");

        assertThat(doc.text()).contains("Rules").contains("Outside food is not allowed.");
        assertThat(doc.text()).doesNotContain("<p>").doesNotContain("alert(1)").doesNotContain("color:red");
        assertThat(doc.title()).isEqualTo("Mess rules");
    }

    @Test
    void extractsTextFromPdf() throws IOException {
        ParsedDocument doc = parser.parse(new ByteArrayInputStream(pdf("Dinner is served from 7:30 PM to 9:30 PM.")),
                "menu.pdf");

        assertThat(doc.contentType()).isEqualTo("application/pdf");
        assertThat(doc.text()).contains("Dinner is served from 7:30 PM to 9:30 PM.");
    }

    @Test
    void rejectsFilesWithoutText() {
        assertThatThrownBy(() -> parser.parse(bytes("   \n  "), "empty.txt"))
                .isInstanceOf(DocumentParseException.class)
                .hasMessageContaining("No text could be extracted");
    }

    @Test
    void normaliseCollapsesWhitespace() {
        assertThat(DocumentParser.normalise("  a \t b  \n   \n\n\n c \r\n d  ")).isEqualTo("a b\n\nc\nd");
        assertThat(DocumentParser.normalise(null)).isEmpty();
    }

    private static ByteArrayInputStream bytes(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] pdf(String line) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 700);
                content.showText(line);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}

package com.brightsafari.propertymanager.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.MessageCreateParams;

/** Builds the request without sending it: no API key or network needed. */
class ClaudePortfolioReaderTest {

    @Test
    void sendsAPdfAsADocumentFollowedByTheRequest() {
        List<BetaContentBlockParam> blocks = ClaudePortfolioReader.content(PortfolioReader.Input.ofFile(
                ImportFiles.Kind.PDF, "records.pdf", "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII), "application/pdf"));
        assertThat(blocks).hasSize(2);
        assertThat(blocks.get(0).isDocument()).isTrue();
        assertThat(blocks.get(1).asText().text()).contains("PDF");
    }

    @Test
    void sendsAPhotoAsAnImage() {
        List<BetaContentBlockParam> blocks = ClaudePortfolioReader.content(PortfolioReader.Input.ofFile(
                ImportFiles.Kind.IMAGE, "daftari.jpg", new byte[] {1, 2, 3}, "image/jpeg"));
        assertThat(blocks.get(0).isImage()).isTrue();
    }

    @Test
    void sendsSpreadsheetTextInsideAFileTag() {
        List<BetaContentBlockParam> blocks = ClaudePortfolioReader.content(PortfolioReader.Input.ofText(
                ImportFiles.Kind.SPREADSHEET, "my <tenants>.xlsx", "Asha | F3 | 400000"));
        String text = blocks.get(0).asText().text();
        assertThat(text).startsWith("<file name=\"my _tenants_.xlsx\">").contains("Asha | F3 | 400000").endsWith("</file>");
    }

    @Test
    void theStructuredOutputSchemaBuilds() {
        var params = MessageCreateParams.builder()
                .model("claude-opus-5-5")
                .maxTokens(1000L)
                .outputConfig(ExtractedPortfolio.class, BetaOutputConfig.Effort.MEDIUM)
                .addUserMessage("test")
                .build();
        assertThat(params.rawParams().outputConfig()).isPresent();
    }
}

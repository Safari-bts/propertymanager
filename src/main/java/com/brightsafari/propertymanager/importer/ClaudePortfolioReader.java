package com.brightsafari.propertymanager.importer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaBase64ImageSource;
import com.anthropic.models.beta.messages.BetaBase64PdfSource;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaFallbacksParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;

/**
 * Reads a landlord's own file with Claude, through the official Anthropic Java SDK.
 *
 * <ul>
 *   <li>PDFs and photos are sent as they are (Claude reads them directly); spreadsheets and Word files are
 *       sent as the text taken out of them.</li>
 *   <li>Structured output returns typed rows, so there is no text parsing.</li>
 *   <li>The landlord reviews every row before anything is saved, so a misread is caught there.</li>
 *   <li>The file's contents are never logged.</li>
 * </ul>
 */
@Component
public class ClaudePortfolioReader implements PortfolioReader {

    private static final Logger log = LoggerFactory.getLogger(ClaudePortfolioReader.class);

    static final String SYSTEM_PROMPT = """
            You read a landlord's records from Tanzania (a spreadsheet, a Word or PDF document, or a photo of a \
            notebook page) and list every rentable space in them, so the landlord can import them into a rent \
            management app. The landlord checks every row on a review screen before anything is saved.

            How renting works there: apartment blocks are let by the room (chumba singo = SINGLE, self-contained \
            or master = SELF_CONTAINED, chumba na sebule = ROOM_SITTING, a full flat = FLAT); commercial plazas \
            are let by the frame (fremu, a shop space); a house can be let as one whole house; land (kiwanja, \
            shamba, a parking yard) is let by the plot. Rent is paid in \
            advance, usually for 1, 3, 6 or 12 months at a time, by M-Pesa, Mixx by Yas (Tigo Pesa), Airtel Money, \
            HaloPesa, bank or cash.

            Rules:
            - One entry per rentable space. A vacant space is still an entry, with the tenant fields empty. \
            A tenant who rents two spaces appears in two entries.
            - Use only what the document says. Never invent names, phone numbers, amounts or dates. Use an \
            empty string for anything not given or unreadable, and mention real doubts in the note.
            - Copy names, phone numbers and references exactly as written.
            - Write dates as YYYY-MM-DD. Numeric dates are day first (5/12/2026 is 5 December 2026).
            - Write amounts as plain digits in TZS (450,000 -> 450000; 1.2M -> 1200000).
            - Skip totals, headings, notes and anything that is not a rentable space.
            - If the same building appears under slightly different spellings, use one spelling.
            - Write the note in plain English, at most two sentences.
            """;

    private final String model;
    private volatile AnthropicClient client;

    public ClaudePortfolioReader(@Value("${app.ai.model:claude-opus-5-5}") String model) {
        this.model = model;
    }

    @Override
    public ExtractedPortfolio read(Input input) {
        StructuredMessageCreateParams<ExtractedPortfolio> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(32000L)
                .outputConfig(ExtractedPortfolio.class, BetaOutputConfig.Effort.MEDIUM)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacks(BetaFallbacksParam.ofDefault())
                .system(SYSTEM_PROMPT)
                .addUserMessageOfContentBlockParams(content(input))
                .build();
        StructuredMessage<ExtractedPortfolio> response;
        try {
            response = client().beta().messages().create(params);
        } catch (UnauthorizedException | PermissionDeniedException e) {
            throw unavailable("import.ai.notConfigured", e);
        } catch (RateLimitException | OverloadedException e) {
            throw unavailable("import.ai.busy", e);
        } catch (BadRequestException e) {
            throw unavailable("import.ai.cannotRead", e); // e.g. a damaged or password-protected PDF
        } catch (AnthropicServiceException e) {
            throw unavailable("import.ai.error", e);
        } catch (AnthropicIoException e) {
            throw unavailable("import.ai.offline", e);
        }

        BetaStopReason stop = response.stopReason().orElse(null);
        if (BetaStopReason.REFUSAL.equals(stop)) {
            throw new ReadUnavailableException("import.ai.cannotRead", "Claude declined", null);
        }
        if (BetaStopReason.MAX_TOKENS.equals(stop)) {
            throw new ReadUnavailableException("import.ai.tooLong", "Output limit reached", null);
        }
        ExtractedPortfolio result = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .findFirst()
                .orElseThrow(() -> new ReadUnavailableException("import.ai.error", "No text in response", null));
        log.info("Claude read an import file: {} spaces", result.spaces() == null ? 0 : result.spaces().size());
        return result;
    }

    /** The file (or its text) followed by the request. Package-private so tests can check what is sent. */
    static List<BetaContentBlockParam> content(Input input) {
        List<BetaContentBlockParam> blocks = new ArrayList<>();
        switch (input.kind()) {
            case PDF -> blocks.add(BetaContentBlockParam.ofDocument(BetaBase64PdfSource.builder()
                    .data(Base64.getEncoder().encodeToString(input.bytes()))
                    .build()));
            case IMAGE -> blocks.add(BetaContentBlockParam.ofImage(BetaBase64ImageSource.builder()
                    .data(Base64.getEncoder().encodeToString(input.bytes()))
                    .mediaType(BetaBase64ImageSource.MediaType.of(input.mediaType()))
                    .build()));
            default -> blocks.add(BetaContentBlockParam.ofText("<file name=\"" + safeName(input.fileName()) + "\">\n"
                    + input.text() + "\n</file>"));
        }
        blocks.add(BetaContentBlockParam.ofText(
                "List every rentable space in this file (" + describe(input.kind()) + "), following the rules."));
        return blocks;
    }

    private static String describe(ImportFiles.Kind kind) {
        return switch (kind) {
            case PDF -> "a PDF document";
            case IMAGE -> "a photo or scan";
            case WORD -> "the text of a Word document; tables are written one row per line, cells separated by |";
            case SPREADSHEET, CSV -> "the cells of a spreadsheet, one row per line, cells separated by |";
            case TEXT -> "a text file";
        };
    }

    private static String safeName(String name) {
        return name == null ? "file" : name.replaceAll("[^A-Za-z0-9 ._()-]", "_");
    }

    /** Built on first use, so the app starts without credentials (the template import still works). */
    private AnthropicClient client() {
        AnthropicClient c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    try {
                        client = AnthropicOkHttpClient.builder()
                                .fromEnv()
                                .timeout(Duration.ofMinutes(5)) // a long PDF takes a while; the page shows progress
                                .maxRetries(1)
                                .build();
                    } catch (RuntimeException e) {
                        throw unavailable("import.ai.notConfigured", e);
                    }
                }
                c = client;
            }
        }
        return c;
    }

    private static ReadUnavailableException unavailable(String key, Exception e) {
        log.warn("Claude import read unavailable ({}): {}", key, e.getClass().getSimpleName());
        return new ReadUnavailableException(key, e.getMessage(), e);
    }
}

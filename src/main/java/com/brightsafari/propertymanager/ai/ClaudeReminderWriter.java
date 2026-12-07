package com.brightsafari.propertymanager.ai;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaFallbacksParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.brightsafari.propertymanager.domain.ReminderTopic;

/**
 * Drafts reminders with Claude through the official Anthropic Java SDK.
 *
 * <ul>
 *   <li>One request per draft. Structured output returns both languages as typed fields, so there is no text parsing.</li>
 *   <li>Effort is low: these are short, well-specified messages.</li>
 *   <li>Server-side fallbacks are on, so a request Claude declines is retried on another model by the API.</li>
 *   <li>Credentials come from the environment ({@code ANTHROPIC_API_KEY}); without them every call fails cleanly
 *       and the app uses its built-in template instead.</li>
 * </ul>
 */
@Component
public class ClaudeReminderWriter implements ReminderWriter {

    private static final Logger log = LoggerFactory.getLogger(ClaudeReminderWriter.class);

    /** Stable instructions, kept separate from the per-reminder facts. */
    static final String SYSTEM_PROMPT = """
            You write short messages from a landlord in Tanzania to one of their tenants. The landlord reviews \
            and edits every message before sending it from their own phone by SMS or WhatsApp.

            Write the same message twice: once in natural, everyday Tanzanian Kiswahili (as a respectful landlord \
            would really write it, not a word-for-word translation) and once in plain English.

            Rules:
            - Use only the facts given. Never invent amounts, dates, fees, penalties, account numbers, deadlines \
            or consequences, and never threaten eviction or legal action.
            - Copy amounts and dates exactly as given (you may write dates in words, e.g. "5 December 2026" / \
            "5 Desemba 2026").
            - Greet the tenant by first name, keep it warm and respectful, and sign off with the landlord's name.
            - Keep each version under 320 characters: one short paragraph, no bullet points, no emoji, no \
            subject line, no placeholders like [name].
            - FRIENDLY tone: a polite heads-up. FIRM tone: still courteous, but clear that payment is expected \
            now and asking the tenant to reply with when they will pay.
            - RENT_DUE: the period already paid for ends soon; the next payment is due on the date given.
            - ARREARS: the period paid for has ended; the amount has been due since the date given.
            - MAINTENANCE: an update on the repair issue named, matching its status (OPEN: we have it and will \
            arrange a fix; IN_PROGRESS: work is under way; RESOLVED: it has been fixed, ask them to say if \
            anything is still wrong). Do not mention rent in a maintenance message.
            """;

    private final String model;
    private volatile AnthropicClient client;

    public ClaudeReminderWriter(@Value("${app.ai.model:claude-opus-5-5}") String model) {
        this.model = model;
    }

    @Override
    public DraftedReminder write(ReminderFacts facts) {
        StructuredMessageCreateParams<DraftedReminder> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .outputConfig(DraftedReminder.class, BetaOutputConfig.Effort.LOW) // typed: returns DraftedReminder
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacks(BetaFallbacksParam.ofDefault())
                .system(SYSTEM_PROMPT)
                .addUserMessage(userMessage(facts))
                .build();
        StructuredMessage<DraftedReminder> response;
        try {
            response = client().beta().messages().create(params);
        } catch (UnauthorizedException | PermissionDeniedException e) {
            throw unavailable("reminder.ai.notConfigured", e);
        } catch (RateLimitException | OverloadedException e) {
            throw unavailable("reminder.ai.busy", e);
        } catch (AnthropicServiceException e) {
            throw unavailable("reminder.ai.error", e);
        } catch (AnthropicIoException e) {
            throw unavailable("reminder.ai.offline", e);
        }

        BetaStopReason stop = response.stopReason().orElse(null);
        if (BetaStopReason.REFUSAL.equals(stop) || BetaStopReason.MAX_TOKENS.equals(stop)) {
            throw new DraftUnavailableException("reminder.ai.error", "Claude stopped: " + stop, null);
        }
        DraftedReminder draft = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .findFirst()
                .orElseThrow(() -> new DraftUnavailableException("reminder.ai.error", "No text in response", null));
        if (isBlank(draft.english()) || isBlank(draft.kiswahili())) {
            throw new DraftUnavailableException("reminder.ai.error", "Empty draft", null);
        }
        return new DraftedReminder(draft.kiswahili().strip(), draft.english().strip());
    }

    /** The per-reminder facts, one per line. Package-private so tests can check what is (and isn't) sent. */
    static String userMessage(ReminderFacts f) {
        StringBuilder s = new StringBuilder();
        s.append("Topic: ").append(f.topic()).append('\n');
        s.append("Tone: ").append(f.tone()).append('\n');
        s.append("Today: ").append(f.today()).append('\n');
        s.append("Tenant first name: ").append(f.tenantFirstName()).append('\n');
        s.append("Landlord name: ").append(f.landlordName()).append('\n');
        s.append("Rented place: ").append(f.place()).append('\n');
        if (f.topic() == ReminderTopic.MAINTENANCE) {
            s.append("Repair issue: ").append(f.issueTitle()).append('\n');
            s.append("Issue status: ").append(f.issueStatus()).append('\n');
        } else {
            s.append("Amount to pay: ").append(f.amount()).append('\n');
            s.append(f.topic() == ReminderTopic.ARREARS ? "Payment has been due since: " : "Next payment due on: ")
                    .append(f.dueDate()).append('\n');
            if (f.topic() == ReminderTopic.ARREARS) {
                s.append("Days since then: ").append(f.daysLate()).append('\n');
            }
            s.append("Usually pays every: ").append(f.cycleMonths()).append(f.cycleMonths() == 1 ? " month" : " months")
                    .append('\n');
        }
        return s.toString();
    }

    /** Built on first use, so the app starts (and the template fallback works) without any credentials. */
    private AnthropicClient client() {
        AnthropicClient c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    try {
                        client = AnthropicOkHttpClient.builder()
                                .fromEnv()
                                .timeout(Duration.ofSeconds(45)) // a page is waiting on this request
                                .maxRetries(1)
                                .build();
                    } catch (RuntimeException e) {
                        throw unavailable("reminder.ai.notConfigured", e);
                    }
                }
                c = client;
            }
        }
        return c;
    }

    private static DraftUnavailableException unavailable(String key, Exception e) {
        log.warn("Claude draft unavailable ({}): {}", key, e.getMessage());
        return new DraftUnavailableException(key, e.getMessage(), e);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}

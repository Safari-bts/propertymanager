package com.brightsafari.propertymanager.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.brightsafari.propertymanager.domain.ReminderTone;
import com.brightsafari.propertymanager.domain.ReminderTopic;

/** What Claude is told, and what the template writes when Claude is unavailable. No API calls. */
class ReminderWritingTest {

    private static ReminderFacts arrears(ReminderTone tone) {
        return new ReminderFacts(ReminderTopic.ARREARS, tone, "Neema", "Alice Mwakyusa", "Sinza Plaza, frame F2",
                "Sinza Plaza, fremu F2", "TZS 400,000", "2026-11-05", 32, 6, null, null, "2026-12-07");
    }

    @Test
    void claudeGetsTheFactsAndOnlyTheFacts() {
        String msg = ClaudeReminderWriter.userMessage(arrears(ReminderTone.FIRM));
        assertThat(msg).contains("Topic: ARREARS", "Tone: FIRM", "Tenant first name: Neema", "Landlord name: Alice Mwakyusa",
                "Rented place: Sinza Plaza, frame F2", "Amount to pay: TZS 400,000",
                "Payment has been due since: 2026-11-05", "Days since then: 32", "Usually pays every: 6 months");
        assertThat(msg).doesNotContain("fremu"); // Claude writes its own Kiswahili
    }

    @Test
    void aMaintenanceMessageCarriesNoMoney() {
        ReminderFacts f = new ReminderFacts(ReminderTopic.MAINTENANCE, ReminderTone.FRIENDLY, "Zawadi", "Alice",
                "Mbezi Block, room A2", "Mbezi Block, chumba A2", null, null, 0, 0, "Kitchen sink leaking", "RESOLVED", "2026-12-07");
        String msg = ClaudeReminderWriter.userMessage(f);
        assertThat(msg).contains("Repair issue: Kitchen sink leaking", "Issue status: RESOLVED").doesNotContain("Amount");
        assertThat(ClaudeReminderWriter.SYSTEM_PROMPT).contains("Never invent", "Kiswahili", "320 characters");
    }

    @Test
    void theTemplateWritesBothLanguagesFromTheSameFacts() {
        DraftedReminder d = new ReminderTemplates().write(arrears(ReminderTone.FRIENDLY));
        assertThat(d.kiswahili()).startsWith("Habari Neema").contains("fremu F2", "TZS 400,000", "5 Novemba 2026")
                .endsWith("– Alice Mwakyusa");
        assertThat(d.english()).startsWith("Hello Neema").contains("frame F2", "TZS 400,000", "5 November 2026")
                .endsWith("– Alice Mwakyusa");

        DraftedReminder firm = new ReminderTemplates().write(arrears(ReminderTone.FIRM));
        assertThat(firm.english()).contains("reply to tell me when you will pay");
        assertThat(firm.kiswahili()).contains("unijibu");
    }
}

package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.ai.DraftUnavailableException;
import com.brightsafari.propertymanager.ai.DraftedReminder;
import com.brightsafari.propertymanager.ai.ReminderFacts;
import com.brightsafari.propertymanager.ai.ReminderWriter;
import com.brightsafari.propertymanager.config.ClockConfig;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * Day 4 end to end: who needs a reminder, drafting (Claude replaced by a stand-in so no real API calls are made),
 * the template fallback, review and "mark as sent", repair updates, and isolation between landlords.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, ReminderFlowTest.FakeClaude.class, CapturingMailer.class})
class ReminderFlowTest {

    /** Stands in for Claude: echoes the facts back, or fails like an unreachable API. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FakeClaude {
        static final AtomicReference<ReminderFacts> lastFacts = new AtomicReference<>();
        static volatile boolean down = false;

        @Bean
        @Primary
        ReminderWriter fakeWriter() {
            return facts -> {
                lastFacts.set(facts);
                if (down) {
                    throw new DraftUnavailableException("reminder.ai.notConfigured", "no key", null);
                }
                return new DraftedReminder("Habari " + facts.tenantFirstName() + " (Claude) " + facts.amount(),
                        "Hello " + facts.tenantFirstName() + " (Claude) " + facts.amount());
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    LandlordPrincipal alice;
    LandlordPrincipal bob;
    final LocalDate today = LocalDate.now(ClockConfig.EAT);

    @BeforeEach
    void setUp() {
        FakeClaude.down = false;
        FakeClaude.lastFacts.set(null);
        CapturingMailer.reset();
        alice = register("Alice Mwakyusa");
        bob = register("Bob Lyimo");
    }

    private LandlordPrincipal register(String name) {
        String email = UUID.randomUUID() + "@example.test";
        Landlord l = new Landlord(email, encoder.encode("secret-pass"), name, null, "en");
        l.markEmailVerified(java.time.Instant.now());
        return LandlordPrincipal.of(landlords.save(l));
    }

    /** A room in an apartment block, rented to a new tenant from {@code start}, paying monthly, nothing paid yet. */
    private long[] roomLease(LandlordPrincipal owner, String tenantName, LocalDate start) throws Exception {
        String block = "Block " + UUID.randomUUID();
        mvc.perform(post("/properties").with(user(owner)).with(csrf())
                .param("name", block).param("address", "Sinza").param("type", "APARTMENT"));
        long propertyId = jdbc.queryForObject("select id from properties where name = ?", Long.class, block);
        mvc.perform(post("/properties/" + propertyId + "/units").with(user(owner)).with(csrf()).param("label", "A2"));
        long unitId = jdbc.queryForObject("select id from units where property_id = ?", Long.class, propertyId);
        String phone = "07" + (10_000_000 + (int) (Math.random() * 89_999_999));
        mvc.perform(post("/tenants").with(user(owner)).with(csrf())
                .param("fullName", tenantName).param("phone", phone).param("preferredLocale", "sw"));
        long tenantId = jdbc.queryForObject("select id from tenants where phone = ?", Long.class, phone);
        mvc.perform(post("/leases").with(user(owner)).with(csrf())
                        .param("unitId", "" + unitId).param("tenantId", "" + tenantId)
                        .param("startDate", start.toString()).param("monthlyRent", "300000").param("cycleMonths", "1"))
                .andExpect(status().is3xxRedirection());
        long leaseId = jdbc.queryForObject("select id from leases where unit_id = ?", Long.class, unitId);
        return new long[] {leaseId, unitId, tenantId};
    }

    private long draft(LandlordPrincipal owner, String param, long id) throws Exception {
        MvcResult res = mvc.perform(post("/reminders/draft").with(user(owner)).with(csrf()).param(param, "" + id))
                .andExpect(status().is3xxRedirection()).andReturn();
        String to = res.getResponse().getRedirectedUrl();
        assertThat(to).startsWith("/reminders/");
        return Long.parseLong(to.substring("/reminders/".length()));
    }

    @Test
    void anOverdueTenantIsSuggestedAndClaudesDraftIsKeptForReview() throws Exception {
        long[] l = roomLease(alice, "Neema Joseph", today.minusMonths(2));

        mvc.perform(get("/reminders").with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Neema Joseph")))
                .andExpect(content().string(Matchers.containsString("Overdue rent")));

        long id = draft(alice, "leaseId", l[0]);
        Map<String, Object> r = jdbc.queryForMap("select * from reminders where id = ?", id);
        assertThat(r.get("topic")).isEqualTo("ARREARS");
        assertThat(r.get("source")).isEqualTo("CLAUDE");
        assertThat(r.get("status")).isEqualTo("DRAFT");
        assertThat(r.get("locale")).isEqualTo("sw"); // the tenant's language
        assertThat((String) r.get("body_sw")).startsWith("Habari Neema (Claude) TZS ");

        // Claude got the first name only, the place and the figures: no surname, phone or email.
        ReminderFacts facts = FakeClaude.lastFacts.get();
        assertThat(facts.tenantFirstName()).isEqualTo("Neema");
        assertThat(facts.landlordName()).isEqualTo("Alice Mwakyusa");
        assertThat(facts.place()).endsWith(", room A2");
        assertThat(facts.amount()).isEqualTo("TZS 900,000"); // three monthly periods have started, none paid
        assertThat(facts.dueDate()).isEqualTo(today.minusMonths(2).toString());

        mvc.perform(get("/reminders/" + id).with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Drafted by Claude")))
                .andExpect(content().string(Matchers.containsString("https://wa.me/2557")));
    }

    @Test
    void withoutClaudeTheTemplateStillGivesAReviewableDraft() throws Exception {
        FakeClaude.down = true;
        long[] l = roomLease(alice, "Baraka Lyimo", today.minusMonths(1));

        MvcResult res = mvc.perform(post("/reminders/draft").with(user(alice)).with(csrf()).param("leaseId", "" + l[0]))
                .andExpect(status().is3xxRedirection()).andReturn();
        long id = Long.parseLong(res.getResponse().getRedirectedUrl().substring("/reminders/".length()));

        Map<String, Object> r = jdbc.queryForMap("select * from reminders where id = ?", id);
        assertThat(r.get("source")).isEqualTo("TEMPLATE");
        assertThat((String) r.get("body_sw")).startsWith("Habari Baraka").contains("TZS 600,000").endsWith("– Alice Mwakyusa");
        assertThat((String) r.get("body_en")).startsWith("Hello Baraka").contains("TZS 600,000");

        mvc.perform(get("/reminders/" + id).with(user(alice)).flashAttrs(res.getFlashMap()))
                .andExpect(content().string(Matchers.containsString("filled in from a template")))
                .andExpect(content().string(Matchers.containsString("no API key")));
    }

    @Test
    void theLandlordEditsThenMarksItSentAndASentReminderIsFrozen() throws Exception {
        long[] l = roomLease(alice, "Rehema Swai", today.minusMonths(1));
        long id = draft(alice, "leaseId", l[0]);

        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                        .param("bodySw", "Habari Rehema, kodi bado. – Alice").param("bodyEn", "Hello Rehema, rent is due. – Alice")
                        .param("locale", "en").param("action", "sent"))
                .andExpect(status().is3xxRedirection());
        Map<String, Object> r = jdbc.queryForMap("select * from reminders where id = ?", id);
        assertThat(r.get("status")).isEqualTo("SENT");
        assertThat(r.get("sent_at")).isNotNull();
        assertThat(r.get("locale")).isEqualTo("en");
        assertThat(r.get("body_en")).isEqualTo("Hello Rehema, rent is due. – Alice");

        // Later edits are ignored: the record shows what was sent.
        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                .param("bodySw", "changed").param("bodyEn", "changed").param("locale", "sw"));
        assertThat(jdbc.queryForObject("select body_en from reminders where id = ?", String.class, id))
                .isEqualTo("Hello Rehema, rent is due. – Alice");

        // She is still overdue, and the suggestion list now shows when she was last reminded (today).
        String todayShown = today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.ENGLISH));
        mvc.perform(get("/reminders").with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Rehema Swai")))
                .andExpect(content().string(Matchers.containsString("<td>" + todayShown + "</td>")));
    }

    @Test
    void aRepairUpdateGoesToTheTenantRentingTheSpace() throws Exception {
        long[] l = roomLease(alice, "Zawadi Mushi", today);
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf())
                        .param("unitId", "" + l[1]).param("title", "Kitchen sink leaking").param("category", "PLUMBING")
                        .param("priority", "HIGH").param("status", "IN_PROGRESS").param("reportedOn", today.toString()))
                .andExpect(status().is3xxRedirection());
        long issueId = jdbc.queryForObject("select id from maintenance_requests where unit_id = ?", Long.class, l[1]);

        long id = draft(alice, "issueId", issueId);
        Map<String, Object> r = jdbc.queryForMap("select * from reminders where id = ?", id);
        assertThat(r.get("topic")).isEqualTo("MAINTENANCE");
        assertThat(((Number) r.get("tenant_id")).longValue()).isEqualTo(l[2]);
        assertThat(r.get("amount_due")).isNull();
        ReminderFacts facts = FakeClaude.lastFacts.get();
        assertThat(facts.issueTitle()).isEqualTo("Kitchen sink leaking");
        assertThat(facts.issueStatus()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void aRepairOnAVacantSpaceHasNobodyToMessage() throws Exception {
        String block = "Empty " + UUID.randomUUID();
        mvc.perform(post("/properties").with(user(alice)).with(csrf())
                .param("name", block).param("address", "Mbezi").param("type", "APARTMENT"));
        long propertyId = jdbc.queryForObject("select id from properties where name = ?", Long.class, block);
        mvc.perform(post("/properties/" + propertyId + "/units").with(user(alice)).with(csrf()).param("label", "B1"));
        long unitId = jdbc.queryForObject("select id from units where property_id = ?", Long.class, propertyId);
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf())
                .param("unitId", "" + unitId).param("title", "Broken window").param("category", "STRUCTURAL")
                .param("priority", "LOW").param("status", "OPEN").param("reportedOn", today.toString()));
        long issueId = jdbc.queryForObject("select id from maintenance_requests where unit_id = ?", Long.class, unitId);

        mvc.perform(post("/reminders/draft").with(user(alice)).with(csrf()).param("issueId", "" + issueId))
                .andExpect(status().is3xxRedirection())
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/maintenance/" + issueId + "/edit"));
        assertThat(jdbc.queryForObject("select count(*) from reminders where maintenance_request_id = ?", Long.class, issueId))
                .isZero();
    }

    @Test
    void landlordsCannotSeeOrDraftForEachOthersTenants() throws Exception {
        long[] l = roomLease(alice, "Halima Said", today.minusMonths(1));
        long id = draft(alice, "leaseId", l[0]);

        mvc.perform(get("/reminders/" + id).with(user(bob))).andExpect(status().isNotFound());
        mvc.perform(post("/reminders/" + id).with(user(bob)).with(csrf())
                .param("bodySw", "x").param("bodyEn", "x").param("action", "sent")).andExpect(status().isNotFound());
        mvc.perform(post("/reminders/" + id + "/delete").with(user(bob)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/reminders/draft").with(user(bob)).with(csrf()).param("leaseId", "" + l[0]))
                .andExpect(status().isNotFound());
        mvc.perform(get("/reminders").with(user(bob)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.not(Matchers.containsString("Halima Said"))));
        assertThat(jdbc.queryForObject("select status from reminders where id = ?", String.class, id)).isEqualTo("DRAFT");
    }

    @Test
    void aReminderCanBeEmailedFromTheNoReplyAddressWithRepliesToTheLandlord() throws Exception {
        long[] l = roomLease(alice, "Imani Kweka", today.minusMonths(1));
        long id = draft(alice, "leaseId", l[0]);

        // No email address yet: the page says so and sending is refused.
        mvc.perform(get("/reminders/" + id).with(user(alice)))
                .andExpect(content().string(Matchers.containsString("has no email address")));
        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                        .param("bodySw", "Habari Imani – Alice").param("bodyEn", "Hello Imani – Alice")
                        .param("locale", "sw").param("action", "email"))
                .andExpect(flash().attribute("toastError", "reminder.email.none"));
        assertThat(CapturingMailer.sent).isEmpty();
        assertThat(jdbc.queryForObject("select status from reminders where id = ?", String.class, id)).isEqualTo("DRAFT");

        String tenantEmail = UUID.randomUUID() + "@example.test";
        jdbc.update("update tenants set email = ? where id = ?", tenantEmail, l[2]);

        // The provider refuses: nothing is recorded as sent.
        CapturingMailer.failWith = "mail.error.quota";
        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                        .param("bodySw", "Habari Imani, kodi bado. – Alice").param("bodyEn", "Hello Imani – Alice")
                        .param("locale", "sw").param("action", "email"))
                .andExpect(flash().attribute("toastError", "mail.error.quota"));
        assertThat(jdbc.queryForObject("select status from reminders where id = ?", String.class, id)).isEqualTo("DRAFT");

        CapturingMailer.failWith = null;
        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                        .param("bodySw", "Habari Imani, kodi <bado>. – Alice").param("bodyEn", "Hello Imani – Alice")
                        .param("locale", "sw").param("action", "email"))
                .andExpect(flash().attribute("toast", "toast.reminderEmailed"));

        assertThat(CapturingMailer.sent).hasSize(1);
        Mail mail = CapturingMailer.sent.getFirst();
        assertThat(mail.to()).isEqualTo(tenantEmail);
        assertThat(mail.replyTo()).isEqualTo(alice.email());
        assertThat(mail.fromName()).isEqualTo("Alice Mwakyusa via Property Manager");
        assertThat(mail.subject()).startsWith("Kikumbusho cha kodi").contains("A2");
        assertThat(mail.text()).startsWith("Habari Imani, kodi <bado>. – Alice"); // the edited Kiswahili text
        assertThat(mail.html()).contains("kodi &lt;bado&gt;").doesNotContain("<bado>");

        Map<String, Object> r = jdbc.queryForMap("select * from reminders where id = ?", id);
        assertThat(r.get("status")).isEqualTo("SENT");
        assertThat(r.get("sent_via")).isEqualTo("EMAIL");

        // Sending again does nothing: it already went out.
        mvc.perform(post("/reminders/" + id).with(user(alice)).with(csrf())
                .param("bodySw", "x").param("bodyEn", "x").param("locale", "sw").param("action", "email"));
        assertThat(CapturingMailer.sent).hasSize(1);
        mvc.perform(get("/reminders/" + id).with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Emailed")));

        // Bob can't email Alice's reminders.
        long other = draft(alice, "leaseId", l[0]);
        mvc.perform(post("/reminders/" + other).with(user(bob)).with(csrf())
                .param("bodySw", "x").param("bodyEn", "x").param("locale", "sw").param("action", "email"))
                .andExpect(status().isNotFound());
        assertThat(CapturingMailer.sent).hasSize(1);
    }
}

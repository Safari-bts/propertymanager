package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.config.ClockConfig;
import com.brightsafari.propertymanager.digest.TenantReminderSender;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/** Reminders the app emails to tenants by itself. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, CapturingMailer.class})
class AutomaticRemindersTest {

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired TenantReminderSender sender;

    LandlordPrincipal alice;
    String tenantEmail;
    final LocalDate today = LocalDate.now(ClockConfig.EAT);

    @BeforeEach
    void setUp() {
        CapturingMailer.reset();
        jdbc.update("update landlords set tenant_reminders_enabled = false"); // only this test's landlord counts
        Landlord l = new Landlord(UUID.randomUUID() + "@example.test", encoder.encode("secret-pass"), "Alice Mwakyusa", null, "en");
        l.markEmailVerified(Instant.now());
        alice = LandlordPrincipal.of(landlords.save(l));
        tenantEmail = UUID.randomUUID() + "@example.test";
    }

    @AfterEach
    void tearDown() {
        CapturingMailer.reset();
    }

    /** A room let from {@code start} with nothing paid; returns {lease, unit}. */
    private long[] lease(LocalDate start, LocalDate end, String email, String locale) throws Exception {
        String name = "Block " + UUID.randomUUID();
        mvc.perform(post("/properties").with(user(alice)).with(csrf())
                .param("name", name).param("address", "Sinza").param("type", "APARTMENT"));
        long property = jdbc.queryForObject("select id from properties where name = ?", Long.class, name);
        mvc.perform(post("/properties/" + property + "/units").with(user(alice)).with(csrf())
                .param("label", "A1").param("defaultRent", "150000"));
        long unit = jdbc.queryForObject("select id from units where property_id = ?", Long.class, property);
        String phone = "07" + (10_000_000 + (int) (Math.random() * 89_999_999));
        mvc.perform(post("/tenants").with(user(alice)).with(csrf()).param("fullName", "Neema Joseph")
                .param("phone", phone).param("email", email).param("preferredLocale", locale));
        long tenant = jdbc.queryForObject("select id from tenants where phone = ?", Long.class, phone);
        var req = post("/leases").with(user(alice)).with(csrf()).param("unitId", "" + unit).param("tenantId", "" + tenant)
                .param("startDate", start.toString()).param("cycleMonths", "1");
        if (end != null) {
            req.param("endDate", end.toString());
        }
        mvc.perform(req).andExpect(status().is3xxRedirection());
        return new long[] {jdbc.queryForObject("select id from leases where unit_id = ?", Long.class, unit), unit};
    }

    private void newDay() {
        jdbc.update("update landlords set tenant_reminders_checked_on = tenant_reminders_checked_on - 1");
    }

    @Test
    void aLateTenantIsEmailedOnceAWeekWithRepliesToTheLandlord() throws Exception {
        lease(today.minusDays(3), null, tenantEmail, "sw");
        assertThat(sender.sendAll()).isEqualTo(1);
        Mail m = CapturingMailer.to(tenantEmail).get(0);
        assertThat(m.replyTo()).isEqualTo(alice.email());
        assertThat(m.fromName()).contains("Alice Mwakyusa");
        assertThat(m.subject()).startsWith("Kikumbusho cha kodi");
        assertThat(m.text()).contains("Habari Neema", "TZS 150,000", "ujumbe wa kiotomatiki");

        assertThat(sender.sendAll()).isZero(); // already done today
        newDay();
        assertThat(sender.sendAll()).isZero(); // already told this week
        jdbc.update("delete from digest_alerts where landlord_id = ?", alice.id()); // as if a week went by
        newDay();
        assertThat(sender.sendAll()).isEqualTo(1);

        for (String lang : new String[] {"en", "sw"}) {
            mvc.perform(get("/reminders").param("lang", lang).with(user(alice))).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("??"))));
        }
        mvc.perform(get("/reminders").param("lang", "en").with(user(alice)))
                .andExpect(content().string(containsString("Emailed automatically")));
        assertThat(jdbc.queryForObject("select count(*) from reminders where landlord_id = ? and automatic and status = 'SENT'",
                Integer.class, alice.id())).isEqualTo(2);
    }

    @Test
    void rentDueSoonAndAnEndingLeaseAreAnnounced() throws Exception {
        long id = lease(today.plusDays(6), today.plusDays(20), tenantEmail, "en")[0];
        assertThat(sender.sendAll()).isEqualTo(2);
        List<String> subjects = CapturingMailer.to(tenantEmail).stream().map(Mail::subject).toList();
        assertThat(subjects).anyMatch(s -> s.startsWith("Rent due soon")).anyMatch(s -> s.startsWith("Your lease is ending"));
        long endReminder = jdbc.queryForObject("select id from reminders where lease_id = ? and topic = 'LEASE_END'", Long.class, id);
        mvc.perform(get("/reminders/" + endReminder).with(user(alice))).andExpect(status().isOk());
    }

    @Test
    void repairUpdatesFollowTheStatusAndOldOnesAreLeftAlone() throws Exception {
        long unit = lease(today.plusDays(25), null, tenantEmail, "en")[1];
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf()).param("unitId", "" + unit).param("title", "Leaking sink")
                .param("category", "PLUMBING").param("priority", "MEDIUM").param("status", "OPEN")
                .param("reportedOn", today.toString())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf()).param("unitId", "" + unit).param("title", "Old door")
                .param("category", "OTHER").param("priority", "LOW").param("status", "RESOLVED")
                .param("reportedOn", today.minusDays(60).toString()).param("resolvedOn", today.minusDays(50).toString()))
                .andExpect(status().is3xxRedirection());
        assertThat(sender.sendAll()).isEqualTo(1);
        assertThat(CapturingMailer.to(tenantEmail).get(0).text()).contains("Leaking sink");

        jdbc.update("update maintenance_requests set status = 'IN_PROGRESS' where title = 'Leaking sink' and landlord_id = ?", alice.id());
        newDay();
        assertThat(sender.sendAll()).isEqualTo(1);
        assertThat(CapturingMailer.to(tenantEmail).get(1).text()).contains("is under way");
    }

    @Test
    void nothingIsSentWithoutAnEmailOrWhenSwitchedOffSuspendedOrDemo() throws Exception {
        lease(today.minusDays(3), null, "", "sw");
        assertThat(sender.sendAll()).isZero();
        lease(today.minusDays(3), null, tenantEmail, "sw");

        mvc.perform(post("/account/tenant-reminders").with(user(alice)).with(csrf()).param("on", "false"));
        newDay();
        assertThat(sender.sendAll()).isZero();
        mvc.perform(post("/account/tenant-reminders").with(user(alice)).with(csrf()).param("on", "true"));
        jdbc.update("update landlords set suspended_at = now() where id = ?", alice.id());
        assertThat(sender.sendAll()).isZero();
        jdbc.update("update landlords set suspended_at = null, is_demo = true where id = ?", alice.id());
        assertThat(sender.sendAll()).isZero();
        jdbc.update("update landlords set is_demo = false where id = ?", alice.id());
        assertThat(sender.sendAll()).isEqualTo(1);
    }

    @Test
    void aFailedReminderIsNotRecordedAndIsTriedTheNextDay() throws Exception {
        lease(today.minusDays(3), null, tenantEmail, "sw");
        CapturingMailer.failWith = "mail.error.offline";
        assertThat(sender.sendAll()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from reminders where landlord_id = ?", Integer.class, alice.id())).isZero();
        CapturingMailer.failWith = null;
        newDay();
        assertThat(sender.sendAll()).isEqualTo(1);
    }

    @Test
    void aTenantTheLandlordJustRemindedIsNotRemindedAgain() throws Exception {
        long id = lease(today.minusDays(3), null, tenantEmail, "sw")[0];
        jdbc.update("insert into reminders (landlord_id, tenant_id, lease_id, locale, tone, topic, body_en, body_sw) "
                + "select landlord_id, tenant_id, id, 'sw', 'FRIENDLY', 'ARREARS', 'x', 'x' from leases where id = ?", id);
        jdbc.update("update reminders set status = 'SENT', sent_at = now(), sent_via = 'MANUAL' where landlord_id = ?", alice.id());
        assertThat(sender.sendAll()).isZero();
    }
}

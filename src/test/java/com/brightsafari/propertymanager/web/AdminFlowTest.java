package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.config.ClockConfig;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/** The admin centre: who can open it, account actions, the switches, and what it never shows. */
@SpringBootTest(properties = "app.admin.emails=Boss@Example.test, second.admin@example.test")
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, CapturingMailer.class})
class AdminFlowTest {

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    LandlordPrincipal boss;
    LandlordPrincipal alice;

    @BeforeEach
    void setUp() {
        CapturingMailer.reset();
        boss = LandlordPrincipal.of(account("boss@example.test", "Bright Boss", true), true);
        alice = LandlordPrincipal.of(account(UUID.randomUUID() + "@example.test", "Alice Mwakyusa", true));
    }

    @AfterEach
    void restoreSwitches() throws Exception {
        mvc.perform(post("/admin/settings").with(user(boss)).with(csrf())
                .param("signupsOpen", "true").param("aiEnabled", "true"));
    }

    private Landlord account(String email, String name, boolean verified) {
        return landlords.findByEmailIgnoreCase(email).orElseGet(() -> {
            Landlord l = new Landlord(email, encoder.encode("secret-pass"), name, null, "en");
            if (verified) {
                l.markEmailVerified(Instant.now());
            }
            return landlords.save(l);
        });
    }

    @Test
    void onlyAdminsNamedInTheSettingCanOpenIt() throws Exception {
        mvc.perform(get("/admin").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/landlords").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/settings").with(user(alice)).with(csrf()).param("signupsOpen", "false"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin")).andExpect(status().is3xxRedirection()); // signed out: to the login page
        mvc.perform(get("/dashboard").with(user(alice)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Admin centre"))));

        for (String page : new String[] {"/admin", "/admin/landlords", "/admin/system", "/admin/activity",
                "/admin/landlords/" + alice.id()}) {
            mvc.perform(get(page).with(user(boss))).andExpect(status().isOk());
        }
        mvc.perform(get("/dashboard").with(user(boss)))
                .andExpect(content().string(Matchers.containsString("Admin centre")));

        // Signing in with the listed email (any case) grants the role, but only after the emailed code.
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                        .param("email", "BOSS@example.test").param("password", "secret-pass"))
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn().getRequest().getSession(false);
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT").toString())
                .contains("ROLE_SECOND_STEP").doesNotContain("ROLE_ADMIN");
        // Nothing opens before the code: every page leads to the code page.
        mvc.perform(get("/dashboard").session(session)).andExpect(redirectedUrl("/signin-code"));
        mvc.perform(get("/admin").session(session)).andExpect(redirectedUrl("/signin-code"));
        mvc.perform(get("/account/export").session(session)).andExpect(redirectedUrl("/signin-code"));

        mvc.perform(get("/signin-code").session(session)).andExpect(status().isOk());
        assertThat(CapturingMailer.to("boss@example.test")).hasSize(1);
        Mail mail = CapturingMailer.to("boss@example.test").getFirst();
        Matcher m = Pattern.compile("\\b(\\d{6})\\b").matcher(mail.text());
        assertThat(m.find()).isTrue();
        String code = m.group(1);
        // Opening the page again sends nothing new while the code still works.
        mvc.perform(get("/signin-code").session(session)).andExpect(status().isOk());
        assertThat(CapturingMailer.to("boss@example.test")).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT code_hash FROM email_codes WHERE landlord_id = ? AND purpose = 'SIGNIN'",
                String.class, boss.id())).doesNotContain(code);

        String wrong = code.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/signin-code").session(session).with(csrf()).param("code", wrong))
                .andExpect(flash().attribute("codeError", "verify.wrong"));
        mvc.perform(post("/signin-code").session(session).with(csrf()).param("code", code))
                .andExpect(redirectedUrl("/dashboard"));
        mvc.perform(get("/admin").session(session)).andExpect(status().isOk());
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT").toString()).contains("ROLE_ADMIN");
        // The code works once only.
        mvc.perform(post("/signin-code").session(session).with(csrf()).param("code", code))
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void ordinaryLandlordsSignInWithoutACode() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("email", alice.email()).param("password", "secret-pass"))
                .andExpect(redirectedUrl("/dashboard"))
                .andExpect(result -> mvc.perform(get("/dashboard")
                        .session((MockHttpSession) result.getRequest().getSession(false))).andExpect(status().isOk()));
        assertThat(CapturingMailer.to(alice.email())).isEmpty();
    }

    @Test
    void aSuspendedLandlordIsSignedOutAndCannotSignInUntilReactivated() throws Exception {
        mvc.perform(post("/admin/landlords/" + alice.id() + "/suspend").with(user(boss)).with(csrf())
                        .param("reason", "Unpaid subscription"))
                .andExpect(flash().attribute("toast", "admin.toast.suspended"));

        // Her open session ends on the next click, and the login form explains why.
        mvc.perform(get("/dashboard").with(user(alice))).andExpect(redirectedUrl("/login?suspended"));
        mvc.perform(post("/login").with(csrf()).param("email", alice.email()).param("password", "secret-pass"))
                .andExpect(redirectedUrl("/login?suspended"));
        mvc.perform(get("/login").param("suspended", "")).andExpect(content().string(Matchers.containsString("suspended")));
        mvc.perform(get("/admin/landlords/" + alice.id()).with(user(boss)))
                .andExpect(content().string(Matchers.containsString("Unpaid subscription")));
        mvc.perform(get("/admin/landlords").param("show", "suspended").with(user(boss)))
                .andExpect(content().string(Matchers.containsString(alice.email())));

        mvc.perform(post("/admin/landlords/" + alice.id() + "/reactivate").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toast", "admin.toast.reactivated"));
        mvc.perform(post("/login").with(csrf()).param("email", alice.email()).param("password", "secret-pass"))
                .andExpect(redirectedUrl("/dashboard"));
        assertThat(jdbc.queryForObject("SELECT last_login_at IS NOT NULL FROM landlords WHERE id = ?", Boolean.class,
                alice.id())).isTrue();

        // Both actions are in the log, with who did them.
        assertThat(jdbc.queryForList("SELECT action FROM admin_audit WHERE target_landlord_id = ? ORDER BY id",
                String.class, alice.id())).containsExactly("SUSPEND", "REACTIVATE");
        mvc.perform(get("/admin/activity").with(user(boss)))
                .andExpect(content().string(Matchers.containsString("Suspended")))
                .andExpect(content().string(Matchers.containsString("boss@example.test")));
    }

    @Test
    void adminsCannotSuspendThemselvesOrAnotherAdmin() throws Exception {
        LandlordPrincipal second = LandlordPrincipal.of(account("second.admin@example.test", "Second Admin", true), true);
        mvc.perform(post("/admin/landlords/" + boss.id() + "/suspend").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toastError", "admin.rule.notYourself"));
        mvc.perform(post("/admin/landlords/" + second.id() + "/suspend").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toastError", "admin.rule.notAdmin"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM landlords WHERE suspended_at IS NOT NULL AND id IN (?, ?)",
                Long.class, boss.id(), second.id())).isZero();
    }

    @Test
    void anUnverifiedLandlordCanBeSentACodeOrMarkedVerified() throws Exception {
        Landlord pending = account(UUID.randomUUID() + "@example.test", "Juma Kileo", false);
        mvc.perform(get("/admin/landlords").param("show", "unverified").with(user(boss)))
                .andExpect(content().string(Matchers.containsString(pending.getEmail())));

        mvc.perform(post("/admin/landlords/" + pending.getId() + "/send-code").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toast", "admin.toast.codeSent"));
        assertThat(CapturingMailer.to(pending.getEmail())).hasSize(1);
        mvc.perform(post("/admin/landlords/" + pending.getId() + "/send-code").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toastError", "verify.tooSoon"));

        mvc.perform(post("/admin/landlords/" + pending.getId() + "/verify").with(user(boss)).with(csrf()))
                .andExpect(flash().attribute("toast", "admin.toast.verified"));
        assertThat(jdbc.queryForObject("SELECT email_verified_at IS NOT NULL FROM landlords WHERE id = ?",
                Boolean.class, pending.getId())).isTrue();
    }

    @Test
    void theSwitchesPauseSignUpsShowAnAnnouncementAndTurnClaudeOff() throws Exception {
        mvc.perform(post("/admin/settings").with(user(boss)).with(csrf())
                        .param("aiEnabled", "false") // signupsOpen left unticked = off
                        .param("announcementEn", "Maintenance tonight at 22:00.")
                        .param("announcementSw", "Matengenezo usiku wa leo saa 4:00."))
                .andExpect(flash().attribute("toast", "toast.saved"));

        String email = UUID.randomUUID() + "@example.test";
        mvc.perform(get("/signup")).andExpect(content().string(Matchers.containsString("paused")));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true").param("fullName", "Late Comer").param("email", email)
                .param("password", "password-123")).andExpect(status().isOk());
        assertThat(landlords.findByEmailIgnoreCase(email)).isEmpty();

        mvc.perform(get("/dashboard").with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Maintenance tonight at 22:00.")));
        mvc.perform(get("/dashboard").param("lang", "sw").with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Matengenezo usiku wa leo")));

        // With Claude off, a draft comes from the template and says why.
        long leaseId = overdueLease(alice);
        var res = mvc.perform(post("/reminders/draft").with(user(alice)).with(csrf()).param("leaseId", "" + leaseId))
                .andExpect(flash().attribute("fallbackReason", "reminder.ai.disabled")).andReturn();
        long reminderId = Long.parseLong(res.getResponse().getRedirectedUrl().substring("/reminders/".length()));
        assertThat(jdbc.queryForObject("SELECT source FROM reminders WHERE id = ?", String.class, reminderId))
                .isEqualTo("TEMPLATE");

        assertThat(jdbc.queryForList("SELECT action FROM admin_audit WHERE action IN ('SIGNUPS_PAUSED','AI_OFF','ANNOUNCEMENT_SET')",
                String.class)).contains("SIGNUPS_PAUSED", "AI_OFF", "ANNOUNCEMENT_SET");

        // Clearing both texts hides the banner again.
        mvc.perform(post("/admin/settings").with(user(boss)).with(csrf()).param("signupsOpen", "true").param("aiEnabled", "true"));
        mvc.perform(get("/dashboard").with(user(alice)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Maintenance tonight"))));
    }

    @Test
    void theAdminSeesCountsButNeverTenantDetails() throws Exception {
        String phone = "07" + (10_000_000 + (int) (Math.random() * 89_999_999));
        mvc.perform(post("/tenants").with(user(alice)).with(csrf())
                .param("fullName", "Siri Kificho").param("phone", phone).param("preferredLocale", "sw"));

        for (String page : new String[] {"/admin", "/admin/landlords", "/admin/landlords/" + alice.id()}) {
            mvc.perform(get(page).with(user(boss)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(Matchers.not(Matchers.containsString("Siri Kificho"))))
                    .andExpect(content().string(Matchers.not(Matchers.containsString(phone))));
        }
        mvc.perform(get("/admin/landlords").param("q", "mwakyusa").with(user(boss)))
                .andExpect(content().string(Matchers.containsString(alice.email())));
        // The admin's own landlord pages still show only the admin's own records.
        mvc.perform(get("/tenants").with(user(boss)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Siri Kificho"))));
    }

    @Test
    void theDemoAccountIsFilledWithAMixOfTenantsAndCanBeResetButNeverEmails() throws Exception {
        String demoEmail = "demo-" + UUID.randomUUID() + "@example.test";
        mvc.perform(post("/admin/demo").with(user(boss)).with(csrf()).param("email", demoEmail).param("password", "short"))
                .andExpect(flash().attribute("toastError", "admin.demo.shortPassword"));
        mvc.perform(post("/admin/demo").with(user(boss)).with(csrf()).param("email", demoEmail).param("password", ""))
                .andExpect(flash().attribute("toastError", "admin.demo.needPassword"));

        mvc.perform(post("/admin/demo").with(user(boss)).with(csrf()).param("email", demoEmail).param("password", "demo-password-1"))
                .andExpect(flash().attribute("toast", "admin.demo.done"));
        Landlord demo = landlords.findByEmailIgnoreCase(demoEmail).orElseThrow();
        assertThat(demo.isDemo()).isTrue();
        assertThat(demo.isEmailVerified()).isTrue();
        assertDemoCounts(demo.getId());

        // It signs in like any landlord, and shows overdue, due-soon and paid-ahead tenants.
        mvc.perform(post("/login").with(csrf()).param("email", demoEmail).param("password", "demo-password-1"))
                .andExpect(redirectedUrl("/dashboard"));
        LandlordPrincipal me = LandlordPrincipal.of(demo);
        mvc.perform(get("/reminders").with(user(me)))
                .andExpect(content().string(Matchers.containsString("Neema Joseph")))  // overdue
                .andExpect(content().string(Matchers.containsString("Imani Kweka")))   // overdue
                .andExpect(content().string(Matchers.containsString("Halima Said")))   // due soon
                .andExpect(content().string(Matchers.not(Matchers.containsString("Khamis Ali")))); // paid a year ahead
        mvc.perform(get("/dashboard").with(user(me))).andExpect(status().isOk());

        // Demo accounts never send email, even if a tenant is given an address.
        long leaseId = jdbc.queryForObject("""
                SELECT l.id FROM leases l JOIN tenants t ON t.id = l.tenant_id
                WHERE l.landlord_id = ? AND t.full_name = 'Neema Joseph'""", Long.class, demo.getId());
        jdbc.update("UPDATE tenants SET email = 'someone@example.test' WHERE landlord_id = ? AND full_name = 'Neema Joseph'",
                demo.getId());
        var res = mvc.perform(post("/reminders/draft").with(user(me)).with(csrf()).param("leaseId", "" + leaseId)).andReturn();
        String reminder = res.getResponse().getRedirectedUrl();
        mvc.perform(get(reminder).with(user(me)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Send by email"))));
        mvc.perform(post(reminder).with(user(me)).with(csrf())
                        .param("bodySw", "Habari").param("bodyEn", "Hello").param("locale", "sw").param("action", "email"))
                .andExpect(flash().attribute("toastError", "mail.error.demo"));
        assertThat(CapturingMailer.sent).isEmpty();

        // Reset: changes are wiped, the data is refilled, and a blank password keeps the old one.
        mvc.perform(post("/tenants").with(user(me)).with(csrf())
                .param("fullName", "Extra Person").param("phone", "0700000999").param("preferredLocale", "sw"));
        mvc.perform(post("/admin/demo").with(user(boss)).with(csrf()).param("email", demoEmail).param("password", ""))
                .andExpect(flash().attribute("toast", "admin.demo.done"));
        assertDemoCounts(demo.getId());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reminders WHERE landlord_id = ?", Long.class, demo.getId()))
                .isZero();
        mvc.perform(post("/login").with(csrf()).param("email", demoEmail).param("password", "demo-password-1"))
                .andExpect(redirectedUrl("/dashboard"));
        assertThat(jdbc.queryForList("SELECT action FROM admin_audit WHERE target_landlord_id = ?", String.class,
                demo.getId())).containsExactly("DEMO_RESET", "DEMO_RESET");
    }

    @Test
    void aRealAccountCanNeverBeTurnedIntoTheDemo() throws Exception {
        mvc.perform(post("/tenants").with(user(alice)).with(csrf())
                .param("fullName", "Real Tenant").param("phone", "0700000998").param("preferredLocale", "sw"));
        mvc.perform(post("/admin/demo").with(user(boss)).with(csrf()).param("email", alice.email()).param("password", "whatever-123"))
                .andExpect(flash().attribute("toastError", "admin.demo.realAccount"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tenants WHERE landlord_id = ?", Long.class, alice.id()))
                .isEqualTo(1);
        mvc.perform(post("/login").with(csrf()).param("email", alice.email()).param("password", "secret-pass"))
                .andExpect(redirectedUrl("/dashboard")); // password unchanged
    }

    private void assertDemoCounts(long id) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM properties WHERE landlord_id = ?", Long.class, id)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM units WHERE landlord_id = ?", Long.class, id)).isEqualTo(13);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tenants WHERE landlord_id = ?", Long.class, id)).isEqualTo(11);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM leases WHERE landlord_id = ? AND status = 'ACTIVE'", Long.class, id))
                .isEqualTo(11);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments WHERE landlord_id = ?", Long.class, id)).isEqualTo(16);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM maintenance_requests WHERE landlord_id = ?", Long.class, id))
                .isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tenants WHERE landlord_id = ? AND email IS NOT NULL", Long.class, id))
                .isZero();
    }

    /** A monthly lease that started a month ago with nothing paid. */
    private long overdueLease(LandlordPrincipal owner) throws Exception {
        String block = "Block " + UUID.randomUUID();
        mvc.perform(post("/properties").with(user(owner)).with(csrf())
                .param("name", block).param("address", "Sinza").param("type", "APARTMENT"));
        long propertyId = jdbc.queryForObject("SELECT id FROM properties WHERE name = ?", Long.class, block);
        mvc.perform(post("/properties/" + propertyId + "/units").with(user(owner)).with(csrf()).param("label", "A1"));
        long unitId = jdbc.queryForObject("SELECT id FROM units WHERE property_id = ?", Long.class, propertyId);
        String phone = "07" + (10_000_000 + (int) (Math.random() * 89_999_999));
        mvc.perform(post("/tenants").with(user(owner)).with(csrf())
                .param("fullName", "Neema Joseph").param("phone", phone).param("preferredLocale", "sw"));
        long tenantId = jdbc.queryForObject("SELECT id FROM tenants WHERE phone = ?", Long.class, phone);
        LocalDate start = LocalDate.now(ClockConfig.EAT).minusMonths(1);
        mvc.perform(post("/leases").with(user(owner)).with(csrf())
                .param("unitId", "" + unitId).param("tenantId", "" + tenantId)
                .param("startDate", start.toString()).param("monthlyRent", "300000").param("cycleMonths", "1"));
        return jdbc.queryForObject("SELECT id FROM leases WHERE unit_id = ?", Long.class, unitId);
    }
}

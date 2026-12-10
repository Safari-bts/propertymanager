package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;
import com.brightsafari.propertymanager.security.RateLimiter;

/**
 * Sign-in limits, forgot password, the account page (password, devices, download, delete), consent at sign-up and
 * the browser security headers. Per-IP limits are on here, as in production.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, CapturingMailer.class})
@TestPropertySource(properties = "app.security.per-ip-limits=true")
class SecurityFlowTest {

    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");
    private static final String PASSWORD = "blue-mango-river";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired RateLimiter limiter;

    @BeforeEach
    void reset() {
        limiter.clearAll();
        CapturingMailer.reset();
    }

    private String newEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    /** Signs up, marks the email verified and signs in; returns the signed-in session. */
    private MockHttpSession landlord(String email) throws Exception {
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Neema Joseph").param("email", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/verify"));
        jdbc.update("update landlords set email_verified_at = now() where email = ?", email);
        limiter.clearAll(); // sign-ups count against the IP limit
        return signIn(email, PASSWORD);
    }

    private MockHttpSession signIn(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/login").with(csrf()).param("email", email).param("password", password))
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn().getRequest().getSession(false);
    }

    private Long idOf(String email) {
        return jdbc.queryForObject("select id from landlords where email = ?", Long.class, email);
    }

    private static String codeIn(Mail mail) {
        Matcher m = CODE.matcher(mail.text());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void fiveWrongPasswordsLockTheAccountForAWhileAndAResetLiftsIt() throws Exception {
        String email = newEmail();
        landlord(email);
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "not-it-" + i))
                    .andExpect(redirectedUrl("/login?error"));
        }
        // Even the right password is refused now, without being checked.
        mvc.perform(post("/login").with(csrf()).param("email", email.toUpperCase()).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?locked"));
        // An email with no account behaves the same, so the lock reveals nothing.
        String nobody = newEmail();
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/login").with(csrf()).param("email", nobody).param("password", "x" + i))
                    .andExpect(redirectedUrl("/login?error"));
        }
        mvc.perform(post("/login").with(csrf()).param("email", nobody).param("password", "x"))
                .andExpect(redirectedUrl("/login?locked"));

        // Resetting the password lifts the lock.
        mvc.perform(post("/forgot").with(csrf()).param("email", email));
        String code = codeIn(CapturingMailer.to(email).getLast());
        MockHttpSession resetSession = (MockHttpSession) mvc.perform(post("/forgot").with(csrf()).param("email", email))
                .andReturn().getRequest().getSession();
        mvc.perform(post("/forgot/code").session(resetSession).with(csrf())
                        .param("code", code).param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(redirectedUrl("/login?reset"));
        signIn(email, "new-green-door");
    }

    @Test
    void oneConnectionCanOnlyFailThirtyTimes() throws Exception {
        for (int i = 0; i < 30; i++) {
            mvc.perform(post("/login").with(csrf()).param("email", newEmail()).param("password", "guess"))
                    .andExpect(redirectedUrl("/login?error"));
        }
        mvc.perform(post("/login").with(csrf()).param("email", newEmail()).param("password", "guess"))
                .andExpect(redirectedUrl("/login?locked"));
    }

    @Test
    void forgotPasswordEmailsACodeThatSetsANewPasswordAndSignsOutOtherDevices() throws Exception {
        String email = newEmail();
        MockHttpSession oldDevice = landlord(email);
        CapturingMailer.reset();

        // An unknown email gets the same answer and no email.
        String unknown = newEmail();
        mvc.perform(post("/forgot").with(csrf()).param("email", unknown)).andExpect(redirectedUrl("/forgot/code"));
        assertThat(CapturingMailer.to(unknown)).isEmpty();

        MockHttpSession reset = (MockHttpSession) mvc.perform(post("/forgot").with(csrf()).param("email", email))
                .andExpect(redirectedUrl("/forgot/code"))
                .andReturn().getRequest().getSession();
        mvc.perform(get("/forgot/code").session(reset)).andExpect(status().isOk());
        List<Mail> mails = CapturingMailer.to(email);
        assertThat(mails).hasSize(1);
        String code = codeIn(mails.getFirst());
        // Only a hash of the code is stored.
        assertThat(jdbc.queryForObject("select code_hash from email_codes where landlord_id = ? and purpose = 'RESET'",
                String.class, idOf(email))).doesNotContain(code);
        // Asking again at once sends nothing more.
        mvc.perform(post("/forgot").with(csrf()).param("email", email));
        assertThat(CapturingMailer.to(email)).hasSize(1);

        mvc.perform(post("/forgot/code").session(reset).with(csrf())
                        .param("code", code).param("password", "1234567890").param("confirm", "1234567890"))
                .andExpect(flash().attribute("resetError", "v.passwordCommon"));
        mvc.perform(post("/forgot/code").session(reset).with(csrf())
                        .param("code", code).param("password", "new-green-door").param("confirm", "new-green-dor"))
                .andExpect(flash().attribute("resetError", "v.passwordMismatch"));
        String wrong = code.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/forgot/code").session(reset).with(csrf())
                        .param("code", wrong).param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(flash().attribute("resetError", "verify.wrong"));
        mvc.perform(post("/forgot/code").session(reset).with(csrf())
                        .param("code", code).param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(redirectedUrl("/login?reset"));
        // The code works once only.
        mvc.perform(post("/forgot/code").session(reset).with(csrf())
                .param("code", code).param("password", "other-green-door").param("confirm", "other-green-door"))
                .andExpect(redirectedUrl("/forgot"));

        // The device that was signed in is signed out on its next click; the old password no longer works.
        mvc.perform(get("/dashboard").session(oldDevice)).andExpect(redirectedUrl("/login?ended"));
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
        signIn(email, "new-green-door");
        assertThat(CapturingMailer.to(email).getLast().subject()).isEqualTo("Your password was changed");
    }

    @Test
    void signUpNeedsConsentAndAStrongPasswordAndRecordsTheConsent() throws Exception {
        String email = newEmail();
        mvc.perform(post("/signup").with(csrf())
                        .param("fullName", "Asha Mussa").param("email", email).param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("form", "acceptTerms", "AssertTrue"));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mussa").param("email", email).param("password", "qwertyuiop"))
                .andExpect(model().attributeHasFieldErrorCode("form", "password", "v.passwordCommon"));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mussa").param("email", email).param("password", "ashamussa-2026"))
                .andExpect(model().attributeHasFieldErrorCode("form", "password", "v.passwordPersonal"));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mussa").param("email", email).param("password", "short-pw"))
                .andExpect(model().attributeHasFieldErrorCode("form", "password", "Size"));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mussa").param("email", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/verify"));
        assertThat(jdbc.queryForObject("select terms_version from landlords where email = ?", String.class, email))
                .isEqualTo("2026-12b");
    }

    @Test
    void oneConnectionCanOnlyCreateFiveAccountsAnHour() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                            .param("fullName", "Test Person").param("email", newEmail()).param("password", PASSWORD))
                    .andExpect(redirectedUrl("/verify"));
        }
        String sixth = newEmail();
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Test Person").param("email", sixth).param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasErrors("form"));
        assertThat(jdbc.queryForObject("select count(*) from landlords where email = ?", Integer.class, sixth)).isZero();
    }

    @Test
    void changingThePasswordNeedsTheCurrentOneAndSignsOutOnlyOtherDevices() throws Exception {
        String email = newEmail();
        MockHttpSession phone = landlord(email);
        MockHttpSession laptop = signIn(email, PASSWORD);

        mvc.perform(post("/account/password").session(laptop).with(csrf())
                        .param("current", "wrong").param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(flash().attribute("passwordError", "account.wrongPassword"));
        mvc.perform(post("/account/password").session(laptop).with(csrf())
                        .param("current", PASSWORD).param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(redirectedUrl("/account"));

        mvc.perform(get("/account").session(laptop)).andExpect(status().isOk());
        mvc.perform(get("/dashboard").session(phone)).andExpect(redirectedUrl("/login?ended"));

        // "Sign out other devices" does the same without a new password.
        MockHttpSession tablet = signIn(email, "new-green-door");
        mvc.perform(post("/account/sessions").session(laptop).with(csrf())).andExpect(redirectedUrl("/account"));
        mvc.perform(get("/dashboard").session(laptop)).andExpect(status().isOk());
        mvc.perform(get("/dashboard").session(tablet)).andExpect(redirectedUrl("/login?ended"));
    }

    @Test
    void theDownloadHoldsOnlyMyRecordsAndNoPasswordHash() throws Exception {
        String me = newEmail();
        MockHttpSession session = landlord(me);
        String other = newEmail();
        landlord(other);
        jdbc.update("insert into tenants (landlord_id, full_name, phone) values (?, 'Rehema Mine', '0700000901')", idOf(me));
        jdbc.update("insert into tenants (landlord_id, full_name, phone) values (?, 'Juma Theirs', '0700000902')", idOf(other));

        byte[] file = mvc.perform(get("/account/export").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            StringBuilder all = new StringBuilder();
            for (Sheet sheet : wb) {
                sheet.forEach(row -> row.forEach(cell -> all.append(cell.toString()).append('|')));
            }
            assertThat(all.toString()).contains("Rehema Mine", me).doesNotContain("Juma Theirs", other, "bcrypt",
                    "password_hash");
        }
    }

    @Test
    void deletingTheAccountNeedsThePasswordAndTheWordAndRemovesEverything() throws Exception {
        String email = newEmail();
        MockHttpSession session = landlord(email);
        Long id = idOf(email);
        jdbc.update("insert into tenants (landlord_id, full_name, phone) values (?, 'Rehema Test', '0700000903')", id);
        CapturingMailer.reset();

        mvc.perform(post("/account/delete").session(session).with(csrf())
                        .param("password", PASSWORD).param("confirmWord", "yes"))
                .andExpect(flash().attribute("deleteError", "account.delete.typeWord"));
        mvc.perform(post("/account/delete").session(session).with(csrf())
                        .param("password", "wrong").param("confirmWord", "DELETE"))
                .andExpect(flash().attribute("deleteError", "account.wrongPassword"));
        assertThat(jdbc.queryForObject("select count(*) from landlords where id = ?", Integer.class, id)).isOne();

        mvc.perform(post("/account/delete").session(session).with(csrf())
                        .param("password", PASSWORD).param("confirmWord", "futa"))
                .andExpect(redirectedUrl("/login?deleted"));
        assertThat(jdbc.queryForObject("select count(*) from landlords where id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from tenants where landlord_id = ?", Integer.class, id)).isZero();
        assertThat(CapturingMailer.to(email).getLast().subject()).isEqualTo("Your account has been deleted");
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void demoAccountsCantChangeTheirPasswordOrBeDeleted() throws Exception {
        String email = newEmail();
        MockHttpSession session = landlord(email);
        jdbc.update("update landlords set is_demo = true where email = ?", email);
        mvc.perform(post("/account/delete").session(session).with(csrf())
                        .param("password", PASSWORD).param("confirmWord", "DELETE"))
                .andExpect(flash().attribute("deleteError", "account.demo"));
        mvc.perform(post("/account/password").session(session).with(csrf())
                        .param("current", PASSWORD).param("password", "new-green-door").param("confirm", "new-green-door"))
                .andExpect(flash().attribute("passwordError", "account.demo"));
        mvc.perform(post("/forgot").with(csrf()).param("email", email));
        assertThat(CapturingMailer.to(email)).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from landlords where email = ?", Integer.class, email)).isOne();
    }

    @Test
    void pagesSendBrowserSecurityHeadersAndThePublicLegalPagesWork() throws Exception {
        mvc.perform(get("/"))
                .andExpect(header().string("Content-Security-Policy", Matchers.containsString("object-src 'none'")))
                .andExpect(header().string("Content-Security-Policy", Matchers.containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", Matchers.containsString("camera=()")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"));
        mvc.perform(get("/privacy")).andExpect(status().isOk());
        mvc.perform(get("/terms").param("lang", "sw")).andExpect(status().isOk());
        mvc.perform(get("/forgot")).andExpect(status().isOk());
        mvc.perform(get("/account")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void noPricesAreShownAnywherePublic() throws Exception {
        mvc.perform(get("/pricing")).andExpect(redirectedUrl("/login"));
        for (String lang : new String[] {"en", "sw"}) {
            for (String page : new String[] {"/", "/signup", "/login", "/terms"}) {
                mvc.perform(get(page).param("lang", lang)).andExpect(status().isOk())
                        .andExpect(content().string(Matchers.not(Matchers.containsString("/pricing"))))
                        .andExpect(content().string(Matchers.not(Matchers.containsString("??"))));
            }
        }
    }
}

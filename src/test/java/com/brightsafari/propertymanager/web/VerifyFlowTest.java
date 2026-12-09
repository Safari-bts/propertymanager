package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;

/** Sign-up asks for a 6-digit code sent by email before the workspace opens. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, CapturingMailer.class})
class VerifyFlowTest {

    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    String email;
    MockHttpSession session;

    @BeforeEach
    void signUp() throws Exception {
        CapturingMailer.reset();
        email = UUID.randomUUID() + "@example.test";
        session = (MockHttpSession) mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mollel").param("email", email).param("password", "correct-horse"))
                .andExpect(redirectedUrl("/verify"))
                .andReturn().getRequest().getSession();
    }

    private String openVerifyPageAndReadCode() throws Exception {
        mvc.perform(get("/verify").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString(email)));
        List<Mail> mails = CapturingMailer.to(email);
        assertThat(mails).isNotEmpty();
        Mail mail = mails.getLast();
        Matcher m = CODE.matcher(mail.text());
        assertThat(m.find()).isTrue();
        assertThat(mail.subject()).contains(m.group(1));
        assertThat(mail.html()).contains(m.group(1));
        return m.group(1);
    }

    private Long landlordId() {
        return jdbc.queryForObject("select id from landlords where email = ?", Long.class, email);
    }

    @Test
    void theCodeFromTheEmailOpensTheWorkspace() throws Exception {
        // Until verified, the app sends them back to the code page.
        mvc.perform(get("/dashboard").session(session)).andExpect(redirectedUrl("/verify"));
        mvc.perform(get("/properties").session(session)).andExpect(redirectedUrl("/verify"));

        String code = openVerifyPageAndReadCode();
        // Opening the page again doesn't send another email while the code is still good.
        mvc.perform(get("/verify").session(session)).andExpect(status().isOk());
        assertThat(CapturingMailer.to(email)).hasSize(1);
        // Only a hash is stored.
        String stored = jdbc.queryForObject("select code_hash from email_codes where landlord_id = ?", String.class,
                landlordId());
        assertThat(stored).hasSize(64).doesNotContain(code);

        String wrong = code.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/verify").session(session).with(csrf()).param("code", wrong))
                .andExpect(redirectedUrl("/verify"))
                .andExpect(flash().attribute("codeError", "verify.wrong"));

        mvc.perform(post("/verify").session(session).with(csrf()).param("code", code.substring(0, 3) + " " + code.substring(3)))
                .andExpect(redirectedUrl("/dashboard"));
        mvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());
        mvc.perform(get("/verify").session(session)).andExpect(redirectedUrl("/dashboard"));
        assertThat(jdbc.queryForObject("select email_verified_at is not null from landlords where id = ?", Boolean.class,
                landlordId())).isTrue();

        // Signing in again later goes straight to the dashboard.
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "correct-horse"))
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void fiveWrongTriesUseUpTheCode() throws Exception {
        String code = openVerifyPageAndReadCode();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/verify").session(session).with(csrf()).param("code", wrong))
                    .andExpect(flash().attribute("codeError", "verify.wrong"));
        }
        mvc.perform(post("/verify").session(session).with(csrf()).param("code", wrong))
                .andExpect(flash().attribute("codeError", "verify.expired"));
        mvc.perform(post("/verify").session(session).with(csrf()).param("code", code))
                .andExpect(flash().attribute("codeError", "verify.expired"));
        mvc.perform(get("/dashboard").session(session)).andExpect(redirectedUrl("/verify"));
    }

    @Test
    void anExpiredCodeIsRefused() throws Exception {
        String code = openVerifyPageAndReadCode();
        jdbc.update("update email_codes set expires_at = now() - interval '1 minute' where landlord_id = ?", landlordId());
        mvc.perform(post("/verify").session(session).with(csrf()).param("code", code))
                .andExpect(flash().attribute("codeError", "verify.expired"));
    }

    @Test
    void aNewCodeCanBeRequestedOnceAMinuteAndReplacesTheOldOne() throws Exception {
        String first = openVerifyPageAndReadCode();
        mvc.perform(post("/verify/resend").session(session).with(csrf()))
                .andExpect(flash().attribute("toastError", "verify.tooSoon"));
        assertThat(CapturingMailer.to(email)).hasSize(1);

        jdbc.update("update email_codes set created_at = now() - interval '2 minutes' where landlord_id = ?", landlordId());
        mvc.perform(post("/verify/resend").session(session).with(csrf()))
                .andExpect(flash().attribute("toast", "verify.resent"));
        assertThat(CapturingMailer.to(email)).hasSize(2);
        Matcher m = CODE.matcher(CapturingMailer.to(email).getLast().text());
        assertThat(m.find()).isTrue();
        String second = m.group(1);

        if (!second.equals(first)) {
            mvc.perform(post("/verify").session(session).with(csrf()).param("code", first))
                    .andExpect(redirectedUrl("/verify"));
        }
        mvc.perform(post("/verify").session(session).with(csrf()).param("code", second))
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void whenTheEmailCannotBeSentThePageSaysWhy() throws Exception {
        CapturingMailer.failWith = "mail.error.domain";
        mvc.perform(get("/verify").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("sending domain isn")));
        // The failed send leaves no code behind, so a retry can send straight away.
        assertThat(jdbc.queryForObject("select count(*) from email_codes where landlord_id = ?", Long.class,
                landlordId())).isZero();
    }
}

package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.brightsafari.propertymanager.TestcontainersConfig;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AccountFlowTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private String email() {
        return UUID.randomUUID() + "@Example.test";
    }

    @Test
    void firstVisitOpensTheLandingPageInEnglish() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
        mvc.perform(get("/").param("lang", "sw"))
                .andExpect(status().isOk());
        mvc.perform(get("/language")).andExpect(redirectedUrl("/")); // old picker link goes home
    }

    @Test
    void signUpCreatesAccountWithHashedPasswordSignsInAndAsksForTheCode() throws Exception {
        String email = email();
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Asha Mollel").param("email", email).param("password", "correct-horse"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify")) // the email code comes next
                .andExpect(authenticated().withUsername(email.toLowerCase()));

        String hash = jdbc.queryForObject("select password_hash from landlords where email = ?", String.class,
                email.toLowerCase());
        assertThat(hash).startsWith("{bcrypt}").doesNotContain("correct-horse");
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        String email = email();
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                .param("fullName", "First").param("email", email).param("password", "password-1"));
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "Second").param("email", email.toUpperCase()).param("password", "password-2"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "v.emailTaken"));
    }

    @Test
    void invalidSignUpShowsFieldErrors() throws Exception {
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                        .param("fullName", "").param("email", "not-an-email").param("password", "short"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "fullName", "email", "password"))
                .andExpect(unauthenticated());
    }

    @Test
    void signInWorksWithCorrectPasswordOnly() throws Exception {
        String email = email();
        mvc.perform(post("/signup").with(csrf()).param("acceptTerms", "true")
                .param("fullName", "Juma Kileo").param("email", email).param("password", "right-password"));

        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "wrong-password"))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "right-password"))
                .andExpect(redirectedUrl("/dashboard"))
                .andExpect(authenticated());
    }

    @Test
    void formsWithoutCsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/signup").param("fullName", "X").param("email", email()).param("password", "password-1"))
                .andExpect(status().isForbidden());
    }
}

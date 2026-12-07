package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.hamcrest.Matchers;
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
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * The core security promise: one landlord can never see or change another landlord's records,
 * even by guessing ids in the URL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class LandlordIsolationTest {

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    LandlordPrincipal alice;
    LandlordPrincipal bob;

    @BeforeEach
    void twoLandlords() {
        alice = register("Alice Mwakyusa");
        bob = register("Bob Lyimo");
    }

    private LandlordPrincipal register(String name) {
        String email = UUID.randomUUID() + "@example.test";
        Landlord l = new Landlord(email, encoder.encode("secret-pass"), name, null, "en");
        l.markEmailVerified(java.time.Instant.now());
        return LandlordPrincipal.of(landlords.save(l));
    }

    private long createProperty(LandlordPrincipal owner, String name) throws Exception {
        mvc.perform(post("/properties").with(user(owner)).with(csrf())
                        .param("name", name).param("address", "Plot 7, Mbezi").param("type", "APARTMENT"))
                .andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select id from properties where name = ?", Long.class, name);
    }

    @Test
    void newRecordsAreStampedWithTheSignedInLandlord() throws Exception {
        String name = "Stamp " + UUID.randomUUID();
        createProperty(alice, name);
        Long owner = jdbc.queryForObject("select landlord_id from properties where name = ?", Long.class, name);
        assertThat(owner).isEqualTo(alice.id());
    }

    @Test
    void listsShowOnlyYourOwnProperties() throws Exception {
        String name = "Alice Court " + UUID.randomUUID();
        createProperty(alice, name);

        mvc.perform(get("/properties").with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString(name)));
        mvc.perform(get("/properties").with(user(bob)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.not(Matchers.containsString(name))));
    }

    @Test
    void anotherLandlordsPropertyIsNotFoundEvenByDirectId() throws Exception {
        long id = createProperty(alice, "Private " + UUID.randomUUID());

        mvc.perform(get("/properties/" + id).with(user(bob))).andExpect(status().isNotFound());
        mvc.perform(get("/properties/" + id + "/edit").with(user(bob))).andExpect(status().isNotFound());
        mvc.perform(post("/properties/" + id).with(user(bob)).with(csrf())
                        .param("name", "Hijacked").param("address", "x").param("type", "HOUSE"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/properties/" + id + "/delete").with(user(bob)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/properties/" + id + "/units").with(user(bob)).with(csrf()).param("label", "X1"))
                .andExpect(status().isNotFound());

        Integer stillThere = jdbc.queryForObject("select count(*) from properties where id = ? and name not like 'Hijacked'",
                Integer.class, id);
        assertThat(stillThere).isEqualTo(1);
    }

    @Test
    void anotherLandlordsTenantIsNotFound() throws Exception {
        String phone = "+255 700 " + (100000 + (int) (Math.random() * 899999));
        mvc.perform(post("/tenants").with(user(alice)).with(csrf())
                        .param("fullName", "Neema Joseph").param("phone", phone).param("preferredLocale", "sw"))
                .andExpect(status().is3xxRedirection());
        long id = jdbc.queryForObject("select id from tenants where phone = ?", Long.class, phone);

        mvc.perform(get("/tenants/" + id + "/edit").with(user(alice))).andExpect(status().isOk());
        mvc.perform(get("/tenants/" + id + "/edit").with(user(bob))).andExpect(status().isNotFound());
        // Bob's search box echoes his query, so check the result, not the phone number.
        mvc.perform(get("/tenants").with(user(bob)).param("q", phone))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Neema Joseph"))));
        mvc.perform(get("/tenants").with(user(alice)).param("q", phone))
                .andExpect(content().string(Matchers.containsString("Neema Joseph")));
    }

    @Test
    void signedOutVisitorsAreSentToSignIn() throws Exception {
        mvc.perform(get("/properties")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mvc.perform(get("/tenants")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection());
    }
}

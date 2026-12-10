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
import com.brightsafari.propertymanager.digest.DigestService;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.CapturingMailer;
import com.brightsafari.propertymanager.mail.Mail;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/** The landlord's own bills, and the morning email about rent, leases and bills. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, CapturingMailer.class})
class BillsAndDigestTest {

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired DigestService digests;

    LandlordPrincipal alice;
    LandlordPrincipal bob;
    final LocalDate today = LocalDate.now(ClockConfig.EAT);

    @BeforeEach
    void setUp() {
        CapturingMailer.reset();
        // Only this test's landlords count, whatever other tests left in the database.
        jdbc.update("update landlords set digest_enabled = false, digest_sent_on = null");
        alice = register("Alice Mwakyusa", "en");
        bob = register("Bob Lyimo", "sw");
    }

    @AfterEach
    void tearDown() {
        CapturingMailer.reset();
    }

    private LandlordPrincipal register(String name, String locale) {
        Landlord l = new Landlord(UUID.randomUUID() + "@example.test", encoder.encode("secret-pass"), name, null, locale);
        l.markEmailVerified(Instant.now());
        return LandlordPrincipal.of(landlords.save(l));
    }

    private long bill(LandlordPrincipal who, String title, LocalDate due, int repeat) throws Exception {
        mvc.perform(post("/bills").with(user(who)).with(csrf()).param("kind", "LAND_RENT").param("title", title)
                        .param("propertyId", "").param("amount", "200000").param("dueOn", due.toString())
                        .param("repeatMonths", "" + repeat)).andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select max(id) from bills where landlord_id = ?", Long.class, who.id());
    }

    private void pay(LandlordPrincipal who, long id, LocalDate due) throws Exception {
        mvc.perform(post("/bills/" + id + "/pay").with(user(who)).with(csrf()).param("dueOn", due.toString())
                .param("paidOn", today.toString()).param("amount", "200000").param("reference", "QX1"));
    }

    private LocalDate nextDue(long id) {
        return jdbc.queryForObject("select next_due_on from bills where id = ?", LocalDate.class, id);
    }

    private void newDay() {
        jdbc.update("update landlords set digest_checked_on = digest_checked_on - 1, digest_sent_on = digest_sent_on - 1");
    }

    @Test
    void payingAYearlyBillMovesItOnAYearAndADoubleClickCountsOnce() throws Exception {
        long id = bill(alice, "Plot 7 land rent", today, 12);
        for (String page : new String[] {"/bills", "/bills/" + id, "/bills/" + id + "/edit", "/bills/new"}) {
            for (String lang : new String[] {"en", "sw"}) {
                mvc.perform(get(page).param("lang", lang).with(user(alice))).andExpect(status().isOk())
                        .andExpect(content().string(not(containsString("??"))));
            }
        }
        mvc.perform(get("/dashboard").with(user(alice))).andExpect(content().string(containsString("Plot 7 land rent")))
                .andExpect(content().string(containsString("Due today")));
        pay(alice, id, today);
        pay(alice, id, today);
        assertThat(nextDue(id)).isEqualTo(today.plusYears(1));
        assertThat(jdbc.queryForObject("select count(*) from bill_payments where bill_id = ?", Integer.class, id)).isEqualTo(1);
        mvc.perform(get("/dashboard").with(user(alice))).andExpect(content().string(not(containsString("Plot 7 land rent"))));

        mvc.perform(post("/bills/" + id + "/undo").with(user(alice)).with(csrf()));
        assertThat(nextDue(id)).isEqualTo(today);
    }

    @Test
    void aBillDueOnThe31stReturnsToThe31stAndAOneOffBillFinishes() throws Exception {
        long monthly = bill(alice, "Loan", LocalDate.of(2026, 1, 31), 1);
        pay(alice, monthly, LocalDate.of(2026, 1, 31));
        assertThat(nextDue(monthly)).isEqualTo(LocalDate.of(2026, 2, 28));
        pay(alice, monthly, LocalDate.of(2026, 2, 28));
        assertThat(nextDue(monthly)).isEqualTo(LocalDate.of(2026, 3, 31));

        long once = bill(alice, "Survey fee", today, 0);
        pay(alice, once, today);
        assertThat(nextDue(once)).isNull();
        mvc.perform(get("/bills/" + once).with(user(alice))).andExpect(status().isOk());
        mvc.perform(post("/bills/" + once + "/delete").with(user(alice)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("select count(*) from bills where id = ?", Integer.class, once)).isZero();
    }

    @Test
    void anotherLandlordCannotSeeOrChangeABill() throws Exception {
        long id = bill(alice, "Private bill", today, 12);
        mvc.perform(get("/bills").with(user(bob))).andExpect(content().string(not(containsString("Private bill"))));
        mvc.perform(get("/bills/" + id).with(user(bob))).andExpect(status().isNotFound());
        for (String action : new String[] {"/delete", "/undo"}) {
            mvc.perform(post("/bills/" + id + action).with(user(bob)).with(csrf())).andExpect(status().isNotFound());
        }
        pay(bob, id, today);
        assertThat(nextDue(id)).isEqualTo(today);
    }

    @Test
    void theMorningEmailGoesOutOnceAndAgainOnlyWhenSomethingIsNew() throws Exception {
        bill(alice, "Land rent <b>", today.plusDays(5), 12);
        bill(alice, "Far away bill", today.plusDays(60), 12);
        bill(bob, "Pango la ardhi", today.minusDays(2), 12);

        assertThat(digests.sendAll()).isEqualTo(2);
        List<Mail> toAlice = CapturingMailer.to(alice.email());
        assertThat(toAlice).hasSize(1);
        assertThat(toAlice.get(0).subject()).isEqualTo("1 thing needs your attention today");
        assertThat(toAlice.get(0).text()).contains("Land rent <b>", "in 5 days").doesNotContain("Far away", "Pango");
        assertThat(toAlice.get(0).html()).contains("Land rent &lt;b&gt;");
        assertThat(CapturingMailer.to(bob.email()).get(0).text()).contains("imechelewa siku 2").doesNotContain("Land rent");

        assertThat(digests.sendAll()).isZero(); // same day
        newDay();
        assertThat(digests.sendAll()).isZero(); // nothing new
        newDay();
        bill(alice, "Insurance", today, 12);
        assertThat(digests.sendAll()).isEqualTo(1);
        assertThat(CapturingMailer.to(alice.email())).hasSize(2);
    }

    @Test
    void aFailedEmailIsTriedAgainTheNextDay() throws Exception {
        bill(alice, "Land rent", today, 12);
        CapturingMailer.failWith = "mail.error.down";
        assertThat(digests.sendAll()).isZero();
        CapturingMailer.failWith = null;
        assertThat(digests.sendAll()).isZero();
        newDay();
        assertThat(digests.sendAll()).isEqualTo(1);
    }

    @Test
    void rentAndEndingLeasesAreIncludedAndItCanBeSwitchedOff() throws Exception {
        long property = jdbc.queryForObject("insert into properties (landlord_id, name, address, property_type) "
                + "values (?, 'Sinza Block', 'Sinza', 'APARTMENT') returning id", Long.class, alice.id());
        mvc.perform(post("/properties/" + property + "/units").with(user(alice)).with(csrf())
                .param("label", "A1").param("defaultRent", "150000"));
        mvc.perform(post("/tenants").with(user(alice)).with(csrf()).param("fullName", "Neema Joseph")
                .param("phone", "0712345678").param("preferredLocale", "sw"));
        long unit = jdbc.queryForObject("select id from units where landlord_id = ?", Long.class, alice.id());
        long tenant = jdbc.queryForObject("select id from tenants where landlord_id = ?", Long.class, alice.id());
        mvc.perform(post("/leases").with(user(alice)).with(csrf()).param("unitId", "" + unit)
                .param("tenantId", "" + tenant).param("startDate", today.minusDays(40).toString())
                .param("endDate", today.plusDays(10).toString()).param("cycleMonths", "1"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/account/digest").with(user(alice)).with(csrf()).param("on", "false"));
        assertThat(digests.sendAll()).isZero();
        mvc.perform(get("/account").with(user(alice))).andExpect(content().string(containsString("Turn on")));

        mvc.perform(post("/account/digest").with(user(alice)).with(csrf()).param("on", "true"));
        assertThat(digests.sendAll()).isEqualTo(1);
        assertThat(CapturingMailer.to(alice.email()).get(0).text())
                .contains("Rent overdue", "Neema Joseph", "TZS 300,000", "40 days late", "the lease ends on");
        mvc.perform(get("/account/export").with(user(alice))).andExpect(status().isOk());
    }
}

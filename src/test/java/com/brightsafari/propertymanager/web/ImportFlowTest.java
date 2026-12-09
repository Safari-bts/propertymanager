package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.brightsafari.propertymanager.TestcontainersConfig;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.config.ClockConfig;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.importer.ExtractedPortfolio;
import com.brightsafari.propertymanager.importer.ImportDraft;
import com.brightsafari.propertymanager.importer.ImportRow;
import com.brightsafari.propertymanager.importer.PortfolioReader;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/** Upload → review → import, end to end, with Claude replaced by a fake. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, ImportFlowTest.FakeClaude.class})
class ImportFlowTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeClaude {
        static final AtomicReference<PortfolioReader.Input> lastInput = new AtomicReference<>();
        static volatile ExtractedPortfolio answer;

        @Bean
        @Primary
        PortfolioReader fakeReader() {
            return input -> {
                lastInput.set(input);
                return answer;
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
        FakeClaude.lastInput.set(null);
        FakeClaude.answer = null;
        alice = register("Alice Mwakyusa");
        bob = register("Bob Lyimo");
    }

    private LandlordPrincipal register(String name) {
        String email = UUID.randomUUID() + "@example.test";
        Landlord l = new Landlord(email, encoder.encode("secret-pass"), name, null, "en");
        l.markEmailVerified(java.time.Instant.now());
        return LandlordPrincipal.of(landlords.save(l));
    }

    private static String unique(String s) {
        return s + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String phone() {
        return "07" + (10_000_000 + (int) (Math.random() * 89_999_999));
    }

    private MockHttpSession upload(LandlordPrincipal who, String name, String body) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(multipart("/import").file(new MockMultipartFile("file", name, "text/csv",
                        body.getBytes(StandardCharsets.UTF_8))).with(user(who)).with(csrf()).session(session))
                .andExpect(redirectedUrl("/import/review"));
        return session;
    }

    /** Posts the review form exactly as the page would: every row, every field. */
    private MockHttpServletRequestBuilder reviewPost(LandlordPrincipal who, MockHttpSession session, String action) {
        ImportDraft draft = (ImportDraft) session.getAttribute(ImportController.DRAFT);
        MockHttpServletRequestBuilder req = post("/import/review").with(user(who)).with(csrf()).session(session)
                .param("action", action);
        List<ImportRow> rows = draft.getRows();
        for (int i = 0; i < rows.size(); i++) {
            ImportRow r = rows.get(i);
            String p = "rows[" + i + "].";
            if (r.isInclude()) {
                req.param(p + "include", "true");
            }
            req.param("_" + p + "include", "on")
                    .param(p + "cycleAssumed", String.valueOf(r.isCycleAssumed()))
                    .param(p + "property", r.getProperty()).param(p + "propertyType", r.getPropertyType())
                    .param(p + "address", r.getAddress()).param(p + "city", r.getCity())
                    .param(p + "space", r.getSpace()).param(p + "spaceType", r.getSpaceType())
                    .param(p + "rent", r.getRent()).param(p + "tenant", r.getTenant())
                    .param(p + "phone", r.getPhone()).param(p + "email", r.getEmail())
                    .param(p + "language", r.getLanguage()).param(p + "startDate", r.getStartDate())
                    .param(p + "cycle", r.getCycle()).param(p + "paidUntil", r.getPaidUntil())
                    .param(p + "amountPaid", r.getAmountPaid()).param(p + "lastPaidOn", r.getLastPaidOn())
                    .param(p + "method", r.getMethod()).param(p + "reference", r.getReference());
        }
        return req;
    }

    @Test
    void importsATemplateSpreadsheetEndToEnd() throws Exception {
        String plaza = unique("Kariakoo Plaza"), house = unique("Nyumba ya Tegeta");
        String asha = phone(), mary = phone();
        LocalDate start = today.minusMonths(7).withDayOfMonth(1);
        String csv = "Jengo,Aina ya jengo,Anwani,Chumba / fremu,Aina ya chumba,Kodi kwa mwezi (TZS),Jina la mpangaji,Simu,"
                + "Tarehe ya kuanza,Analipa kila (miezi),Amelipa hadi,Jumla aliyolipa (TZS),Amelipa kwa,Kumbukumbu\n"
                // Asha: paid 6 months from the start, so one month overdue now.
                + plaza + ",Fremu za biashara,Msimbazi,F1,Fremu,\"400,000\",Asha Test," + asha + ","
                + start + ",6," + start.plusMonths(6).minusDays(1) + ",,M-Pesa,QK12AB34CD\n"
                + ",,,F2,Fremu,350000,,,,,,,,\n" // vacant frame in the same building
                + house + ",Nyumba nzima,Tegeta,,,900000,Mary Test," + mary + "," + today.minusMonths(2) + ",12,,10800000,Benki,BANK-1\n";

        MockHttpSession session = upload(alice, "kumbukumbu.csv", csv);
        mvc.perform(get("/import/review").with(user(alice)).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Asha Test")))
                .andExpect(content().string(Matchers.containsString("Read directly from your spreadsheet")));

        mvc.perform(reviewPost(alice, session, "import"))
                .andExpect(redirectedUrl("/import"))
                .andExpect(flash().attributeExists("outcome"));
        assertThat(session.getAttribute(ImportController.DRAFT)).isNull();

        Long plazaId = jdbc.queryForObject("select id from properties where name = ?", Long.class, plaza);
        assertThat(jdbc.queryForObject("select property_type from properties where id = ?", String.class, plazaId)).isEqualTo("COMMERCIAL");
        assertThat(jdbc.queryForList("select label from units where property_id = ? order by label", String.class, plazaId))
                .containsExactly("F1", "F2");
        assertThat(jdbc.queryForObject("select count(*) from tenants where phone in (?, ?) and landlord_id = ?",
                Integer.class, asha, mary, alice.id())).isEqualTo(2);
        // Six months at 400,000 recorded as one opening payment with the method and reference given.
        assertThat(jdbc.queryForMap("""
                select p.amount, p.method, p.reference from payments p join leases l on l.id = p.lease_id
                join tenants t on t.id = l.tenant_id where t.phone = ?""", asha))
                .containsEntry("method", "MPESA").containsEntry("reference", "QK12AB34CD")
                .hasEntrySatisfying("amount", a -> assertThat(new java.math.BigDecimal(a.toString())).isEqualByComparingTo("2400000"));
        // The whole house takes its rent from the row.
        assertThat(jdbc.queryForObject("""
                select l.monthly_rent from leases l join tenants t on t.id = l.tenant_id where t.phone = ?""",
                java.math.BigDecimal.class, mary)).isEqualByComparingTo("900000");

        // The arrears show up straight away, and Bob sees none of it.
        mvc.perform(get("/leases").with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Asha Test")));
        mvc.perform(get("/leases").with(user(bob)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Asha Test"))));
        mvc.perform(get("/properties").with(user(bob)))
                .andExpect(content().string(Matchers.not(Matchers.containsString(plaza))));
    }

    @Test
    void problemsMustBeFixedOrSkippedAndNothingIsSavedUntilThen() throws Exception {
        String block = unique("Block D");
        String csv = "Property,Address,Room,Rent,Tenant,Phone,Start date\n"
                + block + ",Sinza,D1,150000,Neema Test," + phone() + ",01/10/2026\n"
                + block + ",,D2,150000,Juma Test,,01/10/2026\n"; // no phone
        MockHttpSession session = upload(alice, "tenants.csv", csv);

        mvc.perform(reviewPost(alice, session, "import"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Write the tenant&#39;s phone number.")))
                .andExpect(content().string(Matchers.containsString("Some rows still need fixing")));
        assertThat(jdbc.queryForObject("select count(*) from properties where name = ?", Integer.class, block)).isZero();

        // Untick the broken row; the edit is kept and the rest imports.
        ((ImportDraft) session.getAttribute(ImportController.DRAFT)).getRows().get(1).setInclude(false);
        mvc.perform(reviewPost(alice, session, "import")).andExpect(redirectedUrl("/import"));
        Long id = jdbc.queryForObject("select id from properties where name = ?", Long.class, block);
        assertThat(jdbc.queryForList("select label from units where property_id = ?", String.class, id)).containsExactly("D1");
    }

    @Test
    void aSpaceThatIsAlreadyLetIsNotLetTwice() throws Exception {
        String block = unique("Block E");
        String first = "Property,City,Room,Rent,Tenant,Phone,Start date\n" + block + ",Arusha,E1,150000,Asha Test," + phone() + ",01/10/2026\n";
        mvc.perform(reviewPost(alice, upload(alice, "a.csv", first), "import")).andExpect(redirectedUrl("/import"));

        String again = "Property,City,Room,Rent,Tenant,Phone,Start date\n" + block + ",Arusha,E1,150000,Peter Test," + phone() + ",01/11/2026\n";
        mvc.perform(reviewPost(alice, upload(alice, "b.csv", again), "import"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("already has a tenant")));
    }

    @Test
    void otherFilesAreReadByClaudeAndStillReviewed() throws Exception {
        String plaza = unique("Mwenge Plaza");
        FakeClaude.answer = new ExtractedPortfolio(List.of(new ExtractedPortfolio.Space(plaza, "COMMERCIAL", "Mwenge",
                "Dar es Salaam", "F1", "FRAME", "300000", "Zawadi Test", phone(), "", "", today.minusMonths(1).toString(),
                "3", "", "900000", today.minusMonths(1).toString(), "AIRTEL", "")), "One name was hard to read.");

        MockHttpSession session = new MockHttpSession();
        mvc.perform(multipart("/import").file(new MockMultipartFile("file", "daftari.pdf", "application/pdf",
                        "%PDF-1.4".getBytes(StandardCharsets.US_ASCII))).with(user(alice)).with(csrf()).session(session))
                .andExpect(redirectedUrl("/import/review"));
        assertThat(FakeClaude.lastInput.get().kind().name()).isEqualTo("PDF");

        mvc.perform(get("/import/review").with(user(alice)).session(session))
                .andExpect(content().string(Matchers.containsString("Read by Claude")))
                .andExpect(content().string(Matchers.containsString("One name was hard to read.")));
        mvc.perform(reviewPost(alice, session, "import")).andExpect(redirectedUrl("/import"));
        assertThat(jdbc.queryForObject("select count(*) from properties where name = ? and landlord_id = ?",
                Integer.class, plaza, alice.id())).isEqualTo(1);
    }

    @Test
    void cancellingSavesNothingAndTheTemplateDownloads() throws Exception {
        String block = unique("Block F");
        MockHttpSession session = upload(alice, "f.csv", "Property,Room,Rent\n" + block + ",F1,100000\n");
        mvc.perform(reviewPost(alice, session, "cancel")).andExpect(redirectedUrl("/import"));
        assertThat(session.getAttribute(ImportController.DRAFT)).isNull();
        assertThat(jdbc.queryForObject("select count(*) from properties where name = ?", Integer.class, block)).isZero();

        mvc.perform(get("/import/template").param("lang", "sw").with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", Matchers.containsString("kiolezo-property-manager.xlsx")));
        mvc.perform(get("/import").with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Upload your records")));
    }

    @Test
    void aBadFileIsExplainedOnThePage() throws Exception {
        mvc.perform(multipart("/import").file(new MockMultipartFile("file", "photo.heic", "image/heic", new byte[] {1}))
                        .with(user(alice)).with(csrf()))
                .andExpect(redirectedUrl("/import"))
                .andExpect(flash().attribute("importError", "import.err.type"));
    }
}

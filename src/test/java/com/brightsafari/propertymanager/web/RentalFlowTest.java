package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import com.brightsafari.propertymanager.config.ClockConfig;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * Day 3 end to end: Tanzanian property shapes (rooms, frames, whole houses), leases paid in advance,
 * payments, maintenance and the dashboard, plus isolation between landlords for all of them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class RentalFlowTest {

    @Autowired MockMvc mvc;
    @Autowired LandlordRepository landlords;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    LandlordPrincipal alice;
    LandlordPrincipal bob;
    final LocalDate today = LocalDate.now(ClockConfig.EAT);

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

    private long property(LandlordPrincipal owner, String type, String... extra) throws Exception {
        String name = type + " " + UUID.randomUUID();
        var req = post("/properties").with(user(owner)).with(csrf())
                .param("name", name).param("address", "Plot 7, Sinza").param("type", type);
        for (int i = 0; i < extra.length; i += 2) {
            req.param(extra[i], extra[i + 1]);
        }
        mvc.perform(req).andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select id from properties where name = ?", Long.class, name);
    }

    private long space(LandlordPrincipal owner, long propertyId, String label, String... extra) throws Exception {
        var req = post("/properties/" + propertyId + "/units").with(user(owner)).with(csrf()).param("label", label);
        for (int i = 0; i < extra.length; i += 2) {
            req.param(extra[i], extra[i + 1]);
        }
        mvc.perform(req).andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select id from units where property_id = ? and label = ?", Long.class, propertyId, label);
    }

    private long tenant(LandlordPrincipal owner, String name) throws Exception {
        String phone = "+255 7" + (10_000_000 + (int) (Math.random() * 89_999_999));
        mvc.perform(post("/tenants").with(user(owner)).with(csrf())
                .param("fullName", name).param("phone", phone).param("preferredLocale", "sw"))
                .andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select id from tenants where phone = ?", Long.class, phone);
    }

    private long lease(LandlordPrincipal owner, long unitId, long tenantId, String... extra) throws Exception {
        var req = post("/leases").with(user(owner)).with(csrf())
                .param("unitId", "" + unitId).param("tenantId", "" + tenantId)
                .param("startDate", today.toString()).param("cycleMonths", "6");
        for (int i = 0; i < extra.length; i += 2) {
            req.param(extra[i], extra[i + 1]);
        }
        mvc.perform(req).andExpect(status().is3xxRedirection());
        return jdbc.queryForObject("select id from leases where unit_id = ? and status = 'ACTIVE'", Long.class, unitId);
    }

    @Test
    void aWholeHouseGetsOneHiddenSpaceCarryingItsRent() throws Exception {
        long house = property(alice, "HOUSE", "houseRent", "900000", "houseBedrooms", "3");

        var row = jdbc.queryForMap("select kind, default_rent, bedrooms from units where property_id = ?", house);
        assertThat(row.get("kind")).isEqualTo("WHOLE");
        assertThat(((Number) row.get("default_rent")).longValue()).isEqualTo(900_000);

        mvc.perform(get("/properties/" + house).with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("TZS 900,000")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("/units\" "))));
        // No rooms or frames can be added to a whole house.
        mvc.perform(post("/properties/" + house + "/units").with(user(alice)).with(csrf()).param("label", "A1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void commercialPropertiesHoldFramesAndApartmentsHoldTypedRooms() throws Exception {
        long plaza = property(alice, "COMMERCIAL");
        space(alice, plaza, "F1", "sizeSqm", "24", "roomType", "SELF_CONTAINED", "defaultRent", "350000");
        var frame = jdbc.queryForMap("select kind, room_type, size_sqm from units where property_id = ?", plaza);
        assertThat(frame.get("kind")).isEqualTo("FRAME");
        assertThat(frame.get("room_type")).isNull(); // room type does not apply to a frame

        long block = property(alice, "APARTMENT");
        space(alice, block, "A1", "roomType", "ROOM_SITTING", "sizeSqm", "30");
        var room = jdbc.queryForMap("select kind, room_type, size_sqm from units where property_id = ?", block);
        assertThat(room.get("kind")).isEqualTo("ROOM");
        assertThat(room.get("room_type")).isEqualTo("ROOM_SITTING");
        assertThat(room.get("size_sqm")).isNull();
    }

    @Test
    void landIsLetByThePlot() throws Exception {
        long land = property(alice, "LAND");
        long plot = space(alice, land, "Plot 3", "sizeSqm", "600", "roomType", "SINGLE", "defaultRent", "200000");
        var row = jdbc.queryForMap("select kind, room_type, size_sqm from units where id = ?", plot);
        assertThat(row.get("kind")).isEqualTo("PLOT");
        assertThat(row.get("room_type")).isNull(); // room type does not apply to land
        assertThat(((Number) row.get("size_sqm")).intValue()).isEqualTo(600);

        long tenant = tenant(alice, "Juma Shamba");
        lease(alice, plot, tenant);
        mvc.perform(get("/properties/" + land).with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Plots")))
                .andExpect(content().string(Matchers.containsString("Juma Shamba")));
    }

    @Test
    void aPropertyWithRoomsCannotBecomeAWholeHouse() throws Exception {
        long block = property(alice, "APARTMENT");
        space(alice, block, "A1");
        mvc.perform(post("/properties/" + block).with(user(alice)).with(csrf())
                        .param("name", "Renamed").param("address", "x").param("type", "HOUSE"))
                .andExpect(status().isOk()) // form shown again with an error
                .andExpect(content().string(Matchers.containsString("don&#39;t fit this type")));
        assertThat(jdbc.queryForObject("select property_type from properties where id = ?", String.class, block))
                .isEqualTo("APARTMENT");
    }

    @Test
    void sixMonthsPaidUpfrontShowsAsPaidAheadAndFeedsTheDashboard() throws Exception {
        long plaza = property(alice, "COMMERCIAL");
        long frame = space(alice, plaza, "F2", "defaultRent", "500000");
        long neema = tenant(alice, "Neema Kileo");
        long id = lease(alice, frame, neema, "upfrontAmount", "3000000", "upfrontMethod", "MPESA", "upfrontReference", "QK7H2X9P1A");

        assertThat(jdbc.queryForObject("select monthly_rent from leases where id = ?", Long.class, id)).isEqualTo(500_000);
        assertThat(jdbc.queryForObject("select count(*) from payments where lease_id = ?", Integer.class, id)).isEqualTo(1);

        mvc.perform(get("/leases/" + id).with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Paid ahead")))
                .andExpect(content().string(Matchers.containsString("QK7H2X9P1A")));

        // Setup is complete, so the overview is the analytics dashboard, not the checklist.
        mvc.perform(get("/dashboard").with(user(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("TZS 3,000,000")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Set up your portfolio"))));
    }

    @Test
    void aBrandNewAccountSeesTheSetupChecklist() throws Exception {
        mvc.perform(get("/dashboard").with(user(bob)))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Set up your portfolio")));
    }

    @Test
    void aTenantWhoHasNotPaidIsOverdueUntilAPaymentIsRecorded() throws Exception {
        long block = property(alice, "APARTMENT");
        long room = space(alice, block, "B1", "defaultRent", "200000");
        long juma = tenant(alice, "Juma Mrema");
        long id = lease(alice, room, juma);

        mvc.perform(get("/leases/" + id).with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Overdue")));

        mvc.perform(post("/leases/" + id + "/payments").with(user(alice)).with(csrf())
                        .param("amount", "1200000").param("paidOn", today.toString()).param("method", "AIRTEL"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/leases/" + id).with(user(alice)))
                .andExpect(content().string(Matchers.containsString("Paid ahead")));
    }

    @Test
    void aSpaceCannotHaveTwoActiveLeases() throws Exception {
        long block = property(alice, "APARTMENT");
        long room = space(alice, block, "C1", "defaultRent", "150000");
        lease(alice, room, tenant(alice, "First Tenant"));
        long second = tenant(alice, "Second Tenant");

        mvc.perform(post("/leases").with(user(alice)).with(csrf())
                        .param("unitId", "" + room).param("tenantId", "" + second)
                        .param("startDate", today.toString()).param("cycleMonths", "6"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("already has an active lease")));
    }

    @Test
    void resolvingAnIssueRecordsWhenItWasFixed() throws Exception {
        long block = property(alice, "APARTMENT");
        long room = space(alice, block, "D1");
        String title = "Sink leaking " + UUID.randomUUID();
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf())
                        .param("unitId", "" + room).param("title", title).param("category", "PLUMBING")
                        .param("priority", "HIGH").param("status", "OPEN").param("reportedOn", today.toString()))
                .andExpect(status().is3xxRedirection());
        long id = jdbc.queryForObject("select id from maintenance_requests where title = ?", Long.class, title);

        mvc.perform(post("/maintenance/" + id).with(user(alice)).with(csrf())
                        .param("unitId", "" + room).param("title", title).param("category", "PLUMBING")
                        .param("priority", "HIGH").param("status", "RESOLVED").param("reportedOn", today.toString())
                        .param("cost", "45000"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("select resolved_on from maintenance_requests where id = ?", LocalDate.class, id))
                .isEqualTo(today);
    }

    @Test
    void leasesPaymentsAndIssuesAreInvisibleToOtherLandlords() throws Exception {
        long block = property(alice, "APARTMENT");
        long room = space(alice, block, "E1", "defaultRent", "300000");
        long lease = lease(alice, room, tenant(alice, "Private Tenant"));
        mvc.perform(post("/maintenance").with(user(alice)).with(csrf())
                        .param("unitId", "" + room).param("title", "Roof").param("category", "STRUCTURAL")
                        .param("priority", "LOW").param("status", "OPEN").param("reportedOn", today.toString()))
                .andExpect(status().is3xxRedirection());
        long issue = jdbc.queryForObject("select id from maintenance_requests where unit_id = ?", Long.class, room);

        mvc.perform(get("/leases/" + lease).with(user(bob))).andExpect(status().isNotFound());
        mvc.perform(post("/leases/" + lease + "/payments").with(user(bob)).with(csrf())
                        .param("amount", "1").param("paidOn", today.toString()).param("method", "CASH"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/leases/" + lease + "/end").with(user(bob)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/maintenance/" + issue + "/edit").with(user(bob))).andExpect(status().isNotFound());
        // Bob cannot lease Alice's room to his own tenant, or log an issue on it.
        long bobsTenant = tenant(bob, "Bob Tenant");
        mvc.perform(post("/leases").with(user(bob)).with(csrf())
                        .param("unitId", "" + room).param("tenantId", "" + bobsTenant)
                        .param("startDate", today.toString()).param("cycleMonths", "1"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/leases").with(user(bob)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Private Tenant"))));
        mvc.perform(get("/payments").with(user(bob)))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Private Tenant"))));

        assertThat(jdbc.queryForObject("select count(*) from payments where lease_id = ?", Integer.class, lease)).isZero();
        assertThat(jdbc.queryForObject("select status from leases where id = ?", String.class, lease)).isEqualTo("ACTIVE");
    }
}

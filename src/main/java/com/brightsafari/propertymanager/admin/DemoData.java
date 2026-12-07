package com.brightsafari.propertymanager.admin;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.MaintenanceCategory;
import com.brightsafari.propertymanager.domain.MaintenancePriority;
import com.brightsafari.propertymanager.domain.MaintenanceStatus;
import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.RoomType;
import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.MaintenanceService;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;
import com.brightsafari.propertymanager.web.form.LeaseForm;
import com.brightsafari.propertymanager.web.form.MaintenanceForm;
import com.brightsafari.propertymanager.web.form.PaymentForm;
import com.brightsafari.propertymanager.web.form.PropertyForm;
import com.brightsafari.propertymanager.web.form.TenantForm;
import com.brightsafari.propertymanager.web.form.UnitForm;

/**
 * A believable, entirely invented portfolio for the demo account: a commercial plaza let by the frame,
 * an apartment block let by the room and a whole house. Every date is relative to today, so there is always
 * a mix of tenants paid ahead, due soon and overdue.
 *
 * <p>Goes through the normal services, so the data follows the same rules as data typed in by a landlord.
 * Must run with the demo landlord signed in (see {@link DemoAccountService}). Phone numbers use the 0700 range,
 * which no Tanzanian network issues, so a "Open in WhatsApp" click can't reach a real person. No emails.
 */
@Component
public class DemoData {

    private final PropertyService properties;
    private final TenantService tenants;
    private final LeaseService leases;
    private final MaintenanceService maintenance;

    public DemoData(PropertyService properties, TenantService tenants, LeaseService leases,
                    MaintenanceService maintenance) {
        this.properties = properties;
        this.tenants = tenants;
        this.leases = leases;
        this.maintenance = maintenance;
    }

    @Transactional
    public void populate() {
        LocalDate t = leases.today();

        // ----- Sinza Plaza: shop frames -----
        Property plaza = property("Sinza Plaza", "Shekilango Road, Sinza", "Dar es Salaam", PropertyType.COMMERCIAL, null, null);
        Unit f1 = frame(plaza, "F1", 18, 450_000);
        Unit f2 = frame(plaza, "F2", 15, 400_000);
        Unit f3 = frame(plaza, "F3", 24, 500_000);
        Unit f4 = frame(plaza, "F4", 12, 350_000);
        Unit f5 = frame(plaza, "F5", 24, 600_000);
        frame(plaza, "F6", 12, 350_000); // vacant

        // ----- Mbezi Heights: rooms -----
        Property block = property("Mbezi Heights", "Mbezi Beach, off Bagamoyo Road", "Dar es Salaam", PropertyType.APARTMENT, null, null);
        Unit a1 = room(block, "A1", RoomType.SINGLE, 120_000);
        Unit a2 = room(block, "A2", RoomType.SELF_CONTAINED, 250_000);
        Unit a3 = room(block, "A3", RoomType.ROOM_SITTING, 350_000);
        Unit a4 = room(block, "A4", RoomType.SINGLE, 120_000);
        Unit a5 = room(block, "A5", RoomType.SELF_CONTAINED, 250_000);
        room(block, "A6", RoomType.ROOM_SITTING, 350_000); // vacant

        // ----- A whole house -----
        Property house = property("Nyumba ya Mikocheni", "Mikocheni B", "Dar es Salaam", PropertyType.HOUSE, 1_200_000, 3);
        Unit whole = properties.wholeSpace(house.getId());

        // ----- Tenants (invented) -----
        Tenant neema = tenant("Neema Joseph", "0700000101", "sw");
        Tenant baraka = tenant("Baraka Lyimo", "0700000102", "sw");
        Tenant halima = tenant("Halima Said", "0700000103", "sw");
        Tenant juma = tenant("Juma Kileo", "0700000104", "sw");
        Tenant zawadi = tenant("Zawadi Mushi", "0700000105", "en");
        Tenant rehema = tenant("Rehema Swai", "0700000106", "sw");
        Tenant imani = tenant("Imani Kweka", "0700000107", "sw");
        Tenant daudi = tenant("Daudi Massawe", "0700000108", "en");
        Tenant upendo = tenant("Upendo Mrema", "0700000109", "sw");
        Tenant khamis = tenant("Khamis Ali", "0700000110", "sw");
        Tenant grace = tenant("Grace Mwakalinga", "0700000111", "en");

        // ----- Leases and payments: a mix of paid ahead, due soon and overdue -----
        // Overdue about a month: paid one 6-month cycle when moving in, nothing since.
        lease(f1, neema, t.minusMonths(7), 6, 450_000, PaymentMethod.MPESA, "QK71HX2P9A");
        // Paid ahead: two quarterly payments.
        Lease l = lease(f2, baraka, t.minusMonths(4), 3, 400_000, PaymentMethod.TIGOPESA, "TP4L2M8Q1Z");
        pay(l, 1_200_000, t.minusDays(5), PaymentMethod.TIGOPESA, "TP9K3D7W2C");
        // Due within the month: a yearly lease nearly up.
        lease(f3, halima, t.minusMonths(12).plusDays(12), 12, 500_000, PaymentMethod.BANK, "BANK-0042188");
        // Overdue: monthly, paid the first month only.
        lease(f4, juma, t.minusMonths(2), 1, 350_000, PaymentMethod.CASH, null);
        // Due soon: half-yearly.
        lease(f5, zawadi, t.minusMonths(6).plusDays(20), 6, 600_000, PaymentMethod.BANK, "BANK-0042975");

        // Monthly, always on time.
        l = lease(a1, rehema, t.minusMonths(3).plusDays(6), 1, 120_000, PaymentMethod.MPESA, "QJ58TR1K0D");
        pay(l, 120_000, t.minusMonths(2).plusDays(6), PaymentMethod.MPESA, "QJ94PL2M7S");
        pay(l, 120_000, t.minusMonths(1).plusDays(5), PaymentMethod.MPESA, "QK13XN6B4F");
        // Overdue two months on a half-yearly cycle.
        lease(a2, imani, t.minusMonths(8), 6, 250_000, PaymentMethod.AIRTEL, "AM7720155831");
        // New tenant, paid six months upfront.
        lease(a3, daudi, t.minusDays(20), 6, 350_000, PaymentMethod.MPESA, "QL02VB5N8H");
        // Quarterly, second quarter paid, due again soon.
        l = lease(a4, upendo, t.minusMonths(6).plusDays(10), 3, 120_000, PaymentMethod.HALOPESA, "HP5530918");
        pay(l, 360_000, t.minusMonths(3).plusDays(12), PaymentMethod.HALOPESA, "HP6104472");
        // Paid a whole year ahead.
        lease(a5, khamis, t.minusMonths(2), 12, 250_000, PaymentMethod.BANK, "BANK-0043310");

        // The house: a year paid at move-in, renewed by bank transfer last month.
        l = lease(whole, grace, t.minusMonths(12).plusDays(3), 12, 1_200_000, PaymentMethod.BANK, "BANK-0039021");
        pay(l, 14_400_000, t.minusDays(25), PaymentMethod.BANK, "BANK-0043127");

        // ----- Repairs -----
        issue(f4, juma, "Roller shutter jammed", "The shutter only opens halfway.", MaintenanceCategory.STRUCTURAL,
                MaintenancePriority.HIGH, MaintenanceStatus.OPEN, t.minusDays(3), null, null);
        issue(a2, imani, "Kitchen sink leaking", "Water under the sink every morning.", MaintenanceCategory.PLUMBING,
                MaintenancePriority.MEDIUM, MaintenanceStatus.IN_PROGRESS, t.minusDays(6), null, null);
        issue(a1, rehema, "Socket not working", "The socket by the window has no power.", MaintenanceCategory.ELECTRICAL,
                MaintenancePriority.LOW, MaintenanceStatus.RESOLVED, t.minusDays(20), t.minusDays(15), 35_000);
        issue(whole, grace, "Water pump replaced", "The old pump burnt out.", MaintenanceCategory.PLUMBING,
                MaintenancePriority.URGENT, MaintenanceStatus.RESOLVED, t.minusDays(40), t.minusDays(38), 420_000);
    }

    private Property property(String name, String address, String city, PropertyType type, Integer houseRent,
                              Integer bedrooms) {
        PropertyForm f = new PropertyForm();
        f.setName(name);
        f.setAddress(address);
        f.setCity(city);
        f.setType(type);
        if (houseRent != null) {
            f.setHouseRent(money(houseRent));
            f.setHouseBedrooms(bedrooms);
        }
        return properties.create(f);
    }

    private Unit frame(Property p, String label, int sqm, int rent) {
        UnitForm f = new UnitForm();
        f.setLabel(label);
        f.setKind(SpaceKind.FRAME);
        f.setSizeSqm(BigDecimal.valueOf(sqm));
        f.setDefaultRent(money(rent));
        return properties.addUnit(p.getId(), f);
    }

    private Unit room(Property p, String label, RoomType type, int rent) {
        UnitForm f = new UnitForm();
        f.setLabel(label);
        f.setKind(SpaceKind.ROOM);
        f.setRoomType(type);
        f.setDefaultRent(money(rent));
        return properties.addUnit(p.getId(), f);
    }

    private Tenant tenant(String name, String phone, String locale) {
        TenantForm f = new TenantForm();
        f.setFullName(name);
        f.setPhone(phone);
        f.setPreferredLocale(locale);
        return tenants.create(f);
    }

    /** A lease whose first cycle was paid on the start date. */
    private Lease lease(Unit u, Tenant tenant, LocalDate start, int cycle, int rent, PaymentMethod method, String ref) {
        LeaseForm f = new LeaseForm();
        f.setUnitId(u.getId());
        f.setTenantId(tenant.getId());
        f.setStartDate(start);
        f.setMonthlyRent(money(rent));
        f.setCycleMonths(cycle);
        f.setDeposit(cycle == 1 ? money(rent) : null);
        f.setUpfrontAmount(money((long) rent * cycle));
        f.setUpfrontMethod(method);
        f.setUpfrontReference(ref);
        return leases.create(f);
    }

    private void pay(Lease l, long amount, LocalDate on, PaymentMethod method, String ref) {
        PaymentForm f = new PaymentForm();
        f.setAmount(money(amount));
        f.setPaidOn(on);
        f.setMethod(method);
        f.setReference(ref);
        leases.recordPayment(l.getId(), f);
    }

    private void issue(Unit u, Tenant reporter, String title, String description, MaintenanceCategory category,
                       MaintenancePriority priority, MaintenanceStatus status, LocalDate reported, LocalDate resolved,
                       Integer cost) {
        MaintenanceForm f = new MaintenanceForm();
        f.setUnitId(u.getId());
        f.setTenantId(reporter.getId());
        f.setTitle(title);
        f.setDescription(description);
        f.setCategory(category);
        f.setPriority(priority);
        f.setStatus(status);
        f.setReportedOn(reported);
        f.setResolvedOn(resolved);
        f.setCost(cost == null ? null : money(cost));
        maintenance.create(f);
    }

    private static BigDecimal money(long amount) {
        return BigDecimal.valueOf(amount);
    }
}

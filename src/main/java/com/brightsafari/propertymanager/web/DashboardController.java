package com.brightsafari.propertymanager.web;

import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.brightsafari.propertymanager.bills.BillService;
import com.brightsafari.propertymanager.dashboard.LiveDashboard;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;

/**
 * Signed-in home. A brand-new account sees the three setup steps; as soon as it has a property,
 * a space and a tenant (or any lease), the checklist is gone for good and the analytics take over.
 */
@Controller
public class DashboardController {

    private final PropertyService properties;
    private final TenantService tenants;
    private final LeaseService leases;
    private final LiveDashboard dashboard;
    private final BillService bills;

    public DashboardController(PropertyService properties, TenantService tenants, LeaseService leases,
                               LiveDashboard dashboard, BillService bills) {
        this.properties = properties;
        this.tenants = tenants;
        this.leases = leases;
        this.dashboard = dashboard;
        this.bills = bills;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model, Locale locale) {
        long propertyCount = properties.propertyCount();
        long unitCount = properties.unitCount();
        long tenantCount = tenants.count();
        boolean setupDone = (propertyCount > 0 && unitCount > 0 && tenantCount > 0) || !leases.list().isEmpty();

        model.addAttribute("billsDue", bills.needAttention());
        if (!setupDone) {
            model.addAttribute("propertyCount", propertyCount);
            model.addAttribute("unitCount", unitCount);
            model.addAttribute("tenantCount", tenantCount);
            return "dashboard/home";
        }
        model.addAttribute("d", dashboard.build(locale));
        return "dashboard/index";
    }
}

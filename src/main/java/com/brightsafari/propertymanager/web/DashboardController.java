package com.brightsafari.propertymanager.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;

/**
 * Signed-in home. Day 2: a getting-started view with real counts.
 * Day 3 replaces it with the analytical dashboard built from leases and payments.
 */
@Controller
public class DashboardController {

    private final PropertyService properties;
    private final TenantService tenants;

    public DashboardController(PropertyService properties, TenantService tenants) {
        this.properties = properties;
        this.tenants = tenants;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("propertyCount", properties.propertyCount());
        model.addAttribute("unitCount", properties.unitCount());
        model.addAttribute("tenantCount", tenants.count());
        return "dashboard/home";
    }
}

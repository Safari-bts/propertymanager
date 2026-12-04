package com.brightsafari.propertymanager.web;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.service.DashboardService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final DashboardService dashboardService;
    private final LandlordRepository landlordRepository;

    public DashboardController(DashboardService dashboardService, LandlordRepository landlordRepository) {
        this.dashboardService = dashboardService;
        this.landlordRepository = landlordRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Landlord landlord = landlordRepository.findByEmail(email).orElseThrow();

        // Java now handles all the data fetching and mapping
        model.addAttribute("landlord", landlord);
        model.addAttribute("properties", dashboardService.getRecentProperties());
        model.addAttribute("totalProperties", dashboardService.getTotalProperties());
        model.addAttribute("activeLeases", 0); // Will move to service in Phase 6
        model.addAttribute("monthlyRevenue", dashboardService.getFormattedRevenue());

        return "dashboard";
    }
}
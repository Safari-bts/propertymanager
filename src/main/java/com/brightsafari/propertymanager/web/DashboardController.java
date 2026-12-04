package com.brightsafari.propertymanager.web;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class DashboardController {

    private final PropertyRepository propertyRepository;
    private final LandlordRepository landlordRepository;

    public DashboardController(PropertyRepository propertyRepository, LandlordRepository landlordRepository) {
        this.propertyRepository = propertyRepository;
        this.landlordRepository = landlordRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Landlord landlord = landlordRepository.findByEmail(email).orElseThrow();
        
        // Hibernate automatically scopes this to the current landlord!
        List<Property> properties = propertyRepository.findAll();

        model.addAttribute("landlord", landlord);
        model.addAttribute("properties", properties);
        
        // Mocked stats for now (we'll wire these up to real data in Phase 6)
        model.addAttribute("totalProperties", properties.size());
        model.addAttribute("activeLeases", 0); 
        model.addAttribute("monthlyRevenue", "TZS 0");

        return "dashboard";
    }
}
package com.brightsafari.propertymanager.service;

import com.brightsafari.propertymanager.dto.PropertyDto;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DashboardService {

    private final PropertyRepository propertyRepository;

    public DashboardService(PropertyRepository propertyRepository) {
        this.propertyRepository = propertyRepository;
    }

    // Java handles all the stat calculation logic
    public int getTotalProperties() {
        return (int) propertyRepository.count();
    }

    public String getFormattedRevenue() {
        // In Phase 6, this will query the PaymentRepository
        // For now, return a mocked string, but the logic lives in Java!
        return "TZS 0";
    }

    public List<PropertyDto> getRecentProperties() {
        return propertyRepository.findAll().stream()
                .map(PropertyDto::from)
                .toList();
    }
}
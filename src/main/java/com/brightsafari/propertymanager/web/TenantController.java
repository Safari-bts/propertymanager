package com.brightsafari.propertymanager.web;

import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.repository.TenantRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/tenants")
public class TenantController {

    private final TenantRepository tenantRepository;

    public TenantController(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    // List all tenants
    @GetMapping
    public String listTenants(Model model) {
        model.addAttribute("tenants", tenantRepository.findAll());
        return "tenants/list";
    }

    // Show Add Form
    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("tenant", new Tenant());
        return "tenants/form";
    }

    // Show Edit Form
    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        Tenant tenant = tenantRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid tenant Id:" + id));
        model.addAttribute("tenant", tenant);
        return "tenants/form";
    }

    // Save Tenant
    @PostMapping("/save")
    public String saveTenant(@ModelAttribute("tenant") Tenant tenant) {
        tenantRepository.save(tenant);
        return "redirect:/tenants";
    }

    // Delete Tenant
    @PostMapping("/{id}/delete")
    public String deleteTenant(@PathVariable Long id) {
        tenantRepository.deleteById(id);
        return "redirect:/tenants";
    }
}
package com.brightsafari.propertymanager.web;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.domain.MaintenanceCategory;
import com.brightsafari.propertymanager.domain.MaintenancePriority;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.MaintenanceStatus;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.MaintenanceService;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;
import com.brightsafari.propertymanager.web.form.MaintenanceForm;

/** Maintenance requests (matengenezo): log an issue on a space and track it to resolution. */
@Controller
@RequestMapping("/maintenance")
public class MaintenanceController {

    private final MaintenanceService service;
    private final PropertyService properties;
    private final TenantService tenants;
    private final LeaseService leases;

    public MaintenanceController(MaintenanceService service, PropertyService properties, TenantService tenants,
                                 LeaseService leases) {
        this.service = service;
        this.properties = properties;
        this.tenants = tenants;
        this.leases = leases;
    }

    @ModelAttribute("categories") public MaintenanceCategory[] categories() { return MaintenanceCategory.values(); }
    @ModelAttribute("priorities") public MaintenancePriority[] priorities() { return MaintenancePriority.values(); }
    @ModelAttribute("statuses") public MaintenanceStatus[] statuses() { return MaintenanceStatus.values(); }

    @GetMapping
    public String list(@RequestParam(required = false) MaintenanceStatus status, Model model) {
        model.addAttribute("requests", service.list(status));
        model.addAttribute("filter", status);
        return "maintenance/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long unitId, Model model) {
        MaintenanceForm f = new MaintenanceForm();
        f.setUnitId(unitId);
        f.setReportedOn(leases.today());
        model.addAttribute("form", f);
        return formView(model);
    }

    private String formView(Model model) {
        model.addAttribute("spaces", properties.allSpaces());
        model.addAttribute("tenants", tenants.list(null));
        return "maintenance/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") MaintenanceForm form, BindingResult errors, Model model,
                         RedirectAttributes flash) {
        if (errors.hasErrors()) {
            return formView(model);
        }
        service.create(form);
        flash.addFlashAttribute("toast", "toast.maintCreated");
        return "redirect:/maintenance";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        MaintenanceRequest m = service.get(id);
        model.addAttribute("issue", m);
        model.addAttribute("form", MaintenanceForm.of(m));
        return formView(model);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") MaintenanceForm form,
                         BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("issue", service.get(id));
            return formView(model);
        }
        service.update(id, form);
        flash.addFlashAttribute("toast", "toast.saved");
        return "redirect:/maintenance";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        service.delete(id);
        flash.addFlashAttribute("toast", "toast.deleted");
        return "redirect:/maintenance";
    }
}

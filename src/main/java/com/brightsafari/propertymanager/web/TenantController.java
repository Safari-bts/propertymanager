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

import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;
import com.brightsafari.propertymanager.web.form.TenantForm;

/** Tenants (renters): list with search, add, edit, delete. */
@Controller
@RequestMapping("/tenants")
public class TenantController {

    private final TenantService service;

    public TenantController(TenantService service) {
        this.service = service;
    }

    @GetMapping
    public String list(@RequestParam(name = "q", required = false) String q, Model model) {
        model.addAttribute("tenants", service.list(q));
        model.addAttribute("q", q);
        return "tenants/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new TenantForm());
        return "tenants/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") TenantForm form, BindingResult errors, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            return "tenants/form";
        }
        service.create(form);
        flash.addFlashAttribute("toast", "toast.tenantCreated");
        return "redirect:/tenants";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("tenant", service.get(id));
        model.addAttribute("form", TenantForm.of(service.get(id)));
        return "tenants/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") TenantForm form, BindingResult errors,
                         Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("tenant", service.get(id));
            return "tenants/form";
        }
        service.update(id, form);
        flash.addFlashAttribute("toast", "toast.saved");
        return "redirect:/tenants";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        try {
            service.delete(id);
            flash.addFlashAttribute("toast", "toast.deleted");
        } catch (PropertyService.InUseException e) {
            flash.addFlashAttribute("toastError", "toast.tenantInUse");
        }
        return "redirect:/tenants";
    }
}

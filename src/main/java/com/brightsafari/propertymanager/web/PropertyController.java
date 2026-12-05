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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.web.form.PropertyForm;
import com.brightsafari.propertymanager.web.form.UnitForm;

/** Properties (list, add, edit, delete) and their units. */
@Controller
@RequestMapping("/properties")
public class PropertyController {

    private final PropertyService service;

    public PropertyController(PropertyService service) {
        this.service = service;
    }

    @ModelAttribute("types")
    public PropertyType[] types() {
        return PropertyType.values();
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("properties", service.list());
        return "properties/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new PropertyForm());
        return "properties/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") PropertyForm form, BindingResult errors, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            return "properties/form";
        }
        Property p = service.create(form);
        flash.addFlashAttribute("toast", "toast.propertyCreated");
        return "redirect:/properties/" + p.getId();
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("property", service.get(id));
        model.addAttribute("units", service.units(id));
        if (!model.containsAttribute("unitForm")) {
            model.addAttribute("unitForm", new UnitForm());
        }
        return "properties/detail";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        Property p = service.get(id);
        model.addAttribute("property", p);
        model.addAttribute("form", PropertyForm.of(p));
        return "properties/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") PropertyForm form, BindingResult errors,
                         Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("property", service.get(id));
            return "properties/form";
        }
        service.update(id, form);
        flash.addFlashAttribute("toast", "toast.saved");
        return "redirect:/properties/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        try {
            service.delete(id);
            flash.addFlashAttribute("toast", "toast.deleted");
            return "redirect:/properties";
        } catch (PropertyService.InUseException e) {
            flash.addFlashAttribute("toastError", "toast.propertyInUse");
            return "redirect:/properties/" + id;
        }
    }

    // ---------- Units ----------

    @PostMapping("/{id}/units")
    public String addUnit(@PathVariable Long id, @Valid @ModelAttribute("unitForm") UnitForm form, BindingResult errors,
                          Model model, RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            try {
                service.addUnit(id, form);
                flash.addFlashAttribute("toast", "toast.unitAdded");
                return "redirect:/properties/" + id;
            } catch (PropertyService.DuplicateUnitException e) {
                errors.rejectValue("label", "v.unitTaken");
            }
        }
        model.addAttribute("property", service.get(id));
        model.addAttribute("units", service.units(id));
        return "properties/detail";
    }

    @GetMapping("/{id}/units/{unitId}/edit")
    public String editUnit(@PathVariable Long id, @PathVariable Long unitId, Model model) {
        model.addAttribute("property", service.get(id));
        model.addAttribute("unit", service.unit(id, unitId));
        model.addAttribute("unitForm", UnitForm.of(service.unit(id, unitId)));
        return "properties/unit-form";
    }

    @PostMapping("/{id}/units/{unitId}")
    public String updateUnit(@PathVariable Long id, @PathVariable Long unitId,
                             @Valid @ModelAttribute("unitForm") UnitForm form, BindingResult errors,
                             Model model, RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            try {
                service.updateUnit(id, unitId, form);
                flash.addFlashAttribute("toast", "toast.saved");
                return "redirect:/properties/" + id;
            } catch (PropertyService.DuplicateUnitException e) {
                errors.rejectValue("label", "v.unitTaken");
            }
        }
        model.addAttribute("property", service.get(id));
        model.addAttribute("unit", service.unit(id, unitId));
        return "properties/unit-form";
    }

    @PostMapping("/{id}/units/{unitId}/delete")
    public String deleteUnit(@PathVariable Long id, @PathVariable Long unitId, RedirectAttributes flash) {
        try {
            service.deleteUnit(id, unitId);
            flash.addFlashAttribute("toast", "toast.deleted");
        } catch (PropertyService.InUseException e) {
            flash.addFlashAttribute("toastError", "toast.unitInUse");
        }
        return "redirect:/properties/" + id;
    }
}

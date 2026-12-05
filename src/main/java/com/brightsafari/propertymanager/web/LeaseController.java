package com.brightsafari.propertymanager.web;

import java.time.LocalDate;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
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

import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.RentStanding;
import com.brightsafari.propertymanager.service.TenantService;
import com.brightsafari.propertymanager.web.form.Amounts;
import com.brightsafari.propertymanager.web.form.LeaseForm;
import com.brightsafari.propertymanager.web.form.PaymentForm;

/** Leases (mikataba): who rents which space, for how much, and what they have paid. */
@Controller
@RequestMapping("/leases")
public class LeaseController {

    private final LeaseService leases;
    private final TenantService tenants;

    public LeaseController(LeaseService leases, TenantService tenants) {
        this.leases = leases;
        this.tenants = tenants;
    }

    @ModelAttribute("methods")
    public PaymentMethod[] methods() {
        return PaymentMethod.values();
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rows", leases.list());
        return "leases/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long unitId, @RequestParam(required = false) Long tenantId,
                          Model model) {
        LeaseForm form = new LeaseForm();
        form.setUnitId(unitId);
        form.setTenantId(tenantId);
        form.setStartDate(leases.today());
        model.addAttribute("form", form);
        return formView(form, model);
    }

    private String formView(LeaseForm form, Model model) {
        model.addAttribute("spaces", leases.vacantSpaces(form.getUnitId()));
        model.addAttribute("tenants", tenants.list(null));
        return "leases/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") LeaseForm form, BindingResult errors, Model model,
                         RedirectAttributes flash) {
        if (!errors.hasErrors()) {
            try {
                Lease lease = leases.create(form);
                flash.addFlashAttribute("toast", "toast.leaseCreated");
                return "redirect:/leases/" + lease.getId();
            } catch (LeaseService.SpaceTakenException e) {
                errors.rejectValue("unitId", "v.spaceTaken");
            } catch (LeaseService.MissingRentException e) {
                errors.rejectValue("monthlyRent", "v.rentNeeded");
            }
        }
        return formView(form, model);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Lease lease = leases.get(id);
        RentStanding standing = leases.standing(lease);
        if (!model.containsAttribute("paymentForm")) {
            PaymentForm pf = new PaymentForm();
            pf.setPaidOn(leases.today());
            pf.setAmount(Amounts.forInput(switch (standing.status()) {
                case OVERDUE -> standing.owed();
                case DUE_SOON -> standing.nextAmount();
                default -> lease.getCycleAmount();
            }));
            model.addAttribute("paymentForm", pf);
        }
        return detailView(lease, standing, model);
    }

    private String detailView(Lease lease, RentStanding standing, Model model) {
        model.addAttribute("lease", lease);
        model.addAttribute("standing", standing);
        model.addAttribute("payments", leases.payments(lease.getId()));
        model.addAttribute("today", leases.today());
        return "leases/detail";
    }

    @PostMapping("/{id}/payments")
    public String recordPayment(@PathVariable Long id, @Valid @ModelAttribute("paymentForm") PaymentForm form,
                                BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            Lease lease = leases.get(id);
            return detailView(lease, leases.standing(lease), model);
        }
        leases.recordPayment(id, form);
        flash.addFlashAttribute("toast", "toast.paymentRecorded");
        return "redirect:/leases/" + id;
    }

    @PostMapping("/{id}/payments/{paymentId}/delete")
    public String deletePayment(@PathVariable Long id, @PathVariable Long paymentId, RedirectAttributes flash) {
        leases.deletePayment(id, paymentId);
        flash.addFlashAttribute("toast", "toast.deleted");
        return "redirect:/leases/" + id;
    }

    @PostMapping("/{id}/end")
    public String end(@PathVariable Long id,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lastDay,
                      RedirectAttributes flash) {
        leases.end(id, lastDay);
        flash.addFlashAttribute("toast", "toast.leaseEnded");
        return "redirect:/leases/" + id;
    }
}

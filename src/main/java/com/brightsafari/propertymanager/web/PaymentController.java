package com.brightsafari.propertymanager.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.domain.Payment;
import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.web.form.PaymentForm;

/** Every payment received, and a quick way to record one against any active lease. */
@Controller
@RequestMapping("/payments")
public class PaymentController {

    private final LeaseService leases;
    private final Fmt fmt;

    public PaymentController(LeaseService leases, Fmt fmt) {
        this.leases = leases;
        this.fmt = fmt;
    }

    @ModelAttribute("methods")
    public PaymentMethod[] methods() {
        return PaymentMethod.values();
    }

    @GetMapping
    public String list(Model model) {
        List<Payment> all = leases.allPayments();
        YearMonth month = YearMonth.from(leases.today());
        BigDecimal thisMonth = all.stream().filter(p -> YearMonth.from(p.getPaidOn()).equals(month))
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        model.addAttribute("payments", all);
        model.addAttribute("thisMonth", fmt.money(thisMonth));
        return "payments/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long leaseId, Model model) {
        PaymentForm form = new PaymentForm();
        form.setLeaseId(leaseId);
        form.setPaidOn(leases.today());
        model.addAttribute("paymentForm", form);
        return formView(model);
    }

    private String formView(Model model) {
        model.addAttribute("rows", leases.active());
        return "payments/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("paymentForm") PaymentForm form, BindingResult errors, Model model,
                         RedirectAttributes flash) {
        if (form.getLeaseId() == null) {
            errors.rejectValue("leaseId", "v.required");
        }
        if (errors.hasErrors()) {
            return formView(model);
        }
        leases.recordPayment(form.getLeaseId(), form);
        flash.addFlashAttribute("toast", "toast.paymentRecorded");
        return "redirect:/payments";
    }

    /** Today's date for "this month" figures; exposed for the template. */
    @ModelAttribute("today")
    public LocalDate today() {
        return leases.today();
    }
}

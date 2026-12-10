package com.brightsafari.propertymanager.bills;

import java.math.BigDecimal;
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

import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.web.form.Amounts;

/** My bills: what the landlord owes others (land rent, property tax, insurance...). */
@Controller
@RequestMapping("/bills")
public class BillController {

    private static final BigDecimal MAX = new BigDecimal("999999999999");

    private final BillService bills;
    private final PropertyService properties;

    public BillController(BillService bills, PropertyService properties) {
        this.bills = bills;
        this.properties = properties;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rows", bills.list());
        return "bills/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new BillForm());
        return formView(model);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") BillForm form, BindingResult errors, Model model,
                         RedirectAttributes flash) {
        if (errors.hasErrors()) {
            return formView(model);
        }
        bills.create(form);
        flash.addFlashAttribute("toast", "bills.toast.added");
        return "redirect:/bills";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        BillService.BillRow row = bills.get(id);
        model.addAttribute("row", row);
        model.addAttribute("payments", bills.payments(id));
        model.addAttribute("today", bills.today());
        model.addAttribute("amount", Amounts.forInput(row.bill().getAmount()));
        return "bills/detail";
    }

    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        Bill b = bills.get(id).bill();
        model.addAttribute("bill", b);
        model.addAttribute("form", BillForm.of(b));
        return formView(model);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") BillForm form, BindingResult errors,
                         Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("bill", bills.get(id).bill());
            return formView(model);
        }
        bills.update(id, form);
        flash.addFlashAttribute("toast", "toast.saved");
        return "redirect:/bills/" + id;
    }

    @PostMapping("/{id}/pay")
    public String pay(@PathVariable Long id, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueOn,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paidOn,
                      @RequestParam(required = false) BigDecimal amount,
                      @RequestParam(defaultValue = "") String reference, RedirectAttributes flash) {
        if (paidOn == null || paidOn.isAfter(bills.today()) || amount == null || amount.signum() <= 0
                || amount.compareTo(MAX) > 0 || amount.scale() > 2 || reference.strip().length() > 60) {
            flash.addFlashAttribute("payError", "bills.payError");
            return "redirect:/bills/" + id;
        }
        if (bills.pay(id, dueOn, paidOn, amount, reference)) {
            flash.addFlashAttribute("toast", "bills.toast.paid");
        }
        return "redirect:/bills/" + id;
    }

    @PostMapping("/{id}/undo")
    public String undo(@PathVariable Long id, RedirectAttributes flash) {
        bills.undoLastPayment(id);
        flash.addFlashAttribute("toast", "bills.toast.undone");
        return "redirect:/bills/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        bills.delete(id);
        flash.addFlashAttribute("toast", "toast.deleted");
        return "redirect:/bills";
    }

    private String formView(Model model) {
        model.addAttribute("kinds", BillKind.values());
        model.addAttribute("properties", properties.list());
        return "bills/form";
    }
}

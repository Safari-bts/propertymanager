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

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.domain.ReminderTone;
import com.brightsafari.propertymanager.service.ReminderService;
import com.brightsafari.propertymanager.service.ReminderService.DraftResult;
import com.brightsafari.propertymanager.service.ReminderService.NoEmailException;
import com.brightsafari.propertymanager.service.ReminderService.NoTenantException;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.web.form.ReminderForm;

/**
 * Reminders (vikumbusho): Claude drafts, the landlord reviews, edits and sends from their own phone.
 */
@Controller
@RequestMapping("/reminders")
public class ReminderController {

    private final ReminderService service;
    private final Mailer mailer;
    private final LandlordRepository landlords;

    public ReminderController(ReminderService service, Mailer mailer, LandlordRepository landlords) {
        this.service = service;
        this.mailer = mailer;
        this.landlords = landlords;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("suggestions", service.suggestions());
        model.addAttribute("reminders", service.list());
        return "reminders/list";
    }

    /** Draft a new reminder for a lease or a maintenance issue, then open it for review. */
    @PostMapping("/draft")
    public String draft(@RequestParam(required = false) Long leaseId, @RequestParam(required = false) Long issueId,
                        @RequestParam(defaultValue = "FRIENDLY") ReminderTone tone, RedirectAttributes flash) {
        DraftResult result;
        try {
            if (leaseId != null) {
                result = service.draftForLease(leaseId, tone);
            } else if (issueId != null) {
                result = service.draftForIssue(issueId, tone);
            } else {
                return "redirect:/reminders";
            }
        } catch (NoTenantException e) {
            flash.addFlashAttribute("toastError", "reminder.noTenant");
            return "redirect:/maintenance/" + issueId + "/edit";
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("toastError", "reminder.leaseEnded");
            return "redirect:/leases/" + leaseId;
        }
        if (result.fallbackReasonKey() != null) {
            flash.addFlashAttribute("fallbackReason", result.fallbackReasonKey());
        }
        return "redirect:/reminders/" + result.reminder().getId();
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Reminder r = service.get(id);
        model.addAttribute("form", ReminderForm.of(r));
        return detailView(r, model);
    }

    private String detailView(Reminder r, Model model) {
        model.addAttribute("reminder", r);
        String phone = r.getTenant().getPhone();
        model.addAttribute("whatsappLink", SendLinks.whatsapp(phone, r.getBody()));
        model.addAttribute("smsLink", SendLinks.sms(phone, r.getBody()));
        String email = r.getTenant().getEmail();
        model.addAttribute("hasEmail", email != null && !email.isBlank());
        boolean demo = landlords.findById(r.getLandlordId()).map(Landlord::isDemo).orElse(false);
        model.addAttribute("emailLive", mailer.isLive() && !demo);
        return "reminders/detail";
    }

    /** Save edits; then with action=sent record that the landlord sent it, with action=email email it now. */
    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") ReminderForm form, BindingResult errors,
                         @RequestParam(defaultValue = "save") String action, Model model, RedirectAttributes flash) {
        Reminder r = service.get(id);
        if (r.isSent()) {
            return "redirect:/reminders/" + id;
        }
        if (errors.hasErrors()) {
            return detailView(r, model);
        }
        service.edit(id, form.getBodyEn(), form.getBodySw(), form.getLocale());
        if ("sent".equals(action)) {
            service.markSent(id);
            flash.addFlashAttribute("toast", "toast.reminderSent");
        } else if ("email".equals(action)) {
            try {
                service.sendByEmail(id);
                flash.addFlashAttribute("toast", "toast.reminderEmailed");
            } catch (NoEmailException e) {
                flash.addFlashAttribute("toastError", "reminder.email.none");
            } catch (MailFailedException e) {
                flash.addFlashAttribute("toastError", e.getReasonKey());
            }
        } else {
            flash.addFlashAttribute("toast", "toast.saved");
        }
        return "redirect:/reminders/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        service.delete(id);
        flash.addFlashAttribute("toast", "toast.deleted");
        return "redirect:/reminders";
    }
}

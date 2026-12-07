package com.brightsafari.propertymanager.admin;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.mail.MailFailedException;

/** The admin centre (ADMIN role only, enforced in SecurityConfig). */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final AdminService admin;
    private final AppSettings settings;

    public AdminController(AdminService admin, AppSettings settings) {
        this.admin = admin;
        this.settings = settings;
    }

    @GetMapping
    public String overview(Model model) {
        model.addAttribute("o", admin.overview());
        model.addAttribute("tab", "overview");
        model.addAttribute("perDay", AdminService.EMAILS_PER_DAY);
        model.addAttribute("perMonth", AdminService.EMAILS_PER_MONTH);
        return "admin/overview";
    }

    @GetMapping("/landlords")
    public String landlords(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "all") String show,
                            Model model) {
        model.addAttribute("rows", admin.landlords(q, show, 200));
        model.addAttribute("q", q);
        model.addAttribute("show", show);
        model.addAttribute("tab", "landlords");
        return "admin/landlords";
    }

    @GetMapping("/landlords/{id}")
    public String landlord(@PathVariable long id, Model model) {
        model.addAttribute("d", admin.landlord(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("tab", "landlords");
        return "admin/landlord";
    }

    @PostMapping("/landlords/{id}/suspend")
    public String suspend(@AuthenticationPrincipal LandlordPrincipal me, @PathVariable long id,
                          @RequestParam(defaultValue = "") String reason, RedirectAttributes flash) {
        return act(id, flash, "admin.toast.suspended", () -> admin.suspend(me, id, reason));
    }

    @PostMapping("/landlords/{id}/reactivate")
    public String reactivate(@AuthenticationPrincipal LandlordPrincipal me, @PathVariable long id, RedirectAttributes flash) {
        return act(id, flash, "admin.toast.reactivated", () -> admin.reactivate(me, id));
    }

    @PostMapping("/landlords/{id}/verify")
    public String verify(@AuthenticationPrincipal LandlordPrincipal me, @PathVariable long id, RedirectAttributes flash) {
        return act(id, flash, "admin.toast.verified", () -> admin.markVerified(me, id));
    }

    @PostMapping("/landlords/{id}/send-code")
    public String sendCode(@AuthenticationPrincipal LandlordPrincipal me, @PathVariable long id, RedirectAttributes flash) {
        try {
            boolean sent = admin.sendCode(me, id);
            flash.addFlashAttribute(sent ? "toast" : "toastError", sent ? "admin.toast.codeSent" : "verify.tooSoon");
        } catch (MailFailedException e) {
            flash.addFlashAttribute("toastError", e.getReasonKey());
        } catch (AdminRuleException e) {
            flash.addFlashAttribute("toastError", e.getReasonKey());
        }
        return "redirect:/admin/landlords/" + id;
    }

    @GetMapping("/system")
    public String system(Model model) {
        model.addAttribute("s", admin.system());
        model.addAttribute("signupsOpen", settings.signupsOpen());
        model.addAttribute("aiEnabled", settings.aiEnabled());
        model.addAttribute("announcementEn", settings.announcementEn());
        model.addAttribute("announcementSw", settings.announcementSw());
        model.addAttribute("tab", "system");
        return "admin/system";
    }

    @PostMapping("/settings")
    public String saveSettings(@AuthenticationPrincipal LandlordPrincipal me,
                               @RequestParam(defaultValue = "false") boolean signupsOpen,
                               @RequestParam(defaultValue = "false") boolean aiEnabled,
                               @RequestParam(defaultValue = "") String announcementEn,
                               @RequestParam(defaultValue = "") String announcementSw, RedirectAttributes flash) {
        if (announcementEn.length() > 300 || announcementSw.length() > 300) {
            flash.addFlashAttribute("toastError", "admin.settings.tooLong");
            return "redirect:/admin/system";
        }
        admin.saveSettings(me, signupsOpen, aiEnabled, announcementEn, announcementSw);
        flash.addFlashAttribute("toast", "toast.saved");
        return "redirect:/admin/system";
    }

    @GetMapping("/activity")
    public String activity(Model model) {
        model.addAttribute("log", admin.audit(null, 200));
        model.addAttribute("tab", "activity");
        return "admin/activity";
    }

    private String act(long id, RedirectAttributes flash, String okKey, Runnable action) {
        try {
            action.run();
            flash.addFlashAttribute("toast", okKey);
        } catch (AdminRuleException e) {
            flash.addFlashAttribute("toastError", e.getReasonKey());
        }
        return "redirect:/admin/landlords/" + id;
    }
}

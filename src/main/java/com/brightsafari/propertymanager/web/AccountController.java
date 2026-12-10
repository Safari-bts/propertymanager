package com.brightsafari.propertymanager.web;

import java.time.LocalDate;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.AccountService;
import com.brightsafari.propertymanager.account.AccountService.Change;
import com.brightsafari.propertymanager.account.DataExport;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.account.PasswordPolicy;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/** "My account": change the password, sign out other devices, download all data, delete the account. */
@Controller
@RequestMapping("/account")
public class AccountController {

    private final AccountService accounts;
    private final DataExport export;
    private final LandlordRepository landlords;

    public AccountController(AccountService accounts, DataExport export, LandlordRepository landlords) {
        this.accounts = accounts;
        this.export = export;
        this.landlords = landlords;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal LandlordPrincipal me, Model model) {
        model.addAttribute("account", landlords.findById(me.id()).orElseThrow());
        return "account/index";
    }

    @PostMapping("/password")
    public String changePassword(@AuthenticationPrincipal LandlordPrincipal me,
                                 @RequestParam(defaultValue = "") String current,
                                 @RequestParam(defaultValue = "") String password,
                                 @RequestParam(defaultValue = "") String confirm,
                                 HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        String problem = !password.equals(confirm) ? "v.passwordMismatch"
                : PasswordPolicy.problem(password, me.email(), me.fullName());
        if (problem != null) {
            flash.addFlashAttribute("passwordError", problem);
            return "redirect:/account#password";
        }
        Change result = accounts.changePassword(me.id(), current, password);
        if (result != Change.DONE) {
            flash.addFlashAttribute("passwordError", result == Change.DEMO ? "account.demo" : "account.wrongPassword");
            return "redirect:/account#password";
        }
        // Other devices are signed out; this one stays signed in with the new stamp.
        SignedInSession.replace(me.withStamp(accounts.stampOf(me.id())), request, response);
        flash.addFlashAttribute("toast", "account.passwordChanged");
        return "redirect:/account";
    }

    @PostMapping("/sessions")
    public String signOutOthers(@AuthenticationPrincipal LandlordPrincipal me, HttpServletRequest request,
                                HttpServletResponse response, RedirectAttributes flash) {
        int stamp = accounts.endAllSessions(me.id());
        SignedInSession.replace(me.withStamp(stamp), request, response);
        flash.addFlashAttribute("toast", "account.othersSignedOut");
        return "redirect:/account";
    }

    @PostMapping("/digest")
    public String digest(@AuthenticationPrincipal LandlordPrincipal me, @RequestParam boolean on,
                         RedirectAttributes flash) {
        accounts.setDigest(me.id(), on);
        flash.addFlashAttribute("toast", on ? "account.emails.nowOn" : "account.emails.nowOff");
        return "redirect:/account";
    }

    @PostMapping("/tenant-reminders")
    public String tenantReminders(@AuthenticationPrincipal LandlordPrincipal me, @RequestParam boolean on,
                                  RedirectAttributes flash) {
        accounts.setTenantReminders(me.id(), on);
        flash.addFlashAttribute("toast", on ? "account.auto.nowOn" : "account.auto.nowOff");
        return "redirect:/account";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal LandlordPrincipal me) {
        String name = "property-manager-data-" + LocalDate.now() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(export.workbook(me.id()));
    }

    @PostMapping("/delete")
    public String delete(@AuthenticationPrincipal LandlordPrincipal me, @RequestParam(defaultValue = "") String password,
                         @RequestParam(defaultValue = "") String confirmWord, HttpServletRequest request,
                         RedirectAttributes flash) {
        String word = confirmWord.trim().toUpperCase();
        if (!word.equals("DELETE") && !word.equals("FUTA")) {
            flash.addFlashAttribute("deleteError", "account.delete.typeWord");
            return "redirect:/account#delete";
        }
        Change result = accounts.deleteAccount(me.id(), password);
        if (result != Change.DONE) {
            flash.addFlashAttribute("deleteError", result == Change.DEMO ? "account.demo" : "account.wrongPassword");
            return "redirect:/account#delete";
        }
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return "redirect:/login?deleted";
    }
}

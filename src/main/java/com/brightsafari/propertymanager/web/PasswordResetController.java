package com.brightsafari.propertymanager.web;

import java.time.Duration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.account.PasswordPolicy;
import com.brightsafari.propertymanager.account.PasswordResetService;
import com.brightsafari.propertymanager.account.PasswordResetService.Result;
import com.brightsafari.propertymanager.security.RateLimiter;

/** "Forgot password?": ask for a code by email, then enter it with a new password. */
@Controller
@RequestMapping("/forgot")
public class PasswordResetController {

    static final String EMAIL = "resetEmail";

    private final PasswordResetService resets;
    private final RateLimiter limiter;
    private final boolean perIp;

    public PasswordResetController(PasswordResetService resets, RateLimiter limiter,
                                   @Value("${app.security.per-ip-limits:true}") boolean perIp) {
        this.resets = resets;
        this.limiter = limiter;
        this.perIp = perIp;
    }

    @GetMapping
    public String start(@AuthenticationPrincipal LandlordPrincipal me) {
        return me != null ? "redirect:/account" : "auth/forgot";
    }

    @PostMapping
    public String send(@RequestParam(defaultValue = "") String email, HttpServletRequest request,
                       HttpSession session, RedirectAttributes flash) {
        String clean = email.trim();
        if (clean.isEmpty() || clean.length() > 150 || !clean.contains("@")) {
            flash.addFlashAttribute("resetError", "v.email");
            return "redirect:/forgot";
        }
        if (perIp && !limiter.tryAcquire("forgot:ip:" + request.getRemoteAddr(), 10, Duration.ofHours(1))) {
            flash.addFlashAttribute("resetError", "auth.tooMany");
            return "redirect:/forgot";
        }
        resets.requestCode(clean);
        session.setAttribute(EMAIL, clean);
        return "redirect:/forgot/code";
    }

    @GetMapping("/code")
    public String codePage(HttpSession session, Model model) {
        Object email = session.getAttribute(EMAIL);
        if (email == null) {
            return "redirect:/forgot";
        }
        model.addAttribute("email", email);
        return "auth/reset";
    }

    @PostMapping("/code")
    public String reset(@RequestParam(defaultValue = "") String code, @RequestParam(defaultValue = "") String password,
                        @RequestParam(defaultValue = "") String confirm, HttpSession session,
                        RedirectAttributes flash) {
        String email = (String) session.getAttribute(EMAIL);
        if (email == null) {
            return "redirect:/forgot";
        }
        String problem = !password.equals(confirm) ? "v.passwordMismatch" : PasswordPolicy.problem(password, email, null);
        if (problem != null) {
            flash.addFlashAttribute("resetError", problem);
            return "redirect:/forgot/code";
        }
        Result result = resets.reset(email, code, password);
        if (result != Result.DONE) {
            flash.addFlashAttribute("resetError", result == Result.WRONG ? "verify.wrong" : "reset.expired");
            return "redirect:/forgot/code";
        }
        session.removeAttribute(EMAIL);
        return "redirect:/login?reset";
    }
}

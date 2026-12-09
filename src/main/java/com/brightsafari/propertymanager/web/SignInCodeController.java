package com.brightsafari.propertymanager.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.account.SignInCodeService;
import com.brightsafari.propertymanager.account.SignInCodeService.Result;
import com.brightsafari.propertymanager.account.SignInCodeService.Sent;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;

/** Two-step sign-in for admins: the code emailed after the password. */
@Controller
@RequestMapping("/signin-code")
public class SignInCodeController {

    private final SignInCodeService codes;
    private final Mailer mailer;

    public SignInCodeController(SignInCodeService codes, Mailer mailer) {
        this.codes = codes;
        this.mailer = mailer;
    }

    @GetMapping
    public String page(@AuthenticationPrincipal LandlordPrincipal me, Model model) {
        if (!me.needsSecondStep()) {
            return "redirect:/dashboard";
        }
        if (!codes.hasActiveCode(me.id())) {
            try {
                Sent sent = codes.sendCode(me.id());
                if (sent == Sent.DAILY_LIMIT) {
                    model.addAttribute("mailError", "signinCode.dailyLimit");
                }
            } catch (MailFailedException e) {
                model.addAttribute("mailError", e.getReasonKey());
            }
        }
        model.addAttribute("email", me.email());
        model.addAttribute("logOnly", !mailer.isLive());
        return "auth/signin-code";
    }

    @PostMapping
    public String check(@AuthenticationPrincipal LandlordPrincipal me, @RequestParam(defaultValue = "") String code,
                        HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        if (!me.needsSecondStep()) {
            return "redirect:/dashboard";
        }
        Result result = codes.check(me.id(), code);
        if (result != Result.DONE) {
            flash.addFlashAttribute("codeError", result == Result.WRONG ? "verify.wrong" : "verify.expired");
            return "redirect:/signin-code";
        }
        SignedInSession.replace(me.withSecondStep(), request, response);
        return "redirect:/dashboard";
    }

    @PostMapping("/resend")
    public String resend(@AuthenticationPrincipal LandlordPrincipal me, RedirectAttributes flash) {
        try {
            Sent sent = codes.sendCode(me.id());
            flash.addFlashAttribute(sent == Sent.SENT ? "toast" : "toastError", switch (sent) {
                case SENT -> "verify.resent";
                case TOO_SOON -> "verify.tooSoon";
                case DAILY_LIMIT -> "signinCode.dailyLimit";
            });
        } catch (MailFailedException e) {
            flash.addFlashAttribute("toastError", e.getReasonKey());
        }
        return "redirect:/signin-code";
    }
}

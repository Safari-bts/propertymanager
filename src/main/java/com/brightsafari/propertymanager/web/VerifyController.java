package com.brightsafari.propertymanager.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.EmailVerificationService;
import com.brightsafari.propertymanager.account.EmailVerificationService.Result;
import com.brightsafari.propertymanager.account.EmailVerificationService.Sent;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;

/** "Check your email": the landlord enters the 6-digit code sent after sign-up. */
@Controller
@RequestMapping("/verify")
public class VerifyController {

    private final EmailVerificationService verification;
    private final Mailer mailer;
    private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    public VerifyController(EmailVerificationService verification, Mailer mailer) {
        this.verification = verification;
        this.mailer = mailer;
    }

    /** Shows the code form, emailing a code first if there is no usable one (e.g. after signing in later). */
    @GetMapping
    public String page(@AuthenticationPrincipal LandlordPrincipal me, Model model) {
        if (me.verified()) {
            return "redirect:/dashboard";
        }
        if (!verification.hasActiveCode(me.id())) {
            try {
                verification.sendCode(me.id());
            } catch (MailFailedException e) {
                model.addAttribute("mailError", e.getReasonKey());
            }
        }
        model.addAttribute("email", me.email());
        model.addAttribute("logOnly", !mailer.isLive());
        return "auth/verify";
    }

    @PostMapping
    public String check(@AuthenticationPrincipal LandlordPrincipal me, @RequestParam(defaultValue = "") String code,
                        HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        if (me.verified()) {
            return "redirect:/dashboard";
        }
        Result result = verification.verify(me.id(), code);
        if (result != Result.VERIFIED) {
            flash.addFlashAttribute("codeError", result == Result.WRONG ? "verify.wrong" : "verify.expired");
            return "redirect:/verify";
        }
        // Swap the signed-in identity for a verified one so the rest of the app opens up immediately.
        LandlordPrincipal verified = me.asVerified();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(verified, null, verified.getAuthorities()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        flash.addFlashAttribute("toast", "toast.welcome");
        return "redirect:/dashboard";
    }

    @PostMapping("/resend")
    public String resend(@AuthenticationPrincipal LandlordPrincipal me, RedirectAttributes flash) {
        try {
            Sent sent = verification.sendCode(me.id());
            flash.addFlashAttribute(sent == Sent.TOO_SOON ? "toastError" : "toast",
                    sent == Sent.TOO_SOON ? "verify.tooSoon" : "verify.resent");
        } catch (MailFailedException e) {
            flash.addFlashAttribute("toastError", e.getReasonKey());
        }
        return "redirect:/verify";
    }
}

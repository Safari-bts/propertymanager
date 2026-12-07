package com.brightsafari.propertymanager.web;

import java.util.Locale;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.AccountService;
import com.brightsafari.propertymanager.admin.AppSettings;
import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.web.form.SignupForm;

/** Sign-in page and account creation. Sign-in itself is handled by Spring Security's form login. */
@Controller
public class AuthController {

    private final AccountService accounts;
    private final AppSettings settings;

    public AuthController(AccountService accounts, AppSettings settings) {
        this.accounts = accounts;
        this.settings = settings;
    }

    @ModelAttribute("signupsClosed")
    boolean signupsClosed() {
        return !settings.signupsOpen();
    }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal LandlordPrincipal me) {
        return me != null ? "redirect:/dashboard" : "auth/login";
    }

    @GetMapping("/signup")
    public String signupForm(@AuthenticationPrincipal LandlordPrincipal me, @ModelAttribute("form") SignupForm form) {
        return me != null ? "redirect:/dashboard" : "auth/signup";
    }

    @PostMapping("/signup")
    public String signup(@Valid @ModelAttribute("form") SignupForm form, BindingResult errors,
                         HttpServletRequest request, Locale locale, RedirectAttributes flash) {
        if (!settings.signupsOpen()) { // paused by an admin
            return "auth/signup";
        }
        if (errors.hasErrors()) {
            return "auth/signup";
        }
        try {
            accounts.register(form, locale);
        } catch (AccountService.EmailTakenException e) {
            errors.rejectValue("email", "v.emailTaken");
            return "auth/signup";
        }
        try {
            request.login(form.getEmail().trim(), form.getPassword()); // signs the new landlord straight in
        } catch (ServletException e) {
            return "redirect:/login";
        }
        return "redirect:/verify"; // the code is emailed there
    }
}

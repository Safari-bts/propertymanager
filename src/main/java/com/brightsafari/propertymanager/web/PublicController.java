package com.brightsafari.propertymanager.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.brightsafari.propertymanager.account.AccountService;

/** Pages anyone can see without signing in. */
@Controller
public class PublicController {

    private final String contact;

    public PublicController(@Value("${app.privacy-contact:}") String contact) {
        this.contact = contact;
    }

    /** Landing page. Opens in English; the EN/SW switch in the top bar changes the language. */
    @GetMapping("/")
    public String home() {
        return "index";
    }

    /** The old language picker; kept as a redirect so existing links still work. */
    @GetMapping("/language")
    public String oldLanguagePage() {
        return "redirect:/";
    }

    @GetMapping("/privacy")
    public String privacy(Model model) {
        return legal(model, "legal/privacy");
    }

    @GetMapping("/terms")
    public String terms(Model model) {
        return legal(model, "legal/terms");
    }

    private String legal(Model model, String view) {
        model.addAttribute("contact", contact.isBlank() ? null : contact);
        model.addAttribute("termsVersion", AccountService.TERMS_VERSION);
        return view;
    }
}

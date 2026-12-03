package com.brightsafari.propertymanager.i18n;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.LocaleResolver;

import java.util.Locale;

@Controller
public class LanguageController {

    private final LocaleResolver localeResolver;

    public LanguageController(LocaleResolver localeResolver) {
        this.localeResolver = localeResolver;
    }

    @GetMapping("/language")
    public String chooseLanguage(@RequestParam(value = "next", required = false) String next, Model model) {
        // Only allow relative paths for security (prevent open redirects)
        if (next != null && next.startsWith("/")) {
            model.addAttribute("next", next);
        }
        return "language";
    }

    @PostMapping("/language")
    public String setLanguage(@RequestParam("lang") String lang,
                              @RequestParam(value = "next", required = false) String next,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        Locale target = "sw".equalsIgnoreCase(lang) ? I18nConfig.SWAHILI : I18nConfig.ENGLISH;
        localeResolver.setLocale(request, response, target);
        
        // Redirect safely
        if (next != null && next.startsWith("/")) {
            return "redirect:" + next;
        }
        return "redirect:/";
    }
}
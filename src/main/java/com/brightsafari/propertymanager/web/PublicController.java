package com.brightsafari.propertymanager.web;

import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.util.WebUtils;

import com.brightsafari.propertymanager.config.LocaleConfig;

/** Pages anyone can see without signing in. */
@Controller
public class PublicController {

    private final LocaleResolver localeResolver;

    public PublicController(LocaleResolver localeResolver) {
        this.localeResolver = localeResolver;
    }

    /** Landing page. First-time visitors are asked to pick a language. */
    @GetMapping("/")
    public String home(HttpServletRequest request) {
        boolean hasChosenLanguage = WebUtils.getCookie(request, LocaleConfig.LOCALE_COOKIE) != null
                || request.getParameter("lang") != null;
        return hasChosenLanguage ? "index" : "redirect:/language";
    }

    @GetMapping("/language")
    public String languagePage() {
        return "language";
    }

    @PostMapping("/language")
    public String chooseLanguage(@RequestParam String lang,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        Locale locale = LocaleConfig.isSupported(lang) ? Locale.of(lang) : Locale.ENGLISH;
        localeResolver.setLocale(request, response, locale);
        return "redirect:/";
    }
}

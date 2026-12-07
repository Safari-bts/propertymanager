package com.brightsafari.propertymanager.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Pages anyone can see without signing in. */
@Controller
public class PublicController {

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
}

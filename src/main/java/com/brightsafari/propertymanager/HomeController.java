package com.brightsafari.propertymanager.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDateTime;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("appName", "PropertyManager");
        model.addAttribute("stage", "Phase 1 — Skeleton");
        model.addAttribute("now", LocalDateTime.now());
        return "home";
    }
}
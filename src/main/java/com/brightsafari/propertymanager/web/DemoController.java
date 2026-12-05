package com.brightsafari.propertymanager.web;

import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.brightsafari.propertymanager.dashboard.SampleDashboardData;

/** Public design preview of the dashboard with invented sample data (no login, no database). */
@Controller
public class DemoController {

    @GetMapping("/demo/dashboard")
    public String dashboard(Model model, Locale locale) {
        model.addAttribute("d", SampleDashboardData.build(locale));
        model.addAttribute("demo", true);
        return "dashboard/index";
    }
}

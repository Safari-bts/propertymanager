package com.brightsafari.propertymanager.web;

import java.util.Locale;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.admin.AppSettings;

/**
 * Makes the signed-in landlord available to every page as ${me} (null when signed out), and the admin's
 * announcement, if any, as ${announcement}.
 */
@ControllerAdvice
public class GlobalModelAdvice {

    private final AppSettings settings;

    public GlobalModelAdvice(AppSettings settings) {
        this.settings = settings;
    }

    @ModelAttribute("announcement")
    public String announcement(@AuthenticationPrincipal LandlordPrincipal me, Locale locale) {
        return me != null && me.verified() ? settings.announcement(locale.getLanguage()) : null;
    }

    @ModelAttribute("me")
    public LandlordPrincipal me(@AuthenticationPrincipal LandlordPrincipal me) {
        return me;
    }
}

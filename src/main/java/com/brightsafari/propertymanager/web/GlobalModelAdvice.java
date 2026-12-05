package com.brightsafari.propertymanager.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.brightsafari.propertymanager.account.LandlordPrincipal;

/** Makes the signed-in landlord available to every page as ${me} (null when signed out). */
@ControllerAdvice
public class GlobalModelAdvice {

    @ModelAttribute("me")
    public LandlordPrincipal me(@AuthenticationPrincipal LandlordPrincipal me) {
        return me;
    }
}

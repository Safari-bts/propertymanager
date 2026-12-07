package com.brightsafari.propertymanager.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Links that open the landlord's own WhatsApp or SMS app with the message filled in. The landlord presses send
 * there; the app never sends anything itself.
 */
public final class SendLinks {

    private SendLinks() {}

    /** Tanzanian numbers to international digits: "0712 345 678" or "+255 712…" → "255712345678". */
    static String international(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        if (digits.startsWith("0") && digits.length() == 10) {
            return "255" + digits.substring(1);
        }
        return digits;
    }

    public static String whatsapp(String phone, String text) {
        return "https://wa.me/" + international(phone) + "?text=" + encode(text);
    }

    /** "?&body=" works on both Android and iPhone. */
    public static String sms(String phone, String text) {
        String to = international(phone);
        return "sms:" + (to.isEmpty() ? "" : "+" + to) + "?&body=" + encode(text);
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

package com.brightsafari.propertymanager.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.domain.ReminderTopic;

/** The app's emails, in English or Kiswahili. Plain text plus a simple HTML version. */
@Component
public class Emails {

    static final String APP = "Property Manager";

    /** The sign-up code, in the landlord's language. */
    public Mail verificationCode(Landlord to, String code) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        String subject = sw ? "Msimbo wako wa Property Manager: " + code : "Your Property Manager code: " + code;
        String intro = sw ? "Habari " + first(to.getFullName()) + ", weka msimbo huu kukamilisha kufungua akaunti yako:"
                : "Hello " + first(to.getFullName()) + ", enter this code to finish creating your account:";
        String expiry = sw ? "Msimbo huu unaisha baada ya dakika 15." : "The code expires in 15 minutes.";
        String ignore = sw ? "Kama hukufungua akaunti ya Property Manager, puuza barua pepe hii."
                : "If you didn't sign up for Property Manager, you can ignore this email.";
        String text = intro + "\n\n    " + code + "\n\n" + expiry + "\n" + ignore + "\n";
        String html = page(
                "<p>" + esc(intro) + "</p>"
                + "<p style=\"font-size:30px;font-weight:700;letter-spacing:6px;margin:20px 0;color:#0e6b57\">" + code + "</p>"
                + "<p>" + esc(expiry) + "</p>"
                + "<p style=\"color:#6b6b6b;font-size:13px\">" + esc(ignore) + "</p>");
        return new Mail(APP, to.getEmail(), null, subject, text, html);
    }

    /**
     * A reminder from a landlord to their tenant, in the reminder's language. It comes from the app's no-reply
     * address with the landlord's name, and replies go to the landlord.
     */
    public Mail reminder(Reminder r, String landlordName, String landlordEmail) {
        boolean sw = "sw".equals(r.getLocale());
        String place = r.getLease() != null ? r.getLease().getUnit().getDisplayName()
                : r.getIssue().getUnit().getDisplayName();
        String subject = subject(r.getTopic(), sw) + " – " + place;
        String footer = sw
                ? "Ujumbe huu umetumwa na " + landlordName + " kupitia Property Manager. Jibu barua pepe hii kuwasiliana naye."
                : "Sent by " + landlordName + " using Property Manager. Reply to this email to reach them.";
        String text = r.getBody() + "\n\n--\n" + footer + "\n";
        String html = page("<p>" + esc(r.getBody()).replace("\n", "<br>") + "</p>"
                + "<hr style=\"border:0;border-top:1px solid #e5e2da;margin:24px 0\">"
                + "<p style=\"color:#6b6b6b;font-size:13px\">" + esc(footer) + "</p>");
        return new Mail(landlordName + " via " + APP, r.getTenant().getEmail(), landlordEmail, subject, text, html);
    }

    private static String subject(ReminderTopic topic, boolean sw) {
        return switch (topic) {
            case ARREARS -> sw ? "Kikumbusho cha kodi" : "Rent reminder";
            case RENT_DUE -> sw ? "Kodi inakaribia kulipwa" : "Rent due soon";
            case MAINTENANCE -> sw ? "Taarifa ya matengenezo" : "Repair update";
        };
    }

    private static String page(String inner) {
        return "<div style=\"font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.55;color:#1d1d1b;"
                + "max-width:520px;margin:0 auto;padding:24px\">"
                + "<p style=\"font-weight:700;color:#0e6b57;margin:0 0 20px\">" + APP + "</p>" + inner + "</div>";
    }

    private static String first(String fullName) {
        return fullName.strip().split("\\s+")[0];
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s);
    }
}

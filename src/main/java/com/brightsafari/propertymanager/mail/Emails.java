package com.brightsafari.propertymanager.mail;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.domain.Reminder;
import com.brightsafari.propertymanager.domain.ReminderTopic;

/** The app's emails, in English or Kiswahili. Plain text plus a simple HTML version. */
@Component
public class Emails {

    static final String APP = "Property Manager";

    /** A heading with its lines, in the morning email. */
    public record Section(String title, List<String> lines) {}

    private final String siteUrl;

    public Emails(@Value("${app.site-url:https://www.propertymanager.co.tz}") String siteUrl) {
        this.siteUrl = siteUrl;
    }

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

    /** The forgot-password code, in the landlord's language. */
    public Mail passwordResetCode(Landlord to, String code) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        String subject = sw ? "Msimbo wa kubadilisha nenosiri: " + code : "Your password reset code: " + code;
        String intro = sw ? "Habari " + first(to.getFullName()) + ", weka msimbo huu kuweka nenosiri jipya:"
                : "Hello " + first(to.getFullName()) + ", enter this code to choose a new password:";
        String expiry = sw ? "Msimbo huu unaisha baada ya dakika 15." : "The code expires in 15 minutes.";
        String ignore = sw ? "Kama hukuomba kubadilisha nenosiri, puuza barua pepe hii. Nenosiri lako halijabadilika."
                : "If you didn't ask to reset your password, ignore this email. Your password has not changed.";
        String text = intro + "\n\n    " + code + "\n\n" + expiry + "\n" + ignore + "\n";
        String html = page(
                "<p>" + esc(intro) + "</p>"
                + "<p style=\"font-size:30px;font-weight:700;letter-spacing:6px;margin:20px 0;color:#0e6b57\">" + code + "</p>"
                + "<p>" + esc(expiry) + "</p>"
                + "<p style=\"color:#6b6b6b;font-size:13px\">" + esc(ignore) + "</p>");
        return new Mail(APP, to.getEmail(), null, subject, text, html);
    }

    /** An admin's two-step sign-in code. */
    public Mail signInCode(Landlord to, String code) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        String subject = sw ? "Msimbo wa kuingia: " + code : "Your sign-in code: " + code;
        String intro = sw ? "Habari " + first(to.getFullName()) + ", weka msimbo huu kumaliza kuingia kwenye Property Manager:"
                : "Hello " + first(to.getFullName()) + ", enter this code to finish signing in to Property Manager:";
        String expiry = sw ? "Msimbo huu unaisha baada ya dakika 10." : "The code expires in 10 minutes.";
        String warn = sw ? "Kama si wewe unayeingia, mtu anajua nenosiri lako: libadilishe mara moja."
                : "If you are not signing in right now, someone knows your password: change it straight away.";
        String text = intro + "\n\n    " + code + "\n\n" + expiry + "\n" + warn + "\n";
        String html = page(
                "<p>" + esc(intro) + "</p>"
                + "<p style=\"font-size:30px;font-weight:700;letter-spacing:6px;margin:20px 0;color:#0e6b57\">" + code + "</p>"
                + "<p>" + esc(expiry) + "</p>"
                + "<p><strong>" + esc(warn) + "</strong></p>");
        return new Mail(APP, to.getEmail(), null, subject, text, html);
    }

    /** Tells the landlord their password changed, so they notice if it wasn't them. */
    public Mail passwordChanged(Landlord to) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        String subject = sw ? "Nenosiri lako limebadilishwa" : "Your password was changed";
        String body = sw
                ? "Habari " + first(to.getFullName()) + ", nenosiri la akaunti yako ya Property Manager limebadilishwa, "
                        + "na vifaa vingine vyote vimetolewa nje ya akaunti."
                : "Hello " + first(to.getFullName()) + ", the password of your Property Manager account was changed, "
                        + "and every other device was signed out.";
        String warn = sw ? "Kama si wewe, chagua \"Umesahau nenosiri?\" kwenye ukurasa wa kuingia mara moja."
                : "If this wasn't you, use \"Forgot password?\" on the sign-in page straight away.";
        return new Mail(APP, to.getEmail(), null, subject, body + "\n\n" + warn + "\n",
                page("<p>" + esc(body) + "</p><p><strong>" + esc(warn) + "</strong></p>"));
    }

    /** Confirms an account and all its records were deleted. */
    public Mail accountDeleted(String email, String fullName, String locale) {
        boolean sw = "sw".equals(locale);
        String subject = sw ? "Akaunti yako imefutwa" : "Your account has been deleted";
        String body = sw
                ? "Habari " + first(fullName) + ", akaunti yako ya Property Manager na kumbukumbu zake zote (majengo, "
                        + "wapangaji, malipo, matengenezo na vikumbusho) zimefutwa. Asante kwa kututumia."
                : "Hello " + first(fullName) + ", your Property Manager account and all its records (properties, "
                        + "tenants, payments, repairs and reminders) have been deleted. Thank you for using it.";
        return new Mail(APP, email, null, subject, body + "\n", page("<p>" + esc(body) + "</p>"));
    }

    /** The morning email: what needs the landlord's attention. */
    public Mail morning(Landlord to, int count, List<Section> sections) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        String subject = sw ? (count == 1 ? "Jambo 1 la kufuatilia leo" : "Mambo " + count + " ya kufuatilia leo")
                : count == 1 ? "1 thing needs your attention today" : count + " things need your attention today";
        String intro = sw ? "Habari za asubuhi " + first(to.getFullName()) + ", haya ndiyo ya kufuatilia:"
                : "Good morning " + first(to.getFullName()) + ", here is what needs your attention:";
        String open = sw ? "Fungua Property Manager" : "Open Property Manager";
        String stop = sw ? "Kuacha kupokea barua pepe hii, nenda Akaunti yangu: "
                : "To stop these emails, go to My account: ";
        String home = siteUrl + "/dashboard?lang=" + (sw ? "sw" : "en");
        String account = siteUrl + "/account?lang=" + (sw ? "sw" : "en") + "#emails";
        StringBuilder text = new StringBuilder(intro).append("\n");
        StringBuilder html = new StringBuilder("<p>" + esc(intro) + "</p>");
        for (Section s : sections) {
            text.append("\n").append(s.title()).append("\n");
            html.append("<p style=\"font-weight:700;margin:20px 0 6px\">").append(esc(s.title()))
                    .append("</p><ul style=\"margin:0;padding-left:20px\">");
            for (String line : s.lines()) {
                text.append("- ").append(line).append("\n");
                html.append("<li style=\"margin:4px 0\">").append(esc(line)).append("</li>");
            }
            html.append("</ul>");
        }
        text.append("\n").append(open).append(": ").append(home).append("\n\n--\n").append(stop).append(account).append("\n");
        html.append("<p style=\"margin:24px 0\"><a href=\"").append(home).append("\" style=\"background:#0e6b57;"
                + "color:#ffffff;padding:11px 20px;border-radius:8px;text-decoration:none;font-weight:700\">")
                .append(esc(open)).append("</a></p><p style=\"color:#6b6b6b;font-size:13px\">").append(esc(stop))
                .append("<a href=\"").append(account).append("\" style=\"color:#6b6b6b\">")
                .append(sw ? "zima barua pepe" : "turn them off").append("</a></p>");
        return new Mail(APP, to.getEmail(), null, subject, text.toString(), page(html.toString()));
    }

    /**
     * A reminder from a landlord to their tenant, in the reminder's language. It comes from the app's no-reply
     * address with the landlord's name, and replies go to the landlord.
     */
    public Mail reminder(Reminder r, String landlordName, String landlordEmail) {
        return reminder(r, landlordName, landlordEmail, false);
    }

    /** The same, sent by the app on its own: it says so, because the landlord hasn't checked it first. */
    public Mail automaticReminder(Reminder r, String landlordName, String landlordEmail) {
        return reminder(r, landlordName, landlordEmail, true);
    }

    private Mail reminder(Reminder r, String landlordName, String landlordEmail, boolean automatic) {
        boolean sw = "sw".equals(r.getLocale());
        String place = r.getLease() != null ? r.getLease().getUnit().getDisplayName()
                : r.getIssue().getUnit().getDisplayName();
        String subject = subject(r.getTopic(), sw) + " – " + place;
        String footer = sw
                ? "Ujumbe huu umetumwa na " + landlordName + " kupitia Property Manager. Jibu barua pepe hii kuwasiliana naye."
                : "Sent by " + landlordName + " using Property Manager. Reply to this email to reach them.";
        if (automatic) {
            footer = (sw ? "Huu ni ujumbe wa kiotomatiki. Kama umeshalipa au kuna kosa, jibu barua pepe hii. "
                    : "This is an automatic message. If you have already paid or something is wrong, reply to this email. ")
                    + footer;
        }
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
            case LEASE_END -> sw ? "Mkataba wako unaisha" : "Your lease is ending";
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

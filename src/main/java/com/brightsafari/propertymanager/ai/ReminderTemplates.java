package com.brightsafari.propertymanager.ai;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.brightsafari.propertymanager.domain.ReminderTone;

/**
 * Plain fill-in-the-blanks reminders, used when Claude cannot be reached. Always works, never invents
 * anything, and the landlord can still edit the result before sending.
 */
@Component
public class ReminderTemplates {

    private static final DateTimeFormatter EN = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SW = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.of("sw"));

    public DraftedReminder write(ReminderFacts f) {
        String hi = f.tenantFirstName();
        String sign = " – " + f.landlordName();
        boolean firm = f.tone() == ReminderTone.FIRM;
        String en;
        String sw;
        switch (f.topic()) {
            case RENT_DUE -> {
                en = "Hello " + hi + ", a reminder that your next rent payment for " + f.place() + ", " + f.amount()
                        + ", is due on " + date(f, EN) + ". "
                        + (firm ? "Please make sure it reaches me by then." : "Thank you.");
                sw = "Habari " + hi + ", hiki ni kikumbusho kwamba malipo yako yajayo ya kodi ya " + f.placeSw() + ", "
                        + f.amount() + ", yanatakiwa tarehe " + date(f, SW) + ". "
                        + (firm ? "Tafadhali hakikisha yananifikia kufikia tarehe hiyo." : "Asante.");
            }
            case ARREARS -> {
                en = "Hello " + hi + ", your rent for " + f.place() + " has been due since " + date(f, EN)
                        + " and " + f.amount() + " is outstanding. "
                        + (firm ? "Please pay as soon as possible and reply to tell me when you will pay."
                                : "Please let me know when you can pay. Thank you.");
                sw = "Habari " + hi + ", kodi yako ya " + f.placeSw() + " imekuwa ikidaiwa tangu " + date(f, SW)
                        + " na deni ni " + f.amount() + ". "
                        + (firm ? "Tafadhali lipa haraka iwezekanavyo na unijibu kuniambia lini utalipa."
                                : "Tafadhali nijulishe lini utaweza kulipa. Asante.");
            }
            case LEASE_END -> {
                en = "Hello " + hi + ", your lease for " + f.place() + " ends on " + date(f, EN)
                        + ". Please tell me whether you would like to renew it.";
                sw = "Habari " + hi + ", mkataba wako wa " + f.placeSw() + " unaisha tarehe " + date(f, SW)
                        + ". Tafadhali nijulishe kama ungependa kuendelea.";
            }
            default -> { // MAINTENANCE
                String issue = "\"" + f.issueTitle() + "\"";
                switch (f.issueStatus()) {
                    case "RESOLVED" -> {
                        en = "Hello " + hi + ", the issue " + issue + " at " + f.place()
                                + " has been fixed. Please let me know if anything is still wrong.";
                        sw = "Habari " + hi + ", tatizo la " + issue + " kwenye " + f.placeSw()
                                + " limeshatengenezwa. Tafadhali nijulishe kama bado kuna shida yoyote.";
                    }
                    case "IN_PROGRESS" -> {
                        en = "Hello " + hi + ", work on " + issue + " at " + f.place()
                                + " is under way. Thank you for your patience.";
                        sw = "Habari " + hi + ", matengenezo ya " + issue + " kwenye " + f.placeSw()
                                + " yanaendelea. Asante kwa uvumilivu wako.";
                    }
                    default -> {
                        en = "Hello " + hi + ", I have received your report about " + issue + " at " + f.place()
                                + ". I will arrange for it to be fixed and let you know.";
                        sw = "Habari " + hi + ", nimepokea taarifa yako kuhusu " + issue + " kwenye " + f.placeSw()
                                + ". Nitapanga lifanyiwe matengenezo na nitakujulisha.";
                    }
                }
            }
        }
        return new DraftedReminder(sw + sign, en + sign);
    }

    private static String date(ReminderFacts f, DateTimeFormatter fmt) {
        return LocalDate.parse(f.dueDate()).format(fmt);
    }
}

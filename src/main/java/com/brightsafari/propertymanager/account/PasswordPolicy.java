package com.brightsafari.propertymanager.account;

import java.util.Locale;
import java.util.Set;

/**
 * Rules for a new password: 10 to 72 characters (72 is BCrypt's limit), not one of the passwords attackers try
 * first, and not the landlord's own email or name. Existing passwords keep working; the rules apply when one is set.
 */
public final class PasswordPolicy {

    public static final int MIN = 10;
    public static final int MAX = 72;

    /** Common passwords and easy guesses, in English and Kiswahili (compared without case). */
    private static final Set<String> COMMON = Set.of(
            "1234567890", "0123456789", "12345678910", "123456789a", "1q2w3e4r5t", "qwertyuiop", "asdfghjkl;",
            "password12", "password123", "password1234", "passw0rd123", "iloveyou12", "letmein123", "welcome123",
            "admin12345", "administrator", "football123", "abcdefghij", "abc1234567", "qwerty1234", "qwerty12345",
            "1111111111", "0000000000", "9876543210", "princess12", "sunshine12", "propertymanager",
            "property123", "landlord123", "nyumbayangu", "mwenyenyumba", "nakupenda1", "nakupenda123",
            "tanzania123", "tanzania2026", "daressalaam", "kenya12345", "mpesa12345", "karibu1234", "karibu12345",
            "changeme123", "trustno1234", "monkey12345", "dragon12345", "superman123", "chelsea123",
            "arsenal123", "manchester", "manutd1234", "liverpool1", "barcelona1", "simba12345", "yanga12345");

    private PasswordPolicy() {}

    /** The message key of the first rule the password breaks, or null if it is acceptable. */
    public static String problem(String password, String email, String fullName) {
        if (password == null || password.length() < MIN || password.length() > MAX) {
            return "v.password";
        }
        String p = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(p) || p.chars().distinct().count() <= 2 || isSequence(p)) {
            return "v.passwordCommon";
        }
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String local = e.contains("@") ? e.substring(0, e.indexOf('@')) : e;
        String name = fullName == null ? "" : fullName.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        if (p.equals(e) || (local.length() >= 4 && p.contains(local)) || (name.length() >= 4 && p.contains(name))) {
            return "v.passwordPersonal";
        }
        return null;
    }

    /** "abcdefghij", "1234567890", "9876543210" and the like. */
    private static boolean isSequence(String p) {
        int up = 0;
        int down = 0;
        for (int i = 1; i < p.length(); i++) {
            int d = p.charAt(i) - p.charAt(i - 1);
            if (d == 1) up++;
            if (d == -1) down++;
        }
        return up == p.length() - 1 || down == p.length() - 1;
    }
}

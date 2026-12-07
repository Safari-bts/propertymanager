package com.brightsafari.propertymanager.admin;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Switches the admin can change while the app runs. Read on almost every page, so the values are kept in
 * memory and reloaded after each change (the app runs as a single instance).
 */
@Component
public class AppSettings {

    static final String SIGNUPS_OPEN = "signups_open";
    static final String AI_ENABLED = "ai_enabled";
    static final String ANNOUNCEMENT_EN = "announcement_en";
    static final String ANNOUNCEMENT_SW = "announcement_sw";

    private final JdbcTemplate jdbc;
    private volatile Map<String, String> values;

    public AppSettings(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** New landlords may create accounts. */
    public boolean signupsOpen() { return !"false".equals(get(SIGNUPS_OPEN)); }

    /** Reminder drafts use Claude; when off, the built-in template is used. */
    public boolean aiEnabled() { return !"false".equals(get(AI_ENABLED)); }

    /** The notice shown at the top of every signed-in page, in the page's language (falls back to the other). */
    public String announcement(String language) {
        String en = get(ANNOUNCEMENT_EN);
        String sw = get(ANNOUNCEMENT_SW);
        String first = "sw".equals(language) ? sw : en;
        String other = "sw".equals(language) ? en : sw;
        return !first.isBlank() ? first : other.isBlank() ? null : other;
    }

    public String announcementEn() { return get(ANNOUNCEMENT_EN); }
    public String announcementSw() { return get(ANNOUNCEMENT_SW); }

    void save(boolean signupsOpen, boolean aiEnabled, String announcementEn, String announcementSw) {
        put(SIGNUPS_OPEN, Boolean.toString(signupsOpen));
        put(AI_ENABLED, Boolean.toString(aiEnabled));
        put(ANNOUNCEMENT_EN, clean(announcementEn));
        put(ANNOUNCEMENT_SW, clean(announcementSw));
        values = null;
    }

    private void put(String key, String value) {
        jdbc.update("""
                INSERT INTO app_settings (key, value) VALUES (?, ?)
                ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_at = now()""", key, value);
    }

    private String get(String key) {
        Map<String, String> v = values;
        if (v == null) {
            Map<String, String> loaded = new HashMap<>();
            jdbc.query("SELECT key, value FROM app_settings", rs -> {
                loaded.put(rs.getString(1), rs.getString(2));
            });
            values = v = loaded;
        }
        return v.getOrDefault(key, "");
    }

    private static String clean(String s) {
        return s == null ? "" : s.strip();
    }
}

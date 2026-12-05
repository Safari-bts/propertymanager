package com.brightsafari.propertymanager.support;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

/**
 * Support / FAQ assistant behind the chat bubble.
 *
 * <p>The FAQ lives in the i18n bundles ({@code faq.N.q}, {@code faq.N.a}, {@code faq.N.keys}) so every
 * answer exists in English and Kiswahili. Matching is a simple keyword score: deterministic, free, and
 * safe to expose publicly. On Day 4 an optional Claude-backed answerer can use these same entries as
 * its grounding material.
 */
@Service
public class SupportChatService {

    static final int FAQ_COUNT = 8;
    private static final int MAX_SUGGESTIONS = 3;

    private final MessageSource messages;

    public SupportChatService(MessageSource messages) {
        this.messages = messages;
    }

    public record Suggestion(int id, String question) {}

    public record Reply(String answer, boolean matched, List<Suggestion> suggestions) {}

    /** Answer a free-text question. */
    public Reply ask(String question, Locale locale) {
        Set<String> words = tokens(question);
        int bestId = -1;
        int bestScore = 0;
        for (int id = 1; id <= FAQ_COUNT; id++) {
            int score = score(id, words, locale);
            if (score > bestScore) {
                bestScore = score;
                bestId = id;
            }
        }
        if (bestId < 0) {
            return new Reply(msg("chat.fallback", locale), false, topQuestions(locale, -1));
        }
        return answer(bestId, locale);
    }

    /** Answer a specific FAQ entry (used by the quick-reply chips). */
    public Reply answer(int id, Locale locale) {
        if (id < 1 || id > FAQ_COUNT) {
            return new Reply(msg("chat.fallback", locale), false, topQuestions(locale, -1));
        }
        return new Reply(msg("faq." + id + ".a", locale), true, topQuestions(locale, id));
    }

    public List<Suggestion> starters(Locale locale) {
        return topQuestions(locale, -1);
    }

    private List<Suggestion> topQuestions(Locale locale, int exclude) {
        return IntStream.rangeClosed(1, FAQ_COUNT)
                .filter(id -> id != exclude)
                .limit(MAX_SUGGESTIONS)
                .mapToObj(id -> new Suggestion(id, msg("faq." + id + ".q", locale)))
                .toList();
    }

    /** Keywords from both languages count, so a Kiswahili question works even with the English UI. */
    private int score(int id, Set<String> words, Locale locale) {
        List<String> keys = new ArrayList<>();
        keys.addAll(keywords(id, Locale.ENGLISH));
        keys.addAll(keywords(id, Locale.of("sw")));
        String joined = String.join(" ", words);
        return (int) keys.stream()
                .filter(k -> k.contains(" ") ? joined.contains(k) : words.stream().anyMatch(w -> w.startsWith(k)))
                .count();
    }

    private List<String> keywords(int id, Locale locale) {
        return Arrays.stream(msg("faq." + id + ".keys", locale).split(","))
                .map(String::trim)
                .map(SupportChatService::normalize)
                .filter(s -> !s.isBlank())
                .toList();
    }

    private static Set<String> tokens(String text) {
        if (text == null) {
            return Set.of();
        }
        return Arrays.stream(normalize(text).split("[^a-z0-9-]+"))
                .filter(w -> w.length() > 1)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private String msg(String key, Locale locale) {
        return messages.getMessage(key, null, key, locale);
    }

    /** Exposed for tests: highest-scoring FAQ ids for a question. */
    List<Integer> ranking(String question, Locale locale) {
        Set<String> words = tokens(question);
        return IntStream.rangeClosed(1, FAQ_COUNT).boxed()
                .sorted(Comparator.comparingInt((Integer id) -> score(id, words, locale)).reversed())
                .toList();
    }
}

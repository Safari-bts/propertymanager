package com.brightsafari.propertymanager.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class SupportChatServiceTest {

    private static final Locale SW = Locale.of("sw");
    private SupportChatService chat;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("i18n/messages");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        chat = new SupportChatService(messages);
    }

    @Test
    void englishQuestionFindsThePaymentAnswer() {
        assertThat(chat.ranking("How do I record an M-Pesa payment?", Locale.ENGLISH).getFirst()).isEqualTo(3);
    }

    @Test
    void kiswahiliQuestionMatchesEvenWithEnglishInterface() {
        assertThat(chat.ranking("Nimesahau nenosiri langu", Locale.ENGLISH).getFirst()).isEqualTo(8);
        assertThat(chat.ranking("Je data yangu iko salama?", Locale.ENGLISH).getFirst()).isEqualTo(6);
    }

    @Test
    void answersComeBackInTheVisitorsLanguage() {
        SupportChatService.Reply sw = chat.answer(7, SW);
        assertThat(sw.matched()).isTrue();
        assertThat(sw.answer()).contains("EN / SW").contains("Tumia");
    }

    @Test
    void unknownQuestionFallsBackWithSuggestions() {
        SupportChatService.Reply reply = chat.ask("qwerty zxcv", Locale.ENGLISH);
        assertThat(reply.matched()).isFalse();
        assertThat(reply.suggestions()).isNotEmpty();
    }

    @Test
    void outOfRangeFaqIdIsHandled() {
        assertThat(chat.answer(99, Locale.ENGLISH).matched()).isFalse();
        assertThat(chat.ask(null, Locale.ENGLISH).matched()).isFalse();
    }

    @Test
    void followUpsNeverRepeatTheCurrentAnswer() {
        assertThat(chat.answer(1, Locale.ENGLISH).suggestions())
                .extracting(SupportChatService.Suggestion::id).doesNotContain(1);
    }
}

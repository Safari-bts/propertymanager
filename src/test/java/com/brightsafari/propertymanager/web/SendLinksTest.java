package com.brightsafari.propertymanager.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SendLinksTest {

    @Test
    void tanzanianNumbersBecomeInternational() {
        assertThat(SendLinks.international("0712 345 678")).isEqualTo("255712345678");
        assertThat(SendLinks.international("+255 712-345-678")).isEqualTo("255712345678");
        assertThat(SendLinks.international(null)).isEmpty();
    }

    @Test
    void linksCarryTheMessageEncoded() {
        assertThat(SendLinks.whatsapp("0712345678", "Habari Neema, TZS 400,000 – Alice"))
                .isEqualTo("https://wa.me/255712345678?text=Habari%20Neema%2C%20TZS%20400%2C000%20%E2%80%93%20Alice");
        assertThat(SendLinks.sms("0712345678", "Habari & asante"))
                .isEqualTo("sms:+255712345678?&body=Habari%20%26%20asante");
    }
}

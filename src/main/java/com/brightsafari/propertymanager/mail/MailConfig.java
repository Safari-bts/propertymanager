package com.brightsafari.propertymanager.mail;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Real email via Resend when RESEND_API_KEY is set; otherwise emails are written to the log. */
@Configuration
public class MailConfig {

    @Bean
    Mailer mailer(@Value("${app.mail.resend-api-key:}") String apiKey,
                  @Value("${app.mail.from-address}") String fromAddress) {
        if (apiKey.isBlank()) {
            LoggerFactory.getLogger(MailConfig.class)
                    .warn("RESEND_API_KEY is not set: emails (sign-up codes, reminders) go to the log only.");
            return new LogMailer();
        }
        return new ResendMailer(RestClient.builder(), apiKey, fromAddress);
    }
}

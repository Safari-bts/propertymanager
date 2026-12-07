package com.brightsafari.propertymanager.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the real mailer in tests: keeps every email, or fails like the provider when told to. */
@TestConfiguration(proxyBeanMethods = false)
public class CapturingMailer {

    public static final List<Mail> sent = new CopyOnWriteArrayList<>();
    public static volatile String failWith = null; // a mail.error.* key, or null to succeed

    public static void reset() {
        sent.clear();
        failWith = null;
    }

    public static List<Mail> to(String address) {
        return sent.stream().filter(m -> m.to().equalsIgnoreCase(address)).toList();
    }

    @Bean
    @Primary
    Mailer capturingMailer() {
        return new Mailer() {
            @Override
            public void send(Mail mail) {
                if (failWith != null) {
                    throw new MailFailedException(failWith, "test failure", null);
                }
                sent.add(mail);
            }

            @Override
            public boolean isLive() {
                return true;
            }
        };
    }
}

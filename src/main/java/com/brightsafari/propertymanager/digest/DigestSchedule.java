package com.brightsafari.propertymanager.digest;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.brightsafari.propertymanager.mail.Mailer;

/**
 * Runs the morning email from 7:00 in Tanzania. It looks again every 15 minutes until evening, so a restart at seven
 * doesn't lose the day; landlords already done are skipped.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.digest.enabled", havingValue = "true")
class DigestSchedule {

    private final DigestService digests;
    private final Mailer mailer;

    DigestSchedule(DigestService digests, Mailer mailer) {
        this.digests = digests;
        this.mailer = mailer;
    }

    @Scheduled(cron = "0 0/15 7-18 * * *", zone = "Africa/Dar_es_Salaam")
    void run() {
        if (mailer.isLive()) { // without an email key (local development) it would only fill the log
            digests.sendAll();
        }
    }
}

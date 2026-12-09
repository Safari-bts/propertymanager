package com.brightsafari.propertymanager.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.EmailCode;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.repository.EmailCodeRepository;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * Proves a landlord owns their email: a 6-digit code is emailed, valid for 15 minutes and 5 attempts.
 * Only a hash of the code is stored. A new code can be requested once a minute; it replaces the old one.
 */
@Service
@Transactional
public class EmailVerificationService {

    public static final Duration VALID_FOR = Duration.ofMinutes(15);
    public static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;

    public enum Sent { SENT, TOO_SOON, ALREADY_VERIFIED }

    public enum Result { VERIFIED, WRONG, EXPIRED }

    private final SecureRandom random = new SecureRandom();
    private final EmailCodeRepository codes;
    private final LandlordRepository landlords;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;

    public EmailVerificationService(EmailCodeRepository codes, LandlordRepository landlords, Mailer mailer,
                                    Emails emails, Clock clock) {
        this.codes = codes;
        this.landlords = landlords;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
    }

    /**
     * Emails a fresh code unless one was sent less than a minute ago.
     *
     * @throws com.brightsafari.propertymanager.mail.MailFailedException if the email provider refused it
     */
    public Sent sendCode(Long landlordId) {
        Landlord landlord = landlords.findById(landlordId).orElseThrow();
        if (landlord.isEmailVerified()) {
            return Sent.ALREADY_VERIFIED;
        }
        Instant now = clock.instant();
        Optional<EmailCode> last = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.VERIFY);
        if (last.isPresent() && last.get().getCreatedAt().plus(RESEND_AFTER).isAfter(now)) {
            return Sent.TOO_SOON;
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        codes.save(new EmailCode(landlordId, hash(landlordId, code), now, now.plus(VALID_FOR)));
        mailer.send(emails.verificationCode(landlord, code)); // a failure rolls the new code back
        return Sent.SENT;
    }

    /** True if a code that can still be used is waiting (so the page need not send another). */
    @Transactional(readOnly = true)
    public boolean hasActiveCode(Long landlordId) {
        return codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.VERIFY)
                .map(c -> c.isUsable(clock.instant(), MAX_ATTEMPTS)).orElse(false);
    }

    /** Checks the code; on success the landlord is marked verified. */
    public Result verify(Long landlordId, String entered) {
        Instant now = clock.instant();
        EmailCode code = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.VERIFY).orElse(null);
        if (code == null || !code.isUsable(now, MAX_ATTEMPTS)) {
            return Result.EXPIRED;
        }
        String digits = entered == null ? "" : entered.replaceAll("\\s", "");
        boolean match = MessageDigest.isEqual(
                hash(landlordId, digits).getBytes(StandardCharsets.US_ASCII),
                code.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!match) {
            code.countAttempt();
            return code.isUsable(now, MAX_ATTEMPTS) ? Result.WRONG : Result.EXPIRED;
        }
        code.markUsed(now);
        landlords.findById(landlordId).orElseThrow().markEmailVerified(now);
        return Result.VERIFIED;
    }

    static String hash(Long landlordId, String code) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest((landlordId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

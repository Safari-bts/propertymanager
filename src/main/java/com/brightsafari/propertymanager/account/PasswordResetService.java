package com.brightsafari.propertymanager.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.EmailCode;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.MailFailedException;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.EmailCodeRepository;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.security.LoginAttempts;

/**
 * "Forgot password?": a 6-digit code is emailed (hash stored, 15 minutes, 5 attempts), at most once a minute and
 * 5 times a day per account. The page answers the same whether or not the email has an account, so it can't be
 * used to find out who is registered. A new password signs out every other device.
 */
@Service
@Transactional
public class PasswordResetService {

    public static final Duration VALID_FOR = Duration.ofMinutes(15);
    public static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;
    public static final int MAX_PER_DAY = 5;

    public enum Result { DONE, WRONG, EXPIRED }

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final SecureRandom random = new SecureRandom();
    private final EmailCodeRepository codes;
    private final LandlordRepository landlords;
    private final PasswordEncoder encoder;
    private final Mailer mailer;
    private final Emails emails;
    private final LoginAttempts attempts;
    private final Clock clock;

    public PasswordResetService(EmailCodeRepository codes, LandlordRepository landlords, PasswordEncoder encoder,
                                Mailer mailer, Emails emails, LoginAttempts attempts, Clock clock) {
        this.codes = codes;
        this.landlords = landlords;
        this.encoder = encoder;
        this.mailer = mailer;
        this.emails = emails;
        this.attempts = attempts;
        this.clock = clock;
    }

    /**
     * Emails a reset code if the email belongs to an active account and the limits allow it. Says nothing about
     * which happened. Demo accounts never get one.
     */
    public void requestCode(String email) {
        Optional<Landlord> found = landlords.findByEmailIgnoreCase(email == null ? "" : email.trim());
        if (found.isEmpty() || found.get().isDemo() || found.get().isSuspended()) {
            return;
        }
        Landlord landlord = found.get();
        Instant now = clock.instant();
        Optional<EmailCode> last = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlord.getId(), EmailCode.RESET);
        if (last.isPresent() && last.get().getCreatedAt().plus(RESEND_AFTER).isAfter(now)) {
            return;
        }
        if (codes.countByLandlordIdAndPurposeAndCreatedAtAfter(landlord.getId(), EmailCode.RESET,
                now.minus(Duration.ofDays(1))) >= MAX_PER_DAY) {
            return;
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        codes.save(new EmailCode(landlord.getId(), EmailCode.RESET, hash(landlord.getId(), code), now,
                now.plus(VALID_FOR)));
        try {
            mailer.send(emails.passwordResetCode(landlord, code));
        } catch (MailFailedException e) {
            // Nothing is shown to the visitor (that would reveal the account exists); the operator sees it here.
            log.warn("Password reset email could not be sent: {}", e.getReasonKey());
        }
    }

    /** Checks the code and, if right, sets the new password (the caller has already checked the password rules). */
    public Result reset(String email, String entered, String newPassword) {
        Landlord landlord = landlords.findByEmailIgnoreCase(email == null ? "" : email.trim()).orElse(null);
        if (landlord == null || landlord.isDemo() || landlord.isSuspended()) {
            return Result.EXPIRED;
        }
        Instant now = clock.instant();
        EmailCode code = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlord.getId(), EmailCode.RESET)
                .orElse(null);
        if (code == null || !code.isUsable(now, MAX_ATTEMPTS)) {
            return Result.EXPIRED;
        }
        String digits = entered == null ? "" : entered.replaceAll("\\s", "");
        boolean match = MessageDigest.isEqual(
                hash(landlord.getId(), digits).getBytes(StandardCharsets.US_ASCII),
                code.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!match) {
            code.countAttempt();
            return code.isUsable(now, MAX_ATTEMPTS) ? Result.WRONG : Result.EXPIRED;
        }
        code.markUsed(now);
        landlord.changePasswordHash(encoder.encode(newPassword), now); // also ends every other session
        landlord.markEmailVerified(now); // the code proves they own the email
        attempts.cleared(landlord.getEmail());
        try {
            mailer.send(emails.passwordChanged(landlord));
        } catch (MailFailedException e) {
            log.warn("Password-changed email could not be sent: {}", e.getReasonKey());
        }
        return Result.DONE;
    }

    /** Different from the sign-up code's hash, so one kind of code can never stand in for the other. */
    static String hash(Long landlordId, String code) {
        return EmailVerificationService.hash(landlordId, "reset:" + code);
    }
}

package com.brightsafari.propertymanager.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.EmailCode;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.Mailer;
import com.brightsafari.propertymanager.repository.EmailCodeRepository;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * Two-step sign-in for admins: after the password, a 6-digit code is emailed (hash stored, 10 minutes, 5 attempts,
 * at most once a minute and 10 times a day). A stolen admin password alone is then not enough.
 */
@Service
@Transactional
public class SignInCodeService {

    public static final Duration VALID_FOR = Duration.ofMinutes(10);
    public static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;
    public static final int MAX_PER_DAY = 10;

    public enum Sent { SENT, TOO_SOON, DAILY_LIMIT }

    public enum Result { DONE, WRONG, EXPIRED }

    private final SecureRandom random = new SecureRandom();
    private final EmailCodeRepository codes;
    private final LandlordRepository landlords;
    private final Mailer mailer;
    private final Emails emails;
    private final Clock clock;

    public SignInCodeService(EmailCodeRepository codes, LandlordRepository landlords, Mailer mailer, Emails emails,
                             Clock clock) {
        this.codes = codes;
        this.landlords = landlords;
        this.mailer = mailer;
        this.emails = emails;
        this.clock = clock;
    }

    /** True if a code that can still be used is waiting (so opening the page again sends nothing). */
    @Transactional(readOnly = true)
    public boolean hasActiveCode(Long landlordId) {
        return codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.SIGNIN)
                .map(c -> c.isUsable(clock.instant(), MAX_ATTEMPTS)).orElse(false);
    }

    /**
     * Emails a new code within the limits.
     *
     * @throws com.brightsafari.propertymanager.mail.MailFailedException if the email provider refused it
     */
    public Sent sendCode(Long landlordId) {
        Landlord landlord = landlords.findById(landlordId).orElseThrow();
        Instant now = clock.instant();
        Optional<EmailCode> last = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.SIGNIN);
        if (last.isPresent() && last.get().getCreatedAt().plus(RESEND_AFTER).isAfter(now)) {
            return Sent.TOO_SOON;
        }
        if (codes.countByLandlordIdAndPurposeAndCreatedAtAfter(landlordId, EmailCode.SIGNIN,
                now.minus(Duration.ofDays(1))) >= MAX_PER_DAY) {
            return Sent.DAILY_LIMIT;
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        codes.save(new EmailCode(landlordId, EmailCode.SIGNIN, hash(landlordId, code), now, now.plus(VALID_FOR)));
        mailer.send(emails.signInCode(landlord, code)); // a failure rolls the new code back
        return Sent.SENT;
    }

    public Result check(Long landlordId, String entered) {
        Instant now = clock.instant();
        EmailCode code = codes.findFirstByLandlordIdAndPurposeOrderByIdDesc(landlordId, EmailCode.SIGNIN).orElse(null);
        if (code == null || !code.isUsable(now, MAX_ATTEMPTS)) {
            return Result.EXPIRED;
        }
        String digits = entered == null ? "" : entered.replaceAll("\\s", "");
        boolean match = MessageDigest.isEqual(hash(landlordId, digits).getBytes(StandardCharsets.US_ASCII),
                code.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!match) {
            code.countAttempt();
            return code.isUsable(now, MAX_ATTEMPTS) ? Result.WRONG : Result.EXPIRED;
        }
        code.markUsed(now);
        return Result.DONE;
    }

    static String hash(Long landlordId, String code) {
        return EmailVerificationService.hash(landlordId, "signin:" + code);
    }
}

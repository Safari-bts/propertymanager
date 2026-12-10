package com.brightsafari.propertymanager.admin;

import java.time.Clock;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;

/**
 * Creates the demo account, or wipes and refills it, from the admin centre.
 *
 * <p>Two steps: first the account is created (or its old records deleted) in one transaction; then the demo
 * landlord is put in the security context and {@link DemoData} fills it in a second transaction, so every record
 * is stamped with the demo account's id by the usual isolation rules. A real (non-demo) account is never touched.
 */
@Service
public class DemoAccountService {

    public static final int MIN_PASSWORD = 10;

    private final LandlordRepository landlords;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final DemoData data;
    private final Clock clock;

    public DemoAccountService(LandlordRepository landlords, PasswordEncoder encoder, JdbcTemplate jdbc,
                              TransactionTemplate tx, DemoData data, Clock clock) {
        this.landlords = landlords;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.tx = tx;
        this.data = data;
        this.clock = clock;
    }

    /**
     * @param password the demo account's password; blank keeps the current one (required for a new account)
     * @return the demo landlord's id
     */
    public long createOrReset(LandlordPrincipal admin, String email, String password) {
        String address = email == null ? "" : email.strip().toLowerCase();
        if (!address.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new AdminRuleException("admin.demo.badEmail");
        }
        String pw = password == null ? "" : password;
        if (!pw.isEmpty() && pw.length() < MIN_PASSWORD) {
            throw new AdminRuleException("admin.demo.shortPassword");
        }

        Landlord demo = tx.execute(status -> {
            Landlord l = landlords.findByEmailIgnoreCase(address).orElse(null);
            if (l == null) {
                if (pw.isEmpty()) {
                    throw new AdminRuleException("admin.demo.needPassword");
                }
                l = new Landlord(address, encoder.encode(pw), "Amani Mushi", null, "sw");
                l.markEmailVerified(clock.instant());
                l.markDemo();
                l = landlords.save(l);
            } else {
                if (!l.isDemo()) {
                    throw new AdminRuleException("admin.demo.realAccount");
                }
                if (!pw.isEmpty()) {
                    l.changePasswordHash(encoder.encode(pw), clock.instant());
                }
                wipe(l.getId());
            }
            jdbc.update("INSERT INTO admin_audit (admin_id, admin_email, action, target_landlord_id) VALUES (?, ?, ?, ?)",
                    admin.id(), admin.email(), "DEMO_RESET", l.getId());
            return l;
        });

        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            LandlordPrincipal p = LandlordPrincipal.of(demo);
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p, null, p.getAuthorities()));
            SecurityContextHolder.setContext(ctx);
            data.populate();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
        return demo.getId();
    }

    /** Deletes the demo account's records (children first). The account itself stays. */
    private void wipe(long landlordId) {
        for (String table : new String[] {"bill_payments", "bills", "reminders", "payments", "maintenance_requests", "leases", "tenants",
                "units", "properties"}) {
            jdbc.update("DELETE FROM " + table + " WHERE landlord_id = ?", landlordId);
        }
    }
}

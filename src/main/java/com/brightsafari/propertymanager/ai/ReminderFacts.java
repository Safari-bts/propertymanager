package com.brightsafari.propertymanager.ai;

import com.brightsafari.propertymanager.domain.ReminderTone;
import com.brightsafari.propertymanager.domain.ReminderTopic;

/**
 * Everything a reminder may mention, already formatted. This is the only tenant information sent to Claude:
 * a first name, where they rent, amounts and dates. No phone numbers, emails or surnames.
 *
 * @param place        in English, e.g. "Sinza Plaza, frame F2" or "Mbezi Juu House"
 * @param placeSw      the same in Kiswahili, e.g. "Sinza Plaza, fremu F2" (templates only; Claude translates itself)
 * @param amount       e.g. "TZS 400,000" (null for maintenance)
 * @param dueDate      ISO date the next payment is due, or has been due since (null for maintenance)
 * @param daysLate     for ARREARS, days since the paid period ran out
 * @param cycleMonths  how many months the tenant usually pays at a time
 * @param issueTitle   for MAINTENANCE, e.g. "Kitchen sink leaking"
 * @param issueStatus  for MAINTENANCE: OPEN, IN_PROGRESS or RESOLVED
 */
public record ReminderFacts(
        ReminderTopic topic,
        ReminderTone tone,
        String tenantFirstName,
        String landlordName,
        String place,
        String placeSw,
        String amount,
        String dueDate,
        long daysLate,
        int cycleMonths,
        String issueTitle,
        String issueStatus,
        String today) {
}

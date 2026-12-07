# PropertyManager — Buildathon Build Plan

**Goal:** A working, bilingual (English / Kiswahili), multi-landlord rental-management web app with one
Claude-powered feature, ready to submit to the UCT Claude Buildathon Showcase before **11 Dec 2026**.

**Stack:** Java 21 · Spring Boot 4 · Spring Security · Spring Data JPA (Hibernate) · Flyway · PostgreSQL 17 ·
Redis · Thymeleaf + plain CSS/JS · Docker Compose · Anthropic Java SDK.

## Product scope (MVP)

| Area | What a landlord can do |
|------|------------------------|
| Account | Sign up, sign in, choose EN/SW, light/dark theme |
| Properties & spaces | Apartments let by the room, commercial plazas by the frame, whole houses as one |
| Tenants | Add tenants with contact details |
| Leases | Assign a tenant to a room, frame or house: monthly rent, payment cycle (1/3/6/12 months), start/end date |
| Payments | Record rent payments (amount, date, M-Pesa / bank reference) |
| Arrears | Per lease: paid-through date, credit, overdue amount, and renewals due within 30 days |
| **Maintenance** | Log a tenant's issue per unit (e.g. leaking pipe), set priority, track it Open → In progress → Resolved |
| Dashboard | Occupancy, rent expected vs. collected, overdue list, open maintenance issues |
| **AI reminders** | Claude drafts a polite reminder in the tenant's language from the real balance (and, where relevant, an update on their open maintenance issue); landlord edits, then copies/sends |

Each landlord sees only their own data (row-level isolation, tested).

## Schedule

| Day | Date | Deliverable |
|-----|------|-------------|
| 1 | Sat 5 Dec ✅ | Clean skeleton, config, original design system, layout, i18n, landing + language pages, fresh schema |
| 2 | Sat 5 Dec ✅ | Sign-up/sign-in, landlord isolation, Properties + Units + Tenants CRUD |
| 3 | Sun 6 Dec ✅ | Tanzanian property shapes (rooms / frames / whole house), leases with advance-payment cycles, payments, arrears, maintenance, live dashboard, phone layout |
| 4 | Mon 7 Dec ✅ | Deployed on Render (PostgreSQL) at propertymanager.co.tz; Claude reminder drafting (arrears, rent due soon, repair updates) in Kiswahili + English, template fallback, review → send via WhatsApp/SMS → history, tests |
| 5 | Mon 7 Dec ✅ / Wed 9 Dec | Email codes + emailed reminders (Resend), admin centre, one-click demo account with invented data ✅; still to do: mobile/Kiswahili pass, screenshots / short recording |
| — | Thu 10 Dec | Draft survey answers in a doc, check links in a private window, **submit** |
| — | Fri 11 Dec | Deadline (buffer only) |

## Submission checklist (from the participant guide)

- [ ] Registered for the Claude Builder Club and on Amathuba
- [ ] Title + 1–2 sentence summary
- [ ] Problem, how it is used, current stage
- [ ] Honest account of what Claude did vs. what I decided, checked and corrected
- [ ] Repo link / screenshots / recording (checked in a private window)
- [ ] No passwords, API keys or real personal data anywhere (demo data is invented)

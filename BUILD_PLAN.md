# PropertyManager — Buildathon Build Plan

**Goal:** A working, bilingual (English / Kiswahili), multi-landlord rental-management web app with one
Claude-powered feature, ready to submit to the UCT Claude Buildathon Showcase before **11 Dec 2026**.

**Stack:** Java 21 · Spring Boot 4 · Spring Security · Spring Data JPA (Hibernate) · Flyway · MySQL 8 ·
Redis · Thymeleaf + plain CSS/JS · Docker Compose · Anthropic Java SDK.

## Product scope (MVP)

| Area | What a landlord can do |
|------|------------------------|
| Account | Sign up, sign in, choose EN/SW, light/dark theme |
| Properties & units | Add properties and the units inside them |
| Tenants | Add tenants with contact details |
| Leases | Assign a tenant to a unit with a monthly rent and start/end date |
| Payments | Record rent payments (amount, date, M-Pesa / bank reference) |
| Arrears | See, per lease, what is owed this month and what is overdue |
| **Maintenance** | Log a tenant's issue per unit (e.g. leaking pipe), set priority, track it Open → In progress → Resolved |
| Dashboard | Occupancy, rent expected vs. collected, overdue list, open maintenance issues |
| **AI reminders** | Claude drafts a polite reminder in the tenant's language from the real balance (and, where relevant, an update on their open maintenance issue); landlord edits, then copies/sends |

Each landlord sees only their own data (row-level isolation, tested).

## Schedule

| Day | Date | Deliverable |
|-----|------|-------------|
| 1 | Sat 5 Dec | Clean skeleton, config, original design system, layout, i18n, landing + language pages, fresh schema |
| 2 | Sun 6 Dec | Sign-up/sign-in, landlord isolation, Properties + Units + Tenants CRUD |
| 3 | Mon 7 Dec | Leases, Payments, arrears calculation, maintenance requests, live dashboard |
| 4 | Tue 8 Dec | Claude reminder drafting (balance + maintenance updates), reminder history, tests (isolation, arrears, maintenance, controllers) |
| 5 | Wed 9 Dec | Polish, invented demo data, Dockerfile, README, screenshots / short recording |
| — | Thu 10 Dec | Draft survey answers in a doc, check links in a private window, **submit** |
| — | Fri 11 Dec | Deadline (buffer only) |

## Submission checklist (from the participant guide)

- [ ] Registered for the Claude Builder Club and on Amathuba
- [ ] Title + 1–2 sentence summary
- [ ] Problem, how it is used, current stage
- [ ] Honest account of what Claude did vs. what I decided, checked and corrected
- [ ] Repo link / screenshots / recording (checked in a private window)
- [ ] No passwords, API keys or real personal data anywhere (demo data is invented)

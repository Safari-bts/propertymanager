# Property Manager

**Rent, tenants and repairs in one place, in English and Kiswahili, for landlords in Tanzania and East Africa.**

Live at **[www.propertymanager.co.tz](https://www.propertymanager.co.tz)** · Built by Bright Safari for the Claude Builder Club @ UCT Buildathon (December 2026)

---

## Overview

Many landlords in East Africa track rent in notebooks and spreadsheets and chase tenants on WhatsApp. Payments come in through M-Pesa, other mobile money, bank transfers and cash, which makes it hard to see who has paid, who is behind and by how much. Repair requests also get lost in chat threads.

Property Manager gives a landlord one clear view of their properties, tenants, payments and repairs. Claude drafts polite reminders in Kiswahili and English from the real figures. The landlord always reviews a message before it reaches a tenant.

## Features

**Built for how renting works in Tanzania**
- Properties are let the way they are locally: apartments **by the room** (single, self-contained, room with sitting room), commercial plazas **by the frame** (fremu), and houses **as a whole**.
- Rent is paid **in advance** in cycles of 1, 3, 6 or 12 months. The app works out each tenant's "paid through" date, any credit, what is owed and what is due soon.
- Payments are recorded with their reference codes. Supported methods: M-Pesa, Mixx by Yas (Tigo Pesa), Airtel Money, HaloPesa, bank and cash.

**Day-to-day management**
- A live dashboard shows rent collected against rent due, arrears by age, occupancy, renewals in the next 30 days, open repairs and the tenants who need attention.
- A maintenance log records issues per room, frame or house, with priority, status (Open → In progress → Resolved) and repair cost.
- Every page works in English and Kiswahili, in light and dark mode, and on a phone.

**Reminders drafted by Claude**
- For overdue rent, rent due soon and repair updates, Claude writes the message in **Kiswahili and English** from the facts in the database.
- The landlord edits the draft, chooses the language, and sends it from their own **WhatsApp or SMS**, or **by email** from `noreply@propertymanager.co.tz`. Tenant replies go to the landlord.
- Nothing is sent automatically. Every reminder is kept in a history.

**Accounts and administration**
- New landlords confirm their email with a 6-digit code. Each landlord can only ever see their own data.
- An **admin centre** for the operator covers:
  - platform totals;
  - Claude and email usage against the free limits;
  - account management: suspend, reactivate, resend a code;
  - live switches: open or pause sign-ups, turn Claude drafts on or off, set a bilingual announcement banner;
  - system health;
  - an audit log of every admin action.

  It shows counts only, never tenants' details.
- A one-click **demo account** is filled with invented data, for demonstrations.

## How Claude is used

1. The app collects the facts for a reminder: the amount, due date, days late, the place, or the repair and its status.
2. It sends them to **Claude Opus 5.5** through the official **Anthropic Java SDK** in a single request.
3. Claude returns the message in both languages as **structured output**: two typed fields, with no text parsing.
4. The landlord reviews and edits the draft before sending.

If Claude cannot be reached, or is switched off in the admin centre, a built-in template fills in the draft. The page says so, and the landlord is never stuck.

Claude receives only the tenant's **first name**, the landlord's name, the place, amounts and dates. It never receives phone numbers, email addresses or surnames. The instructions forbid inventing fees, deadlines or threats.

## Tech stack

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4 (MVC, Security, Data JPA) |
| Database | PostgreSQL 17 with Flyway migrations |
| Frontend | Server-rendered Thymeleaf, a custom CSS design system, small vanilla-JS enhancements, SVG charts |
| AI | Claude Opus 5.5 via the Anthropic Java SDK |
| Email | Resend (HTTPS API) |
| Languages | English and Kiswahili message bundles |
| Hosting | Render (Docker web service and managed PostgreSQL), domain at Zesha |
| Testing | JUnit 5, Spring MockMvc, Testcontainers (71 automated tests) |

## Getting started

**Requirements:** JDK 21, Docker Desktop (running) and Git.

```bash
git clone https://github.com/Safari-bts/propertymanager.git
cd propertymanager
docker compose up -d        # PostgreSQL (and Redis) for local development
./mvnw spring-boot:run      # creates the tables on first start
```

Open <http://localhost:8000>. To see the dashboard with sample data without signing in, open <http://localhost:8000/demo/dashboard>.

Without API keys the app still runs fully: reminders use the built-in template, and sign-up codes are printed in the server log.

### Running the tests

```bash
./mvnw test
```

The integration tests start their own PostgreSQL container, so Docker must be running. No real Claude or email requests are made.

## Configuration

All settings come from environment variables. The defaults are for local development only.

| Variable | Purpose | Default |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | Database location | `localhost`, `5432`, `propertymanager` |
| `DB_USER`, `DB_PASSWORD` | Database login | `pm_user`, `pm_password` |
| `PORT` | HTTP port | `8000` |
| `SPRING_PROFILES_ACTIVE` | `prod` enables template caching, secure cookies and proxy headers | none |
| `ANTHROPIC_API_KEY` | Enables Claude-drafted reminders | none (template used) |
| `ANTHROPIC_MODEL` | Claude model | `claude-opus-5-5` |
| `RESEND_API_KEY` | Enables sending email | none (codes go to the log) |
| `MAIL_FROM_ADDRESS` | Sender address, on a domain verified in Resend | `noreply@propertymanager.co.tz` |
| `ADMIN_EMAILS` | Comma-separated accounts allowed into the admin centre | none |

## Deployment

The repository includes a Render Blueprint (`render.yaml`). It creates the web service from the `Dockerfile` and a managed PostgreSQL database, and connects the two.

1. In Render, choose **New → Blueprint** and select this repository.
2. Review the two resources and click **Deploy Blueprint**.
3. In the web service's **Environment** tab, set `ANTHROPIC_API_KEY`, `RESEND_API_KEY` and `ADMIN_EMAILS`.

Every push to `main` redeploys automatically, and database migrations run on startup. Email uses Resend's HTTPS API because Render's free plan blocks outgoing SMTP.

## Project structure

```
src/main/java/com/brightsafari/propertymanager/
├── account/      Sign-up, sign-in, email verification, admin access, data isolation
├── admin/        Admin centre, live settings, demo account
├── ai/           Claude reminder writer, prompt and template fallback
├── dashboard/    Dashboard view model and SVG chart geometry
├── domain/       Entities: Property, Unit, Tenant, Lease, Payment, MaintenanceRequest, Reminder
├── mail/         Email sending (Resend) and email content
├── security/     Security rules, suspended-account check, sign-in tracking
├── service/      Business rules, including rent standing for advance payments
├── support/      Bilingual FAQ chat
└── web/          Page controllers and forms
src/main/resources/
├── db/migration/ Flyway SQL migrations
├── i18n/         English and Kiswahili text
├── static/       CSS and JavaScript
└── templates/    Thymeleaf pages
```

## Security and privacy

- **Data isolation:** every record belongs to one landlord, and every database query is limited to the signed-in landlord. Integration tests check this.
- **Passwords:** hashed with BCrypt.
- **Email codes:** stored only as SHA-256 hashes. A code expires after 15 minutes and allows 5 attempts.
- **Browser protections:** a strict Content-Security-Policy (no inline scripts) and CSRF protection on every form.
- **Secrets:** API keys and passwords are never stored in the repository; they are set only in the hosting environment.
- **Demo data:** all names, properties and figures are invented. Demo accounts never send email.

## How it was built

I built this project with **Claude Code** as a pair programmer.

**My part:** I made the product decisions, reviewed the work and tested every feature in the browser in both languages. My decisions included:
- the Tanzanian rental model (frames, rooms and whole houses, paid in advance cycles);
- keeping a human in the loop for every message to a tenant;
- moving to PostgreSQL to host on Render;
- using Resend for email;
- adding the admin centre.

**Claude's part:** Claude wrote most of the code and the tests, researched local renting practice to inform the design, and checked each feature in a browser.

The day-by-day log is in [BUILD_PLAN.md](BUILD_PLAN.md).

---

© 2026 Bright Safari. All rights reserved.

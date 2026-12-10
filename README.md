# Property Manager

**Rent, tenants and repairs in one place, in English and Kiswahili, for landlords in Tanzania and East Africa.**

Live at **[www.propertymanager.co.tz](https://www.propertymanager.co.tz)** 

---

## Overview

Many landlords in East Africa (specifically Tanzania) track rent in notebooks and spreadsheets and chase tenants on WhatsApp. Payments come in through M-Pesa, other mobile money, bank transfers and cash, which makes it hard to see who has paid, who is behind and by how much. Repair requests also get lost in chat threads.

Property Manager gives a landlord one clear view of their properties, tenants, payments and repairs. Claude drafts friendly reminders in Kiswahili and English from the real figures. The landlord reviews every message Claude writes before it reaches a tenant. Tenants with an email address also get automatic reminders, worded from fixed templates.

## Features

**Built for how renting works in Tanzania**
- Properties are let the way they are locally: apartments **by the room** (single, self-contained, room with sitting room), commercial plazas **by the frame** (fremu), and houses **as a whole**.
- Rent is paid **in advance** in cycles of 1, 3, 6 or 12 months. The app works out each tenant's "paid through" date, any credit, what is owed and what is due soon.
- Payments are recorded with their reference codes. Supported methods: M-Pesa, Mixx by Yas (Tigo Pesa), Airtel Money, HaloPesa, bank and cash.

**Bring your existing records in**
- Landlords can **import** their properties, rooms, frames, tenants, leases and what has been paid so far, instead of typing everything again.
- Our **Excel template** (in Kiswahili or English) is read directly in the app, without AI. Spreadsheets laid out like it are read the same way.
- Any other file is read by **Claude**: a PDF, a Word document, a spreadsheet in the landlord's own layout, or a **photo of a notebook page**.
- Every row is shown on a **review screen** first. Problems are marked (a missing phone, an unclear date, a room that is already let), and nothing is saved until the landlord imports. Everything is then saved in one go, or not at all.

**Day-to-day management**
- A live dashboard shows rent collected against rent due, arrears by age, occupancy, renewals in the next 30 days, open repairs and the tenants who need attention.
- A maintenance log records issues per room, frame or house, with priority, status (Open → In progress → Resolved) and repair cost.
- Every page works in English and Kiswahili, in light and dark mode, and on a phone.

**Reminders drafted by Claude**
- For overdue rent, rent due soon and repair updates, Claude writes the message in **Kiswahili and English** from the facts in the database.
- The landlord edits the draft, chooses the language, and sends it from their own **WhatsApp or SMS**, or **by email** from `noreply@propertymanager.co.tz`. Tenant replies go to the landlord.
- Claude's drafts are never sent automatically. Every reminder, drafted or automatic, is kept in a history.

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
- **My bills:** the landlord records what they pay themselves (land rent, property tax, insurance) and sees what is due.
- **Automatic tenant reminders:** tenants with an email address are reminded of rent due, late rent, an ending lease and repair updates, from the no-reply address, with replies going to the landlord. The landlord can switch them off.
- **Morning email:** overdue and upcoming rent, ending leases and bills, sent only when something is new; it can be switched off.
- **Land** can be managed too: a piece of land is let by the plot (kiwanja, shamba), alongside rooms, frames and whole houses.

## How Claude is used

1. The app collects the facts for a reminder: the amount, due date, days late, the place, or the repair and its status.
2. It sends them to **Claude Opus 5.5** through the official **Anthropic Java SDK** in a single request.
3. Claude returns the message in both languages as **structured output**: two typed fields, with no text parsing.
4. The landlord reviews and edits the draft before sending.

If Claude cannot be reached, or is switched off in the admin centre, a built-in template fills in the draft. The page says so, and the landlord is never stuck.

For reminders, Claude receives only the tenant's **first name**, the landlord's name, the place, amounts and dates. It never receives phone numbers, email addresses or surnames. The instructions forbid inventing fees, deadlines or threats.

Claude also **reads uploaded records** for the import, when they are not in our template. Here the whole file is sent, including the names and phone numbers in it, and the import page tells the landlord so before they upload. Claude returns typed rows (structured output), is told never to invent anything, and the landlord checks every row before it is saved. The template route never uses AI.

## Security and privacy

- **Data kept apart:** every query is limited to the signed-in landlord, and automated tests check that one landlord can never see another's records.
- **Passwords:** stored only as BCrypt hashes. New passwords need at least 10 characters and can't be a common password or the landlord's own name or email.
- **Sign-in protection:** 5 wrong passwords lock that email for 15 minutes; one connection may fail 30 times in 15 minutes. Sign-ups and password-reset requests are limited too.
- **Two-step sign-in for admins:** after the password, an admin must enter a 6-digit code emailed to them (10 minutes, 5 tries). Until then nothing opens, so a stolen admin password alone is not enough.
- **Forgot password:** a 6-digit emailed code (stored as a hash, 15 minutes, 5 tries, 5 codes a day). The page never reveals whether an email has an account.
- **Sessions:** HTTPS-only cookies, signed out after an hour idle. Changing the password, or "Sign out other devices", ends every other session at once. Suspended or deleted accounts are signed out on their next click.
- **Browser protections:** a strict Content-Security-Policy, HSTS, CSRF tokens on every form, and Referrer, Permissions and Cross-Origin-Opener policies.
- **The landlord's rights:** a **My account** page to download everything as Excel or delete the account and all its records. Bilingual [privacy policy](https://www.propertymanager.co.tz/privacy) and [terms](https://www.propertymanager.co.tz/terms), accepted at sign-up.
- **Secrets** live only in the hosting dashboard, never in the code.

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
| Files | Apache POI (Excel and Word) for the data import |
| Testing | JUnit 5, Spring MockMvc, Testcontainers (123 automated tests) |


## How it was built

I built this project with **Claude Code** as a pair programmer.

**My part:** I made the product decisions, reviewed the work and tested every feature in the browser in both languages. My decisions included:
- the Tanzanian rental model (frames, rooms and whole houses, paid in advance cycles);
- keeping a human in the loop for every message to a tenant;
- moving to PostgreSQL to host on Render;
- using Resend for email;
- adding the admin centre;
- letting landlords import their existing records, with a review step before anything is saved.

**Claude's part:** Claude wrote most of the code and the tests, researched local renting practice to inform the design, and checked each feature in a browser.

The day-by-day log is in [BUILD_PLAN.md](BUILD_PLAN.md).

---

© 2026 Bright Safari. All rights reserved.

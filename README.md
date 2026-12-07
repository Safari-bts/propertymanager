# Property Manager 🏠

**A bilingual (English & Kiswahili) rent-management web app for small landlords in Tanzania and East Africa, with Claude-drafted rent reminders.**

Built by **Bright Safari** (BSc Computer Science & AI, University of Cape Town) for the **Claude Builder Club @ UCT – Claude Buildathon Showcase (December 2026)**.

> **Status:** prototype in progress. See [BUILD_PLAN.md](BUILD_PLAN.md) for the day-by-day plan and what is finished.
> All names, properties and figures in the app and screenshots are **invented demo data**.

---

## The problem

Many landlords in East Africa still track rent and repairs in notebooks, spreadsheets and WhatsApp threads. Payments arrive through M-Pesa, Tigo Pesa, Airtel Money, bank transfers and cash. It is hard to see who has paid, who is behind and by how much, and tenants' repair requests get lost in chat threads. Chasing tenants is also awkward, especially when landlord and tenant prefer different languages.

## What it does

| Feature | Status |
|---|---|
| Landing page, language chooser, EN ⇄ SW switch on every page, light/dark theme | ✅ Done |
| Support & FAQ chat bubble (bilingual, works on every page) | ✅ Done |
| Live analytical dashboard: collected vs due this month, arrears by age, occupancy, renewals due in 30 days, open repairs, payment methods, needs-attention list | ✅ Done (public preview with sample data at `/demo/dashboard`) |
| Landlord sign-up / sign-in, each landlord's data fully isolated (proven by integration tests) | ✅ Done |
| Properties shaped the Tanzanian way: **apartments let by the room** (single, self-contained, room + sitting room), **commercial plazas let by the frame** (fremu), and **whole houses** rented as one | ✅ Done |
| Tenants (add, edit, search, preferred message language) | ✅ Done |
| Leases with **advance-payment cycles** (1, 3, 6 or 12 months): the app works out "paid through", credit, what is owed and what is due soon | ✅ Done |
| Payments with M-Pesa, Mixx by Yas, Airtel Money, HaloPesa, bank and cash reference codes | ✅ Done |
| **Maintenance requests**: log tenant issues per room/frame/house, set priority, track Open → In progress → Resolved, record repair cost | ✅ Done |
| **Claude-drafted reminders**: polite and accurate, in the tenant's language, covering outstanding balances and maintenance updates; landlord reviews before sending | 🔜 Day 4 |

**Try the public dashboard preview:** run the app and open <http://localhost:8000/demo/dashboard>. No login needed; it uses invented sample data.

## How rent works in the app

Before building leases I asked Claude to research how renting typically works in Tanzania and compare it with my plan. Two findings changed the design:

1. **Spaces differ by property type.** Commercial plazas are let by the *frame* (fremu), apartments by the *room* (described by type, e.g. chumba singo, self-contained, chumba na sebule), and a house is usually rented whole.
2. **Rent is paid in advance**, commonly 3, 6 or 12 months at a time. So a lease has a payment cycle, and every payment moves its **"paid through"** date forward. A tenant is *overdue* only once that date passes, and *due soon* in the 30 days before it. This logic lives in `RentStanding` and has its own unit tests.

## Tech stack

| Layer | Choice |
|---|---|
| Language / framework | Java 21, Spring Boot 4 (Spring MVC, Spring Security, Spring Data JPA) |
| Database | PostgreSQL 17, schema managed by Flyway migrations |
| Cache / jobs | Redis 7 (local only for now; nothing depends on it yet) |
| UI | Server-rendered Thymeleaf, hand-written CSS design system ("Savanna"), small vanilla-JS enhancements |
| Charts | Server-rendered SVG (no chart library); colours checked for colour-blind safety and contrast |
| i18n | Spring `MessageSource` bundles (`messages.properties`, `messages_sw.properties`), cookie-based locale |
| AI | Anthropic Claude API via the official Java SDK (Day 4) |
| Dev environment | Docker Compose (PostgreSQL + Redis) |
| Hosting | Render: Docker web service + managed PostgreSQL, defined in `render.yaml` |

### Design and security choices

- **Multi-landlord isolation.** Every business table carries `landlord_id`, and every query is scoped to the signed-in landlord.
- **Strict Content-Security-Policy.** No inline scripts or styles, so chart widths and tooltips are applied through JS/SVG attributes.
- **No secrets in the repo.** Database and API credentials come from environment variables. `.env` is git-ignored.
- **Accessible charts.** Every chart has a legend, a keyboard-reachable tooltip and a "View as table" fallback. Status is never shown by colour alone.

## Project structure

```
src/main/java/com/brightsafari/propertymanager/
├── account/       Sign-up, landlord login, current-landlord resolver for data isolation
├── config/        Locale (EN/SW) configuration
├── domain/        JPA entities (Property, Unit = room/frame/whole house, Tenant, Lease, Payment, MaintenanceRequest)
├── dashboard/     Live dashboard, view model, SVG chart geometry, preview sample data
├── repository/    Spring Data repositories
├── security/      Spring Security configuration
├── service/       Business rules: ownership checks, RentStanding (advance-payment arrears maths)
├── support/       FAQ chat service + JSON API
└── web/           Page controllers
src/main/resources/
├── db/migration/  Flyway SQL migrations
├── i18n/          English + Kiswahili message bundles
├── static/        CSS design system, JS (theme, chat, dashboard)
└── templates/     Thymeleaf pages and fragments
```

## Running locally

**Prerequisites:** JDK 21, Docker Desktop (running) and Git.

```bash
git clone <this-repo-url>
cd propertymanager
```

Start PostgreSQL and Redis:

```bash
docker compose up -d
```

Run the app (Flyway creates the tables on first start):

```bash
./mvnw spring-boot:run
```

Then open <http://localhost:8000>.

### Configuration

The defaults match `docker-compose.yml` and are for local development only. Override them with environment variables:

| Variable | Default |
|---|---|
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `5432` / `propertymanager` |
| `DB_USER` / `DB_PASSWORD` | `pm_user` / `pm_password` |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `PORT` | `8000` |
| `SPRING_PROFILES_ACTIVE` | *(unset)*; `prod` turns on template caching, secure cookies and proxy headers |
| `ANTHROPIC_API_KEY` | *(Day 4: needed only for AI reminders)* |

## Deploying to Render

`render.yaml` is a Render Blueprint. It creates the web service from the `Dockerfile` and a PostgreSQL database in Frankfurt, and passes the database's connection details to the app. No secrets are stored in the repo.

1. Push the repository to GitHub.
2. In the Render dashboard choose **New → Blueprint**, connect GitHub and pick this repository.
3. Render reads `render.yaml`. Review the two resources and click **Deploy Blueprint**.
4. When the first deploy is live, open the `onrender.com` URL. Flyway creates the tables on first start.

Every push to `main` redeploys automatically. On the free plan the app sleeps after 15 minutes without visitors (the first request then takes about a minute), and the free database expires after 30 days unless upgraded.

## How Claude was used

This project is being built with **Claude Code** (Claude Opus) as a pair-programmer. Claude wrote most of the code from my instructions. I make the product decisions, review what it produces and test it in the browser.

My decisions so far:
- Rebuild from scratch on the same stack, rather than keep an earlier AI-generated prototype.
- Use an original visual design instead of one imitating another company's brand.
- Make the AI feature reminder *drafting* with a human in the loop: nothing is sent automatically.
- Add a support/FAQ chat bubble and an analytics-style dashboard.
- Add maintenance-request tracking so reminders can cover tenant repair issues as well as balances.
- Before Day 3, have Claude research Tanzanian renting practice and give feedback on my model; I then chose frames / rooms / whole houses and advance-payment cycles instead of a monthly due day.
- The overview shows a setup checklist only for a brand-new account, then switches to analytics automatically.
- To host on Render, switch the database from MySQL to Render's managed PostgreSQL (Render has no managed MySQL).

Every feature is checked in the browser in both languages and both themes before it is committed. A fuller account, including what was corrected along the way, will be added for the submission.

## Privacy

The app is demonstrated only with invented data. No real tenant information is used, in line with South Africa's POPIA and Tanzania's data-protection law.

---

© 2026 Bright Safari. All rights reserved.

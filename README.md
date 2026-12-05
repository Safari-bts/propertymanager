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
| Analytical dashboard design (KPIs, collection chart, arrears ageing, occupancy, payment methods, overdue list) | ✅ Design preview with sample data |
| Landlord sign-up / sign-in, each landlord's data fully isolated (proven by integration tests) | ✅ Done |
| Properties, units, tenants (add, edit, delete, search) | ✅ Done |
| Leases, payments (with mobile-money reference codes), arrears calculation, live dashboard | 🔜 Day 3 |
| **Maintenance requests**: log tenant issues per unit, set priority, track Open → In progress → Resolved | 🔜 Day 3 (database table ready) |
| **Claude-drafted reminders**: polite and accurate, in the tenant's language, covering outstanding balances and maintenance updates; landlord reviews before sending | 🔜 Day 4 |

**Try the dashboard preview:** run the app and open <http://localhost:8000/demo/dashboard>. No login needed; it uses invented sample data.

## Tech stack

| Layer | Choice |
|---|---|
| Language / framework | Java 21, Spring Boot 4 (Spring MVC, Spring Security, Spring Data JPA) |
| Database | MySQL 8, schema managed by Flyway migrations |
| Cache / jobs | Redis 7 |
| UI | Server-rendered Thymeleaf, hand-written CSS design system ("Savanna"), small vanilla-JS enhancements |
| Charts | Server-rendered SVG (no chart library); colours checked for colour-blind safety and contrast |
| i18n | Spring `MessageSource` bundles (`messages.properties`, `messages_sw.properties`), cookie-based locale |
| AI | Anthropic Claude API via the official Java SDK (Day 4) |
| Dev environment | Docker Compose (MySQL + Redis) |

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
├── domain/        JPA entities (Landlord, Property, Unit, Tenant)
├── dashboard/     Dashboard view model, SVG chart geometry, sample data
├── repository/    Spring Data repositories
├── security/      Spring Security configuration
├── service/       Business rules (ownership checks, CRUD)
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

Start MySQL and Redis:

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
| `DB_URL` | `jdbc:mysql://localhost:3306/propertymanager?...` |
| `DB_USER` / `DB_PASSWORD` | `pm_user` / `pm_password` |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `PORT` | `8000` |
| `ANTHROPIC_API_KEY` | *(Day 4: needed only for AI reminders)* |

## How Claude was used

This project is being built with **Claude Code** (Claude Opus) as a pair-programmer. Claude wrote most of the code from my instructions. I make the product decisions, review what it produces and test it in the browser.

My decisions so far:
- Rebuild from scratch on the same stack, rather than keep an earlier AI-generated prototype.
- Use an original visual design instead of one imitating another company's brand.
- Make the AI feature reminder *drafting* with a human in the loop: nothing is sent automatically.
- Add a support/FAQ chat bubble and an analytics-style dashboard.
- Add maintenance-request tracking so reminders can cover tenant repair issues as well as balances.

Every feature is checked in the browser in both languages and both themes before it is committed. A fuller account, including what was corrected along the way, will be added for the submission.

## Privacy

The app is demonstrated only with invented data. No real tenant information is used, in line with South Africa's POPIA and Tanzania's data-protection law.

---

© 2026 Bright Safari. All rights reserved.

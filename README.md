# PropertyManager (Spring Boot Edition) 🏢

**A secure, bilingual (English & Kiswahili), multi-tenant SaaS platform for modern rental property management.**

> **Note on this Repository:** This is the Java/Spring Boot implementation of the PropertyManager platform. It is a direct architectural port of a previously built Python/Django system, designed to deepen expertise in enterprise Java ecosystems, Spring Boot, and modern UI/UX practices.

Prepared by **Bright Safari** *(BSc Computer Science & AI, University of Cape Town)*

---

## 📖 Overview

**PropertyManager** is a centralized, web-based SaaS platform designed to replace manual, fragmented property management workflows. Built specifically with East Africa and Tanzania in mind, it empowers landlords to automate rent tracking, communicate seamlessly with tenants, and manage portfolios in either **English** or **Kiswahili**.

### 🚧 Current Progress (Phases 1 & 2 Complete)
The application currently features a fully containerized Spring Boot backend, a dynamic localized user interface, and a high-converting SaaS landing page.
*   **Modern UI Shell:** Dark/Light mode toggle, responsive design, and reusable Thymeleaf layout fragments.
*   **Full Bilingual Support:** Seamless switching between English and Kiswahili using Spring's `MessageSource` and `LocaleResolver` (persisted via HTTP-only cookies).
*   **Infrastructure as Code:** Dockerized MySQL 8 and Redis 7 environments with automated Flyway database migrations.

---

## 🛠️ Tech Stack & Architecture

This project follows a pragmatic, containerized **monolith-first architecture** using the latest enterprise Java standards.

*   **Backend:** Java 21 (LTS), Spring Boot 4.x
*   **Data Access:** Spring Data JPA + Hibernate
*   **Database Migrations:** Flyway
*   **Database:** MySQL 8
*   **Caching & Async:** Redis (configured, ready for Phase 7 jobs)
*   **Frontend:** Thymeleaf, Vanilla CSS (Custom Design System), Progressive JS
*   **Localization:** Spring `MessageSource` + `i18n` property bundles
*   **Containerization:** Docker & Docker Compose

---

## 🚀 Getting Started (Local Development)

### Prerequisites
*   [JDK 21](https://adoptium.net/) (Temurin recommended)
*   [Docker Desktop](https://www.docker.com/products/docker-desktop/) (running)
*   Maven (or use the included `./mvnw` wrapper)
*   Git

### Installation & Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/your-username/propertymanager-springboot.git
   cd propertymanager-springboot
# eScholar Backend

**eScholar: A Centralized Scholarship Discovery, Matching, and Application Management System** built to connect Filipino students with verified scholarship providers.

> **Frontend Repository:** [https://github.com/jeremiahmadronio/escholar-frontend](https://github.com/jeremiahmadronio/escholar-frontend)

## Problem Statement

Finding and applying for a scholarship that actually fits a student's eligibility is stressful for Filipino students because requirements are scattered across agencies and organizations. Out of **100,000 to 120,000 applicants** for the DOST scholarship, only about **10% are accepted**, leaving **90% without a scholarship** even when other government, LGU, NGO, or private grants may fit their profile.

> Reference: *An Evaluation of the Tertiary Education Subsidy Program: Context, Input, Process, and Product (2024)* - [PIDS Discussion Paper Series No. 2024-22](https://pidswebs.pids.gov.ph/CDN/document/pidsdps2422.pdf)

## Overview

This Spring Boot REST API powers three role-based portals:
- **Students:** Complete a profile once, discover scholarships ranked by eligibility and match score, verify their TOR before applying, track or cancel applications, and coordinate grant claiming after approval.
- **Scholarship Providers:** Publish and manage scholarship programs, review prioritized applicants in the evaluation pipeline, and message approved scholars.
- **System Admins:** Manage provider and student accounts, monitor dashboard metrics and reports, handle archiving/retention, and audit platform activity.

## Features

- **SAW Eligibility & Match Scoring:** Checks hard eligibility rules and ranks scholarships by weighted match percentage.
- **Automated TOR / Grade Slip Verification:** Validates uploaded PDFs and images with Apache Tika, extracts text via PDFBox and Tess4J OCR, and verifies name, GWA, and academic details.
- **Role-Based Access & Ownership Checks:** Stateless JWT auth with `@PreAuthorize` (`STUDENT`, `PROVIDER`, `ADMIN`) and service-level IDOR checks.
- **Google OAuth2 & Email OTP MFA:** Supports local login, student Google Sign-In, refresh token rotation, password reset OTPs, and configurable email MFA.
- **Post-Approval Grant Coordination:** Providers send coordination notices, scholars submit contact info, and both sides can message inside approved applications.
- **PII Encryption & Audit Trail:** AES-256-GCM field encryption at rest and system-wide audit logs with CSV export.

## Algorithms & Processing Pipelines

### 1. Simple Additive Weighting (SAW) Scholarship Matching
`ScholarshipEligibilityScoringService` validates hard rules (deadline, remaining slots, minimum GWA, target course, year level) and computes a 0-100% match score sorted by `eligible` -> `matchScore` -> `applicationEnd`:

| Criterion | Weight | Scoring Logic |
| --------- | ------ | ------------- |
| **GWA Fit** | `35%` | Rewards meeting or exceeding the minimum GWA cutoff with headroom scaling |
| **Target Course Alignment** | `30%` | Full score for open programs, exact matches, or course-group keyword matches |
| **Year Level Alignment** | `20%` | Full score for `ANY` or matching year level |
| **Slot Availability Ratio** | `15%` | Ratio of remaining slots (`slotsLeft / slotsAvailable`) |

### 2. Automated TOR / Grade Slip Verification Pipeline
1. **File Signature & Size Check:** Apache Tika inspects raw file bytes (PDF/image only, max 5 MB).
2. **Text Extraction & OCR:** `PdfTorTextExtractor` uses PDFBox and falls back to 250 DPI Tess4J OCR (up to 3 pages) for scanned PDFs; `ImageOcrTorTextExtractor` runs Tess4J OCR directly on images.
3. **Profile & Cutoff Matching:** Regex and token matching verify student name (`First Last`, `Last, First`, middle name/initial), GWA (against profile and enforced scholarship cutoff), school, course, and year level, tagging each application as `FULL_MATCH`, `NEEDS_REVIEW`, or `REJECTED`.

## Tech Stack

| Layer | Technology |
| ----- | ---------- |
| Language & Framework | Java 25, Spring Boot 4.1.3, Spring Security, Spring Data JPA |
| Database & Migrations | PostgreSQL, Flyway (`V1`-`V11`, `hibernate.ddl-auto=validate`) |
| Auth & Encryption | JJWT 0.12.6, BCrypt, Google OAuth2, Email OTP MFA, AES-256-GCM |
| Document & OCR | Apache Tika 3.1.0, Apache PDFBox 3.0.4, Tess4J 5.14.0 |
| API Docs & Mail | springdoc-openapi 3.2.0, Spring Boot Starter Mail, Lombok |

## Getting Started

**Requirements:** JDK 25 and PostgreSQL.

```bash
git clone https://github.com/jeremiahmadronio/escholar-backend.git
cd escholar-backend
./mvnw spring-boot:run   # Windows: .\mvnw.cmd spring-boot:run
```

Create an empty PostgreSQL database (e.g., `escholar`); Flyway runs migrations `V1`-`V11` automatically on startup. Once running, explore the API at `http://localhost:8080/swagger-ui/index.html` (OpenAPI JSON: `/v3/api-docs`).

<details>
<summary>Environment Variables</summary>

All values in `src/main/resources/application.properties` are loaded strictly from environment variables (never commit your real `.env`):

| Variable | Description |
| -------- | ----------- |
| `DB_URL` | PostgreSQL JDBC URL (e.g. `jdbc:postgresql://localhost:5432/escholar`) |
| `DB_USERNAME` | PostgreSQL username |
| `DB_PASSWORD` | PostgreSQL password |
| `JWT_SECRET` | Secret key used to sign JWT access tokens |
| `JWT_EXPIRY` | Access token expiration in milliseconds |
| `AES_SECRET` | Base64-encoded 32-byte (256-bit) AES key for PII encryption |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins allowed by CORS |
| `ROOT_ADMIN_SEED_ENABLED` | Set `true` to auto-seed the initial admin account on startup |
| `ROOT_ADMIN_USERNAME` | Username for the seeded root admin |
| `ROOT_ADMIN_EMAIL` | Email address for the seeded root admin |
| `ROOT_ADMIN_PASSWORD` | Password for the seeded root admin |
| `GOOGLE_CLIENT_ID` | Google OAuth2 client ID for Student Google Sign-In |
| `GOOGLE_CLIENT_SECRET` | Google OAuth2 client secret |
| `MAIL_HOST` | SMTP host (e.g. `smtp.gmail.com`) |
| `MAIL_PORT` | SMTP port (e.g. `587`) |
| `MAIL_USERNAME` | SMTP sender email address |
| `MAIL_PASSWORD` | SMTP password or Gmail App Password |
| `UPLOAD_DIR` | Local directory for uploaded files and Tess4J `tessdata` |

</details>

## Core Endpoints

Full request/response schemas and route parameters are available in Swagger UI (`/swagger-ui/index.html`).

| Module | Base Path | Purpose |
| ------ | --------- | ------- |
| **Auth & MFA** | `/api/auth` | Registration, login, Google OAuth, email OTP MFA, password reset, session info |
| **Student Profile & Settings** | `/api/student/profile`, `/api/student/settings` | Student onboarding, profile editing, photo upload, password updates |
| **Student Scholarships** | `/api/student/scholarships` | SAW-ranked scholarship discovery, details, and bookmarks |
| **Student Applications** | `/api/student/applications` | TOR verification, submission, tracking, cancellation, contact info, messaging |
| **Provider Scholarships** | `/api/provider/scholarships` | Program CRUD, KPIs, publish/close status, duplication, soft delete |
| **Provider Applications** | `/api/provider/applications` | Applicant pipeline review, decisions, active scholar notices, messaging |
| **Provider Settings** | `/api/provider/settings` | Provider representative profile, logo upload, password updates |
| **Admin Providers & Students** | `/api/providers`, `/api/admin/students` | Account onboarding, documents, lock/archive/delete/restore lifecycle, activity logs |
| **Admin Ops & Reports** | `/api/admin/dashboard`, `/reports`, `/archive`, `/audit-logs`, `/settings` | Dashboard KPIs, system health, trends, archive table, audit CSV export |

## Architecture & Database Design

For design patterns, request layers, and the full sub-package tree, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

### System Overview
<p align="center"><a href="readme_images/arch.png" target="_blank"><img src="readme_images/arch.png" alt="eScholar System Architecture Diagram" width="100%" /></a></p>

### Use Case Diagram
<p align="center"><a href="readme_images/use_case.png" target="_blank"><img src="readme_images/use_case.png" alt="eScholar Use Case Diagram" width="100%" /></a></p>

### Database Schema (19 Tables, Flyway `V1`-`V11`)

#### Users, Auth, Profiles, and Audit
<p align="center"><a href="readme_images/erd_1.png" target="_blank"><img src="readme_images/erd_1.png" alt="Users, Profiles, and Audit ERD" width="100%" /></a></p>

#### Scholarships, Applications, and Coordination
<p align="center"><a href="readme_images/erd_2.png" target="_blank"><img src="readme_images/erd_2.png" alt="Scholarships and Applications ERD" width="100%" /></a></p>

## Project Structure

```
src/main/java/egov/scholarship/escholar/
├── admin/         # Dashboard, system health, reports, admin settings
├── application/   # Student & provider application flows, TOR OCR, messaging
├── archive/       # Archived and soft-deleted account tracking
├── auth/          # Login, registration, Google OAuth, MFA, password reset
├── provider/      # Provider onboarding, documents, status lifecycle, settings
├── scholarship/   # Program CRUD, KPIs, SAW matching, saved scholarships
├── student/       # Student onboarding, settings, admin student management
└── shared/        # Audit logs, security/JWT/AES, file storage, mail, exceptions
```

## Security

- **Auth & RBAC:** BCrypt password hashing, stateless signed JWTs with SHA-256 hashed refresh tokens, `@PreAuthorize` role enforcement, and service-level ownership checks.
- **Data & Query Safety:** AES-256-GCM field encryption for PII (`AttributeConverter`), parameterized JPQL/JPA queries, Jakarta Bean Validation (`@Valid`), Apache Tika file signature checks, path-traversal safe storage, and strict CORS origins.

## Authors

**Jeremiah D. Madronio** - BS Information Technology (2026)

## License

Copyright (c) 2026 Jeremiah D. Madronio. All Rights Reserved. Shared for viewing and academic review; copying, modifying, or redistributing requires written permission.

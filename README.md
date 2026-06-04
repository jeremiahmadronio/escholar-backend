# eScholar Backend

**eScholar: A Centralized Scholarship Discovery, Matching, and Application Management System** built to connect Filipino students with verified scholarship providers.

This repository contains the Spring Boot REST API that powers the platform.

> **Frontend Repository:** [https://github.com/jeremiahmadronio/escholar-frontend](https://github.com/jeremiahmadronio/escholar-frontend)

## Problem Statement

One of the biggest challenges every Filipino student faces is finding and applying for a scholarship that actually matches their eligibility. Requirements are scattered across different agencies and organizations, making discovery, qualification checks, and document submission much more stressful than they should be.

For example, out of **100,000 to 120,000 applicants** for the DOST scholarship, only about **10% are accepted**, leaving **90% without a scholarship** even though other government, LGU, NGO, and private grants may still fit their profile.

> Reference: *An Evaluation of the Tertiary Education Subsidy Program: Context, Input, Process, and Product (2024)* — [PIDS Discussion Paper Series No. 2024-22](https://pidswebs.pids.gov.ph/CDN/document/pidsdps2422.pdf)

## Overview

eScholar centralizes scholarship discovery, eligibility matching, document verification, and application review into one platform with three role-based portals:

- **Students** complete their academic profile once, browse scholarships ranked by eligibility and match score, bookmark grants, verify their Transcript of Records (TOR) before applying, track or cancel applications, and coordinate grant claiming once approved.
- **Scholarship Providers** publish and manage scholarship programs (benefits, GWA cutoffs, target courses, required documents, and essay prompts), review prioritized applicants in the evaluation pipeline, and message approved scholars for grant coordination.
- **System Admins** onboard and manage provider and student accounts, monitor dashboard metrics and reports, handle account archiving and retention, and audit platform activity.

## Features

- **Eligibility & Match Scoring (SAW):** Automatically checks student eligibility and ranks scholarships by match percentage based on GWA, course alignment, year level, and remaining slots.
- **Automated TOR / Grade Slip Verification:** Validates uploaded PDF and image files using Apache Tika, extracts text with Apache PDFBox and Tess4J OCR, and cross-checks student identity, GWA, school, course, and year level before submission.
- **Multi-Role Access Control:** Strict role-based endpoints (`STUDENT`, `PROVIDER`, `ADMIN`) backed by stateless JWT authentication and service-level ownership checks.
- **Google OAuth2 & Email OTP MFA:** Supports local email/password login, Google Sign-In for students, refresh token rotation, email OTP password resets, and configurable email MFA for admins and providers.
- **Post-Approval Grant Coordination:** Allows providers to send coordination notices, students to submit contact details, and both sides to exchange messages inside an approved application.
- **Account Lifecycle & Archive Management:** Supports locking/unlocking, archiving, soft deletion, restoration, and permanent purge workflows, automatically closing pending applications when a provider is archived or removed.
- **Field-Level PII Encryption & Audit Trail:** Encrypts sensitive fields at rest with AES-GCM and logs administrative, provider, and account actions to `audit_logs` with CSV export.

## Algorithms & Processing Pipelines

### 1. Simple Additive Weighting (SAW) Scholarship Matching

Implemented in `ScholarshipEligibilityScoringService`, every active published scholarship is evaluated against the student's profile using two layers:

1. **Hard Eligibility Checks:** Verifies application deadline, available slots, enforced minimum GWA cutoff, target course group, and required year level. Missing or unmet requirements are returned as clear `ineligibleReasons`.
2. **Weighted Match Score (0–100%):** Computes a normalized score using Simple Additive Weighting:

| Criterion | Weight | Scoring Logic |
| --------- | ------ | ------------- |
| **GWA Fit** | `35%` | Rewards meeting or exceeding the minimum GWA cutoff with headroom scaling; penalizes scores below the cutoff |
| **Target Course Alignment** | `30%` | Full score for open programs, exact course matches, or keyword-group matches (e.g., STEM/IT, Engineering, Health Sciences) |
| **Year Level Alignment** | `20%` | Full score for `ANY` or matching year level |
| **Slot Availability Ratio** | `15%` | Ratio of remaining slots (`slotsLeft / slotsAvailable`) |

Results on the student discovery feed are sorted by: `eligible` (eligible first) -> `matchScore` (highest first) -> `applicationEnd` (nearest deadline first).

### 2. Automated TOR / Grade Slip Verification Pipeline

Implemented across `FileTypeValidationService`, `TorTextExtractorFactory`, and `TorVerificationService`:

1. **File Signature & Size Validation:** Uses **Apache Tika** to inspect actual file bytes (MIME signature check) rather than trusting file extensions, enforcing PDF/image types and a 5 MB limit.
2. **Text Extraction & OCR Fallback:**
   - **PDFs (`PdfTorTextExtractor`):** Extracts embedded text using **Apache PDFBox**. If extracted text is below 40 characters (scanned PDF), renders up to 3 pages at 250 DPI and runs **Tess4J** OCR.
   - **Images (`ImageOcrTorTextExtractor`):** Reads image bytes and runs **Tess4J** OCR (`eng.traineddata`).
3. **Identity, GWA & Academic Matching:**
   - Parses labeled fields (`Name`, `GWA/GPA`, `School`, `Course`, `Year Level`) using regex patterns.
   - Matches student names flexibly (`First Last`, `Last, First`, with middle name/initial checks) and validates extracted GWA against both the student profile and any enforced scholarship GWA cutoff.
   - Assigns an application priority flag:
     - `REJECTED`: Unreadable file, mismatched student name, missing/mismatched GWA, or below enforced scholarship GWA cutoff.
     - `FULL_MATCH`: Name, GWA, and all secondary profile fields match (surfaced at the top of the provider's Applicant Pipeline).
     - `NEEDS_REVIEW`: Name and GWA match, but one or more secondary fields (school, course, or year level) need manual provider review.

## Design Patterns

The backend applies several software design patterns to keep business logic modular and extensible:

| Pattern | Where It Is Used | Purpose |
| ------- | ---------------- | ------- |
| **Strategy + Factory** | `TorTextExtractor`, `PdfTorTextExtractor`, `ImageOcrTorTextExtractor`, `TorTextExtractorFactory` | Selects the right document extraction strategy (PDFBox vs. Tess4J OCR) at runtime based on detected MIME type |
| **Strategy + Factory** | `MfaProvider`, `EmailMfaService`, `MfaProviderFactory`, `MfaChannel` | Decouples OTP delivery and verification from `AuthService` so additional channels (e.g., TOTP/SMS) can be added without modifying auth flows |
| **Adapter / Converter** | `AesStringConverter`, `AesLocalDateConverter` | JPA `AttributeConverter` implementations that transparently encrypt and decrypt PII columns with AES-GCM on database read/write |
| **Facade / Delegation** | `ProviderScholarshipService`, `StudentApplicationService`, `StudentScholarshipService`, `AuthService` | Splits large domain responsibilities into focused query, sync, scoring, OAuth, password-reset, and coordination services while keeping controller contracts clean |
| **Chain of Responsibility** | `SecurityConfig` (`SecurityFilterChain`) + `JwtAuthenticationFilter` | Processes CORS, stateless session policy, JWT token validation, and role authorization in sequence before requests hit controllers |
| **Centralized Exception Handling** | `GlobalExceptionHandler` (`@RestControllerAdvice`) | Maps domain exceptions, validation errors, and database integrity violations into a consistent `ErrorResponse` format |

## Tech Stack

| Layer | Technology |
| ----- | ---------- |
| Language | Java 25 |
| Framework | Spring Boot 4.1.3, Spring Security, Spring Web MVC, Spring Data JPA |
| Database & Migrations | PostgreSQL, Flyway (`V1`–`V11`, `hibernate.ddl-auto=validate`) |
| Authentication | JJWT 0.12.6, BCrypt, Google OAuth2 ID Token Verification, Email OTP MFA |
| Document & OCR Pipeline | Apache Tika 3.1.0, Apache PDFBox 3.0.4, Tess4J 5.14.0 |
| Encryption | AES-256-GCM (`AesEncryptionService`) |
| Email | Spring Boot Starter Mail (SMTP) |
| API Documentation | springdoc-openapi-starter-webmvc-ui 3.2.0 |
| Utilities & Build | Maven Wrapper, Lombok |

## Getting Started

**Requirements:** JDK 25 and PostgreSQL.

### 1. Clone and configure

```bash
git clone https://github.com/jeremiahmadronio/escholar-backend.git
cd escholar-backend
```

Create a `.env` file (or export environment variables in your IDE/shell) using the keys in [Environment variables](#environment-variables). Never commit your real `.env` file.

### 2. Create the PostgreSQL database

Create an empty database (for example, `escholar`). Flyway automatically runs all migrations (`V1` through `V11`) on application startup to create the 19 tables, indexes, and constraints.

```sql
CREATE DATABASE escholar;
```

### 3. Run the application

```bash
./mvnw spring-boot:run          # Windows CMD / PowerShell: .\mvnw.cmd spring-boot:run
```

### 4. Verify

The API runs on `http://localhost:8080` by default.

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- When `ROOT_ADMIN_SEED_ENABLED=true`, the initial `ADMIN` account is automatically seeded on first startup using `ROOT_ADMIN_USERNAME`, `ROOT_ADMIN_EMAIL`, and `ROOT_ADMIN_PASSWORD`.

### Build a jar

```bash
./mvnw clean package -DskipTests
```

### Environment variables

All configuration values in `src/main/resources/application.properties` are loaded from environment variables with no hardcoded fallbacks:

| Variable | Description |
| -------- | ----------- |
| `DB_URL` | PostgreSQL JDBC URL (e.g. `jdbc:postgresql://localhost:5432/escholar`) |
| `DB_USERNAME` | PostgreSQL username |
| `DB_PASSWORD` | PostgreSQL password |
| `JWT_SECRET` | Secret key used to sign JWT access tokens |
| `JWT_EXPIRY` | Access token expiration time in milliseconds |
| `AES_SECRET` | Base64-encoded 32-byte (256-bit) AES key for PII encryption |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins allowed by CORS (e.g. `http://localhost:5173`) |
| `ROOT_ADMIN_SEED_ENABLED` | Set `true` to auto-seed the initial admin account on startup |
| `ROOT_ADMIN_USERNAME` | Username for the seeded root admin account |
| `ROOT_ADMIN_EMAIL` | Email address for the seeded root admin account |
| `ROOT_ADMIN_PASSWORD` | Password for the seeded root admin account |
| `GOOGLE_CLIENT_ID` | Google OAuth2 client ID for Student Google Sign-In |
| `GOOGLE_CLIENT_SECRET` | Google OAuth2 client secret |
| `MAIL_HOST` | SMTP host (e.g. `smtp.gmail.com`) |
| `MAIL_PORT` | SMTP port (e.g. `587`) |
| `MAIL_USERNAME` | SMTP sender email address for OTP and account emails |
| `MAIL_PASSWORD` | SMTP password or Gmail App Password |
| `UPLOAD_DIR` | Local directory for uploaded files and Tess4J `tessdata` |

## API Documentation

With the server running:

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`

All endpoints require a `Bearer <token>` JWT header except `/api/auth/**` (excluding `/api/auth/me`), public `GET` logo/photo endpoints, and Swagger/OpenAPI routes.

### Core endpoints

| Module | Base Path | Core Routes | Purpose |
| ------ | --------- | ----------- | ------- |
| **Auth & MFA** | `/api/auth` | `POST /register`, `POST /login`, `POST /google`, `POST /mfa/verify`, `POST /forgot-password`, `POST /forgot-password/reset`, `GET /me` | Student registration, password/Google login, email OTP MFA, password reset, session lookup |
| **Student Profile & Settings** | `/api/student/profile`<br>`/api/student/settings` | `GET /me`, `PUT /setup`, `GET /profile`, `PUT /profile`, `PATCH /password`, `POST /photo` | Student onboarding, profile editing, photo upload, password update |
| **Student Scholarships** | `/api/student/scholarships` | `GET /`, `GET /saved`, `GET /{id}`, `POST /{id}/save`, `DELETE /{id}/save` | SAW-ranked scholarship discovery, eligibility breakdown, bookmarking |
| **Student Applications** | `/api/student/applications` | `POST /{scholarshipId}/verify-tor`, `POST /{scholarshipId}`, `GET /`, `GET /stats`, `GET /{id}`, `PATCH /{id}/cancel`, `PATCH /{id}/contact-info`, `GET / POST /{id}/messages` | TOR pre-verification, application submission, tracking, cancellation, grant contact submission, messaging |
| **Provider Scholarships** | `/api/provider/scholarships` | `GET /kpis`, `GET /`, `GET /{id}`, `POST /`, `PUT /{id}`, `PATCH /{id}/status`, `POST /{id}/duplicate`, `DELETE /{id}` | Scholarship program CRUD, KPIs, publishing/closing, duplication, soft delete |
| **Provider Applications** | `/api/provider/applications` | `GET /stats`, `GET /`, `GET /{id}`, `PATCH /{id}/decision`, `GET /scholars`, `PATCH /{id}/scholar-notice`, `GET / POST /{id}/messages` | Applicant pipeline review, approval/rejection, active scholar notices, messaging |
| **Provider Settings** | `/api/provider/settings` | `GET /profile`, `PUT /profile`, `PATCH /password`, `POST /logo` | Provider representative profile, logo upload, password update |
| **Admin Provider Management** | `/api/providers` | `POST /`, `GET /table`, `GET /{id}`, `PUT /{id}`, `PATCH /{id}/lock`, `PATCH /{id}/archive`, `DELETE /{id}/temporary`, `DELETE /{id}/permanent`, `PATCH /{id}/restore`, `GET /{id}/scholarships`, `GET /{id}/activity` | Provider onboarding, verification documents, status lifecycle, scholarship and activity inspection |
| **Admin Student Management** | `/api/admin/students` | `GET /table`, `GET /{id}`, `GET /{id}/scholarships`, `GET /{id}/activity`, `PATCH /{id}/lock`, `PATCH /{id}/archive`, `DELETE /{id}/temporary`, `DELETE /{id}/permanent`, `PATCH /{id}/restore` | Student directory, active scholarships, activity logs, account status management |
| **Admin Dashboard, Reports & Ops** | `/api/admin/dashboard`<br>`/api/admin/reports`<br>`/api/admin/archive`<br>`/api/admin/audit-logs`<br>`/api/admin/settings` | `GET /overview`, `GET /health`, `GET /stats`, `GET /table`, `GET /export` | Dashboard KPIs, system health check, registration/application trends, archive management, audit log table & CSV export |

## Architecture

### System overview

<p align="center">
  <a href="readme_images/arch.png" target="_blank">
    <img src="readme_images/arch.png" alt="eScholar System Architecture Diagram" width="100%" />
  </a>
</p>

The architecture is organized into four layers:

1. **Client Tier:** Students, Scholarship Providers, and System Admins interact with the React + TypeScript frontend, which communicates with the backend over HTTPS using JWT Bearer tokens.
2. **Security & Auth Layer:** Spring Security (`JwtAuthenticationFilter`) validates tokens and enforces role-based `@PreAuthorize` checks, alongside Google OAuth2 and Email OTP MFA.
3. **Domain Modules & Shared Services:** Modular Spring services (`auth`, `student`, `provider`, `scholarship`, `application`, `admin`, `archive`) backed by shared components for TOR extraction/OCR, AES-256-GCM encryption, audit logging, async SMTP mail, and safe file storage.
4. **Data & Storage Layer:** PostgreSQL (19 tables managed by Flyway migrations) and server file storage (`uploads/`) for TOR files, requirement attachments, provider verification documents, and profile photos/logos.

### Use Case Diagram

How Students, Scholarship Providers, and System Admins interact with the platform:

<p align="center">
  <a href="readme_images/use_case.png" target="_blank">
    <img src="readme_images/use_case.png" alt="eScholar Use Case Diagram" width="100%" />
  </a>
</p>

### Request Layers

Each domain follows a consistent layered structure:

```mermaid
flowchart LR
    C[Client] -->|HTTPS + JWT| F[JWT Filter]
    F --> CT[Controller]
    CT --> SV[Service]
    SV --> RP[Repository]
    RP --> DB[(PostgreSQL)]
    CT -.- DTO[DTO]
    SV -.- MD[Model / Entity]
```

| Layer | Responsibility |
| ----- | -------------- |
| **Controller** | Maps HTTP routes, validates request DTOs (`@Valid`), enforces `@PreAuthorize` role rules, returns `ApiResponse` |
| **Service** | Business rules, transactions (`@Transactional`), SAW scoring, TOR verification, ownership checks, audit logging |
| **Repository** | Parameterized Spring Data JPA and JPQL queries |
| **Model** | JPA entities mapped to Flyway-managed PostgreSQL tables |
| **DTO** | Immutable Java records for API request and response payloads |

### Database Design

The PostgreSQL schema consists of **19 tables** managed through Flyway migrations (`V1__init.sql` to `V11__create_application_messages.sql`). Click either diagram to view in full resolution.

#### Entity Relationship Diagram — Users, Auth, Profiles, and Audit
*(Users, Credentials, OAuth Accounts, Refresh Tokens, Admin/Student/Provider Profiles, Provider Documents, and Audit Logs)*

<p align="center">
  <a href="readme_images/erd_1.png" target="_blank">
    <img src="readme_images/erd_1.png" alt="Users, Profiles, and Audit ERD" width="100%" />
  </a>
</p>

#### Entity Relationship Diagram — Scholarships, Applications, and Coordination
*(Scholarships, Requirements, Essay Prompts, Target Courses, Priority Sectors, Saved Scholarships, Applications, Documents, Essay Answers, and Messages)*

<p align="center">
  <a href="readme_images/erd_2.png" target="_blank">
    <img src="readme_images/erd_2.png" alt="Scholarships and Applications ERD" width="100%" />
  </a>
</p>

## Project Structure

```
src/main/java/egov/scholarship/escholar/
├── admin/               # Admin dashboard, system health, reports, and settings
├── application/
│   ├── controller/      # Student and provider application endpoints
│   ├── dto/             # Pipeline, TOR verification, contact, and messaging DTOs
│   ├── model/           # Application, documents, essay answers, messages, status enum
│   ├── repository/      # Parameterized application queries
│   └── service/
│       └── tor/         # Strategy + Factory TOR text extractors (PDFBox, Tess4J)
├── archive/             # Archive stats and archived/soft-deleted account table
├── auth/
│   ├── controller/      # Login, register, Google OAuth, MFA, password reset
│   ├── dto/             # Auth request and response records
│   ├── model/           # User, credentials, OAuth accounts, refresh tokens
│   ├── repository/      # User and token repositories
│   ├── seeder/          # Startup root admin account seeder
│   └── service/
│       └── mfa/         # Strategy + Factory MFA channel providers
├── provider/            # Provider onboarding, documents, logo, status, settings
├── scholarship/         # Provider CRUD/KPIs, student discovery, SAW scoring, bookmarks
├── student/             # Student onboarding, settings, admin student management
└── shared/
    ├── audit/           # Audit log entity, repository, service, controller
    ├── dto/             # ApiResponse, ErrorResponse, PageResponse
    ├── enums/           # Role, Status, DeleteStage, DocType, OauthProvider, OrganizationType
    ├── exception/       # Custom API exceptions and GlobalExceptionHandler
    ├── mail/            # Async SMTP mail service
    ├── security/        # SecurityConfig, JWT filter/service, AES-GCM converters, temp password generator
    └── storage/         # Safe file storage and Apache Tika MIME validation

src/main/resources/
├── application.properties
├── db/migration/        # Flyway SQL migrations (V1–V11)
└── tessdata/
    └── eng.traineddata  # English OCR traineddata for Tess4J
```

## Security

- **Authentication & Sessions:** Passwords are hashed with BCrypt. Sessions use stateless signed JWT access tokens with SHA-256 hashed refresh tokens.
- **Role-Based Access & Ownership Checks:** `@EnableMethodSecurity` with `@PreAuthorize` on protected controllers (`ADMIN`, `PROVIDER`, `STUDENT`), paired with service-layer ownership checks to prevent cross-account access (IDOR).
- **Field-Level Encryption:** Sensitive fields (contact numbers, street addresses, birthdates, recovery emails, TIN/registration numbers, and essay answers) are transparently encrypted using AES-256-GCM via JPA `AttributeConverter`.
- **SQL Injection & Input Validation:** All database queries use Spring Data JPA derived methods or named-parameter JPQL (`:param`), with Jakarta Bean Validation (`@Valid`) on incoming payloads.
- **File Upload Safety:** Apache Tika inspects raw file signatures before processing or storage, size limits are enforced, and `FileStorageService` normalizes paths to prevent directory traversal.
- **CORS Whitelist:** Only origins listed in `CORS_ALLOWED_ORIGINS` are permitted to call the API.

## Authors

**Jeremiah D. Madronio**

BS Information Technology · 2026

## License

Copyright (c) 2026 Jeremiah D. Madronio. All Rights Reserved.

This project is shared for viewing and academic review. Copying, modifying, or redistributing it requires written permission from the author.

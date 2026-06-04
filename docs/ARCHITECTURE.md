# eScholar Backend Architecture Details

This document covers the internal design patterns, request layers, and full package structure of the eScholar backend.

## Design Patterns

The backend uses standard design patterns to keep business logic modular and easy to extend:

| Pattern | Where It Is Used | Purpose |
| ------- | ---------------- | ------- |
| **Strategy + Factory** | `TorTextExtractor`, `PdfTorTextExtractor`, `ImageOcrTorTextExtractor`, `TorTextExtractorFactory` | Picks the right document extraction strategy (PDFBox vs. Tess4J OCR) at runtime based on detected MIME type |
| **Strategy + Factory** | `MfaProvider`, `EmailMfaService`, `MfaProviderFactory`, `MfaChannel` | Keeps OTP delivery and verification separate from `AuthService` so new channels (such as TOTP or SMS) can be added without changing auth flows |
| **Adapter / Converter** | `AesStringConverter`, `AesLocalDateConverter` | JPA `AttributeConverter` classes that transparently encrypt and decrypt sensitive PII columns with AES-GCM on database read and write |
| **Facade / Delegation** | `ProviderScholarshipService`, `StudentApplicationService`, `StudentScholarshipService`, `AuthService` | Splits large domain responsibilities into focused query, sync, scoring, OAuth, password-reset, and coordination services while keeping controller contracts clean |
| **Chain of Responsibility** | `SecurityConfig` (`SecurityFilterChain`) + `JwtAuthenticationFilter` | Runs CORS, stateless session rules, JWT validation, and role checks in order before requests reach controllers |
| **Centralized Exception Handling** | `GlobalExceptionHandler` (`@RestControllerAdvice`) | Converts domain exceptions, validation errors, and database integrity errors into a consistent `ErrorResponse` JSON payload |

## Request Layers

Every domain module follows the same layered flow:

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
| **Controller** | Maps HTTP routes, validates request DTOs (`@Valid`), enforces `@PreAuthorize` role rules, and returns `ApiResponse` |
| **Service** | Holds business rules, `@Transactional` boundaries, SAW scoring, TOR verification, ownership checks, and audit logging |
| **Repository** | Runs parameterized Spring Data JPA derived queries and named-parameter JPQL queries |
| **Model** | JPA entities mapped to Flyway-managed PostgreSQL tables |
| **DTO** | Immutable Java records for API request and response payloads so entities are never exposed directly |

## Full Project Structure

```
src/main/java/egov/scholarship/escholar/
├── admin/
│   ├── controller/      # Dashboard, reports, and admin settings endpoints
│   ├── dto/             # Dashboard overview, system health, reports, settings records
│   ├── model/           # AdminProfile entity
│   ├── repository/      # AdminProfileRepository
│   └── service/         # Dashboard, health check, reports, and settings services
├── application/
│   ├── controller/      # Student and provider application endpoints
│   ├── dto/             # Pipeline, TOR verification, contact, and messaging DTOs
│   ├── model/           # Application, documents, essay answers, messages, status enum
│   ├── repository/      # Parameterized application queries
│   └── service/
│       └── tor/         # Strategy + Factory TOR text extractors (PDFBox, Tess4J)
├── archive/
│   ├── controller/      # Archive stats and table endpoints
│   ├── dto/             # ArchiveAccountSummaryResponse, ArchiveStatsResponse
│   └── service/         # AdminArchiveService
├── auth/
│   ├── controller/      # Login, register, Google OAuth, MFA, password reset
│   ├── dto/             # Auth request and response records
│   ├── model/           # User, credentials, OAuth accounts, refresh tokens
│   ├── repository/      # User and token repositories
│   ├── seeder/          # Startup root admin account seeder
│   └── service/
│       └── mfa/         # Strategy + Factory MFA channel providers
├── provider/
│   ├── controller/      # Provider management and provider settings endpoints
│   ├── dto/             # Provider create/update/summary/settings records
│   ├── model/           # ProviderProfile, ProviderDocument
│   ├── repository/      # Provider profile and document repositories
│   └── service/         # Provider onboarding, files, status lifecycle, settings, support
├── scholarship/
│   ├── controller/      # Provider CRUD and student discovery endpoints
│   ├── dto/             # Scholarship request, KPI, summary, and detail records
│   ├── model/           # Scholarship, requirements, essays, target courses, sectors, saved
│   ├── repository/      # Scholarship and child collection repositories
│   └── service/         # CRUD, query, child sync, SAW scoring, and bookmarks
├── student/
│   ├── controller/      # Admin student management, student profile, and settings endpoints
│   ├── dto/             # Student summary, detail, onboarding, and settings records
│   ├── model/           # StudentProfile entity
│   ├── repository/      # StudentProfileRepository
│   └── service/         # Student account, status lifecycle, profile, and settings services
└── shared/
    ├── audit/           # AuditLog entity, repository, service, controller, DTO
    ├── dto/             # ApiResponse, ErrorResponse, PageResponse
    ├── enums/           # Role, Status, DeleteStage, DocType, OauthProvider, OrganizationType
    ├── exception/       # Custom API exceptions and GlobalExceptionHandler
    ├── mail/            # Async SMTP mail service
    ├── security/        # SecurityConfig, JWT filter/service, AES-GCM converters, temp password generator
    └── storage/         # Safe file storage and Apache Tika MIME validation

src/main/resources/
├── application.properties
├── db/migration/        # Flyway SQL migrations (V1-V11)
└── tessdata/
    └── eng.traineddata  # English OCR traineddata for Tess4J
```

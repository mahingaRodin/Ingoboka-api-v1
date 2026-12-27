# Ingoboka engineering readiness review

**Meeting — READY WITH LIMITATIONS. Controlled pilot — NOT READY. Commercial deployment — NOT READY.** Scope is a supervised, local walkthrough with invented data. No production systems, live identity checks, payment rails, insurance contracts or partner approvals were used. The source repositories and running software were the basis of this review. This is an engineering assessment only.

## Customer journeys and evidence

| Area and previous risk | Change and evidence | Remaining boundary |
|---|---|---|
|Public trust — testimonials, insurer logos and speed claims implied external endorsement|Replaced affected marketing sections with platform capabilities. Kept existing branding and typography. Built the font locally. See comparison below.|Review every remaining static string, legal page and contact address with the business owner.|
|Pricing and language — sample premiums could be mistaken for offers|Labelled sample products and frequency, improved RWF formatting, terms and disclosure of exclusions. Updated English and Kinyarwanda strings and tested key parity and language switching.|Different public examples and seeded plans. No definitive household limit provided. Obtain bilingual sign-off and validate recommendations independently.|
|Authentication and consent — implicit acceptance and visible secrets|Removed default demo password display, reduced sensitive logging, separated optional communications and added explicit application declarations with actor, version, language and channel.|The agent records agreement. Independent authorization, withdrawal, evidence retention and version management need further work.|
|Payment and activation — premature activation or repeated confirmation|Owner-scoped local confirmation, validation, record locking, pending and failure handling, duplicate tests, retry and explicit simulation text. Verified successful and failed journeys in Chromium.|No real provider, custody, reversal or settlement. Conduct independent concurrency and reconciliation testing before any pilot.|
|Wallet and verification — simulated evidence could resemble cover|Marked demo records, card, PDF and verification. Public checks minimize identifying fields and exclude demo records from valid cover. Tested expiry logic, card download and verification URL.|Physical QR scanning, full lifecycle states and historical records need review. Some UI mappings simplify grace and lapse.|
|Claims and support — decisions could imply payment, no single complaint thread|Sample evidence, request for information, supplement, decision, appeal tests and explicit distinction between approval and settlement. Platform queue records reference, owner, assignment and updates. Browser verified the new ticket by ID.|No live payout, institution-specific ticket routing, formal response deadlines or external referral service.|
|USSD — phone possession, logs and implicit registration|Consent prompt and cancellation, session checks, web-generated access code and restricted simulation. Local menu accepted a valid code and denied reuse. Both prototype routes are disabled outside demo/development.|No live gateway or SMS verification. Fixture age is synthetic. New USSD profiles lack a verified web recovery path. Use a preverified citizen for the walkthrough.|
|Operations — unsafe defaults and misleading counts|Explicit mode checks, restricted seeding, synthetic roles, improved counts, ownership and organization tests.|No exhaustive access audit, tamper-proof ledger, reconciled pilot reporting, independent security assessment or incident exercise.|

## Interface evidence

| View | Original checkout | Revised demo |
|---|---|---|
|English desktop|[Before](bnr/before-en.png)|[After](bnr/landing-en.png)|
|Kinyarwanda phone|[Before](bnr/before-rw.png)|[After](bnr/landing-rw.png)|

The prototype notice changes the first screen while retaining the original visual identity. The original was served from a separate checkout of HEAD. The revised application used the Next production build with demo variables. The captures are illustrative, not pixel comparisons. Also see [payment](bnr/payment.png), [failure](bnr/payment-failed.png) and [verification](bnr/qr.png).

## Test record and reproduction

- Use the [runbook](DEMO_RUNBOOK.md) and [environment guide](ENVIRONMENT_CONFIGURATION.md). Tested locally with Java 21, Maven 3.9, PostgreSQL 16, Redis 7 and Node 26. No migrations were applied to a shared database.
- Default container discovery returned HTTP 400 and initially skipped integration checks. A separate local Docker PostgreSQL database named ingoboka and disposable Redis enabled the full suite. The integration harness can change data. Never use the rehearsal database or a shared store for tests.
- API command from ingoboka-api — `mvn.cmd "-Dintegration=true" "-Dintegration.local=true" "-Dintegration.jdbc.url=jdbc:postgresql://127.0.0.1:55439/ingoboka" "-Dintegration.redis.port=56389" package`. The local test override requires credentials matching the test configuration. Flyway applied through V31. The final package run passed 95 tests with zero failures, errors or skips.
- Web from ingoboka-platform — `npm.cmd ls --depth=0`, `node_modules/.bin/tsc.cmd --noEmit --incremental false`, `npm.cmd run lint`, `npm.cmd test`, `npm.cmd run build`. All succeeded with 12 passing unit checks. Existing avatar image lint warning and browser database freshness notice remain.
- Browser harness — provide playwright-core 1.60 in NODE_PATH, CHROMIUM_PATH to a compatible local executable, an existing private SCREENSHOT_DIR, DEMO_PASSWORD and PLATFORM_ADMIN_PASSWORD in a dedicated shell. Run `node scripts/demo-smoke.cjs`. Add CHECK_RECOVERY=1 on a fresh seed for the pending policy scenario. Run separately with VIEWPORTS=1 for both locales. The script writes synthetic data and allows only loopback application requests. A complaints refresh was cancelled on navigation after successful ticket creation. The same ticket was resolved. No uncaught page errors in completed journeys.
- Chromium exercised landing, citizen dashboard, products, claims and complaints in both languages at 360×800, 390×844, 430×932, 768×1024, 1024×768, 1366×768, 1440×900 and 1920×1080. No page-level horizontal overflow observed. This check does not establish keyboard, contrast, screen-reader, modal, every role or cross-browser conformance.
- Build the standard API image using `docker build -t ingoboka-bnr-check:local .`. For a runtime-only alternative place just the packaged v1-0.0.1-SNAPSHOT.jar in target/image, then run `docker build -f deploy/Dockerfile.demo -t ingoboka-demo:local target/image`. Both builds succeeded. The standard Dockerfile emitted a redundant target platform warning. Application startup was tested from the packaged jar. No full container deployment was tested.

## Deployment considerations

V30 adds nullable application consent metadata for compatibility, a user foreign key, language constraint and organization/actor/time index. It defaults policy demo flags to false. Never use this default to infer historical authenticity. Isolate old fixtures and classify them before migration. V31 creates platform tickets and update history, user references and owner/time and ticket/order indexes. Existing clients must submit current consent fields. Update API and clients together. Use backups and validate migration on a disposable clone before any approved upgrade.

## Decision gates

Before presenting, rehearse the three scenarios on a fresh dataset, verify both mode indicators, review the language with a fluent speaker and have screenshots ready. Stop if the interface suggests real cover. Before a pilot, obtain the decisions in the [gap register](REGULATORY_GAP_REGISTER.md), establish responsibility and exposure limits, verify identity, consent, data handling, complaint routes and exit procedures. Commercial use additionally requires tested provider integrations, audited authorization, monitoring, incident response, reconciliation, continuity and explicit authorization. See the [capability matrix](DEMO_VS_PRODUCTION.md).

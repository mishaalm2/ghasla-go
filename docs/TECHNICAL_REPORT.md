# Ghasla Go: Technical Report

University project by a team of five.

## 1. Problem and product vision

Washing, drying and folding take time, and customers who use a laundry still have to carry bags both ways and cannot tell where they are. Ghasla Go collects the bags, takes them to a laundry the customer chooses (a partner shop or the Ghasla Go facility), and returns them clean, with one tracked order, a fixed price per bag in SAR and cash on return.

**Target users:** residents of the Jeddah pilot zone, laundry staff, a dispatcher and delivery drivers.

## 2. From persona to features

**Persona:** Faisal, a busy resident of Al Rawdah. Goal: clean laundry without trips to the shop. Needs: a known price, a convenient pickup window, to see where the bags are. Pain points: lost or swapped items, no updates, waiting at home without knowing when.

**Scenario:** Faisal books two bags with a partner laundry for the 6 to 8 p.m. window. A driver seals and tags each bag, the laundry scans the same tags, washes and packs them, and a second trip returns them. Faisal gives his six digit code only when he receives his bags.

| User story (backlog) | Feature | Priority | Where it is implemented |
|---|---|---|---|
| US-01 Own records only | Sign-in, roles, ownership checks | P0 | `SecurityConfig`, services |
| US-02 Compare laundries | Provider list and listing editor | P0 | `ProviderService` |
| US-03 Book and cancel | Atomic slot reservation, idempotent booking | P0 | `BookingService` |
| US-04 Timeline | Order progress and history | P0 | `ViewMapper`, `customer.js` |
| US-05 Assign drivers | Dispatch board | P0 | `DispatchService` |
| US-06 Tag at pickup | Driver jobs, tag scan and check | P0 | `DriverService`, `driver.js` |
| US-07 Intake and ready | Laundry board and checklist | P0 | `LaundryService` |
| US-08 Verified return | Tags, code and cash checks | P0 | `service/handoff` |
| US-09 Failed trips | Fail, check-in, reschedule, reset | P1 | `DriverService`, `LaundryService`, `DispatchService` |
| US-10 Reconnect | Event IDs, cached job list | P1 | `EventRecorder`, `core.js`, `driver.js` |
| US-11 Release checks | Automated tests | P1 | `src/test` (partly, see section 7) |
| US-12 As a customer, I want to see which laundries are near me so I can choose the best one | Distance, explainable recommendation, map link | P1 (added after Sprint planning) | `NearbyService`, `customer.js` |
| US-13 As a laundry owner, I want to know how to join so I can receive orders | Partner page with proposed monthly plans and contact email | P2 (added after Sprint planning) | `partner.js` |

## 3. Architecture

```mermaid
flowchart TD
  C[Customer web] --> A
  O[Operations dashboard: laundry and dispatch] --> A
  D[Driver web, mobile browser] --> A
  A[HTTPS / JSON REST API] --> S[Authentication and access control]
  S --> V[Server validation]
  V --> B[Services: booking and handoff rules]
  B --> L[Activity logging]
  B --> R[Spring Data JPA: encryption, transactions, retries]
  R --> DB[(Relational database: H2 or MySQL)]
```

**Why this design**

- **One Spring Boot application in layers** (web, service, repository). A five person pilot in one zone does not need several services, and one deployable unit keeps custody changes inside one database transaction.
- **Relational database**: orders, trips, bags and events are strongly linked and need foreign keys, unique constraints and transactions.
- **REST with JSON**: the three clients share one API and the server enforces every rule.
- **Plain HTML, CSS and JavaScript**: no front-end build step, and a strict Content Security Policy is possible.
- **Driver interface as a mobile web page**, as in the Sprint plan (US-06).

**Change from earlier documents:** the SRS (Assignment 1) and the Assignment 3 diagram describe a native driver app (Android, and iOS in the diagram). The Scrum plan and this implementation use a mobile web page. Native-only items (push alerts, 48 dp device checks on Android 11+) are therefore not delivered.

## 4. Data design

```mermaid
erDiagram
  PROVIDERS ||--o{ PICKUP_SLOTS : offers
  PROVIDERS ||--o{ USERS : employs
  PROVIDERS ||--o{ ORDERS : handles
  USERS ||--o{ ORDERS : places
  PICKUP_SLOTS ||--o{ ORDERS : reserves
  ORDERS ||--o{ BAGS : contains
  ORDERS ||--o{ TRIPS : has
  ORDERS ||--o{ ORDER_EVENTS : records
  USERS ||--o{ TRIPS : drives
  TRIPS ||--o{ ORDER_EVENTS : during
  USERS ||--o{ AUTH_SESSIONS : owns

  PROVIDERS { bigint id PK
    string type
    int bag_limit
    decimal price_per_bag }
  USERS { bigint id PK
    string email UK
    string password_hash
    string role
    bigint provider_id FK }
  ORDERS { bigint id PK
    string reference UK
    string status
    string address_enc
    string return_code_enc
    string request_id }
  BAGS { bigint id PK
    bigint order_id FK
    string tag UK }
  TRIPS { bigint id PK
    string leg
    string status
    bigint driver_id FK }
  ORDER_EVENTS { bigint id PK
    string event_id UK
    string type
    string tags
    timestamp created_at }
```

The full schema is in `src/main/resources/schema.sql`.

### Order states

```mermaid
stateDiagram-v2
  [*] --> BOOKED
  BOOKED --> COLLECTED: driver tags all bags
  BOOKED --> CANCELLED: before collection
  COLLECTED --> AT_LAUNDRY: laundry scans same tags
  AT_LAUNDRY --> READY_FOR_RETURN: checklist complete, code generated
  READY_FOR_RETURN --> OUT_FOR_RETURN: return driver scans all tags
  OUT_FOR_RETURN --> DELIVERED: tags, code, cash
  OUT_FOR_RETURN --> READY_FOR_RETURN: failed return, laundry check-in
```

## 5. REST API

All bodies are JSON. Protected calls send `Authorization: Bearer <token>`. Errors have the shape `{code, message, fields}`.

| Method and path | Role | Purpose |
|---|---|---|
| POST /api/auth/register, /login, /logout; GET /me | Public / signed in | Accounts and sessions |
| GET /api/providers, /providers/{id}/slots, /meta | Public | Compare and browse |
| POST /api/providers/nearby | Public | Distance and recommendation for a position or district |
| GET, POST /api/customer/orders; GET /{ref}; POST /{ref}/cancel | Customer | Book, track, cancel |
| PUT /api/customer/profile; POST /deletion-request | Customer | Account and privacy |
| GET /api/driver/jobs | Driver | Own open trips |
| POST /api/driver/trips/{id}/check-tags, collect, deliver, fail, mismatch | Driver | Handoffs |
| GET, PUT /api/laundry/listing; GET /orders | Laundry staff | Own provider |
| POST /api/laundry/orders/{ref}/intake, ready, check-in, mismatch | Laundry staff | Handoffs |
| GET /api/dispatch/orders, /drivers | Dispatcher | Board |
| POST /api/dispatch/orders/{ref}/assign, reschedule, cancel, reset-code, resolve-incident | Dispatcher | Exceptions |

Status codes: 400 invalid input, 401 no or expired session, 403 forbidden, 404 not found, 409 stale transition, slot conflict or tag mismatch, 422 wrong return code, 423 code locked, 429 too many sign-in attempts.

## 6. Security, privacy and reliability (Assignment 3)

| Decision in Assignment 3 | Implementation |
|---|---|
| SQL injection: parameterized queries, reference format, limited DB role | JPA parameters, `OrderSupport.requireReference`, `db/mysql-setup.sql` |
| XSS: plain text output, Content Security Policy | DOM text nodes only (`core.js`), CSP header in `SecurityConfig` |
| Brute force: throttling, second factor, code rate limit | `LoginThrottle`, `TotpService`, `ReturnCodeVerifier` (5 attempts, dispatcher reset) |
| Authentication | Email and password; drivers, staff and dispatchers also need a TOTP code |
| Access control matrix | URL role rules plus ownership checks; separate response type per role |
| Encryption | Argon2id passwords; AES-256-GCM for addresses, notes, phone, return codes, authenticator secrets; key outside the database; TLS 1.2+ in the prod profile |
| Privacy | Six digit values masked in logs, addresses never logged; addresses purged 90 days after closing; deletion requests processed once no order is open |
| Input validation | Whole bag count within limit, Jeddah pilot districts, six digit code |
| Failure management | One transaction per change; request ID and event ID make retries safe |
| Reducing complexity | Return handoff split into `TagMatcher`, `ReturnCodeVerifier`, `CashConfirmation` |

**Location (US-12).** The position is sent in a POST body, used for one calculation and not stored or logged. The score is closeness 50%, price 20%, turnaround 15%, earliest pickup 15%. Beyond 25 km nothing is recommended. Distances are straight-line.

**Pickup windows.** Each laundry has its own start hours, and every window holds four orders.

**Subscriptions (US-13).** Laundry subscriptions are arranged by email. The application takes no payment, which keeps online payment outside the pilot scope. Plan prices are proposals, not agreed values.

**Known limits**

- Laundry staff cannot yet change their pickup hours from the listing screen.
- The pilot zone is checked against a district list, not by geocoding the address.
- Sign-in throttling is kept in memory, so it resets on restart and covers one server.
- There is no screen for provisioning staff, enrolling an authenticator or account recovery; demo accounts are seeded.
- The demo profile shows authenticator codes on screen and uses a public demo key. It listens on localhost only.
- Backup encryption is a deployment task, not part of the application.
- The session token is kept in `sessionStorage`; the CSP and text-only rendering reduce the risk of script theft.

## 7. Testing and reliability evidence

22 automated tests, all passing with `./mvnw test` (JDK 25, Java 21 target, H2).

| Level | What is checked |
|---|---|
| Unit (15) | Tag matching, code attempts and lock, cash confirmation, state transitions, address rule, TOTP (RFC 6238 vector), encryption, login throttling, distance and recommendation |
| Integration and system (7), real server and database | Full round trip with failed return; duplicate event creates one record; wrong tag and wrong code; 401/403 cases; second factor; input validation; idempotent booking and slot release; 12 simultaneous bookings never exceed capacity 4 |

A manual browser run completed a two-bag order from booking to delivery, including a wrong tag and a wrong code, and the Arabic layout was checked at phone width.

**Not yet done (NFR checks in the SRS)**

- NFR-01: the 10 minute test with 50 concurrent users.
- NFR-05: trials with three drivers.
- Camera scanning on real phones (it needs HTTPS and a browser with `BarcodeDetector`; manual entry is the fallback).
- Safari on iOS and Chrome on Android checks from the Definition of Done.

## 8. Agile and code management

Three two-week sprints as planned: S1 booking and tracking (US-01 to US-04, 21 points), S2 bags to the laundry (US-05 to US-07, 21 points), S3 return and pilot checks (US-08 to US-11, 23 points).

## 9. AI-assisted work

The implementation, automated tests and this draft were generated by Claude Code (Anthropic) from the team's SRS, Scrum plan and Assignment 3.

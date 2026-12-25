# Ghasla Go (غَسْلَة جو)

Laundry pickup and return for one pilot zone in Jeddah. Customers choose a laundry and book a pickup, drivers tag and scan every bag, the laundry checks the same tags, and the customer confirms the return with a six-digit code.

University project by a team of five. I was the Product Owner and did the code.

**Built with:** Java 21, Spring Boot, Spring Security, JPA, H2 and MySQL, and plain HTML, CSS and JavaScript. The pages work in Arabic and English.

## Run it (local demo)

Requirements: JDK 21 or newer, and internet access on the first run (Maven downloads the libraries). Maven itself is not needed.

On Windows, from this folder:

```powershell
.\run.ps1
```

Or on any system, with `JAVA_HOME` pointing to a JDK 21+:

```
./mvnw -DskipTests package
java -jar target/ghasla-go-1.0.0.jar
```

Open http://localhost:8080. The demo database is a file under `data/`; delete that folder to start again.

The home page can sort laundries by your position (the browser asks for permission) or by a district, and `#/partner` shows the join page for laundries. Set the real contact address in `ghasla.partner-email` ([application.yml](src/main/resources/application.yml)); the plan prices in `static/js/partner.js` are placeholders for the team to decide. Laundry coordinates are approximate demo values.

### Demo accounts

All use the password in `ghasla.demo.password` ([application-demo.yml](src/main/resources/application-demo.yml)). The sign-in page has a "Demo accounts" panel that fills the email and the authenticator code.

| Account | Role |
|---|---|
| faisal@ghaslago.test, sara@ghaslago.test | Customer |
| dispatch@ghaslago.test | Dispatcher |
| driver1@ghaslago.test, driver2@ghaslago.test | Driver |
| rawdah@ghaslago.test | Laundry staff, Al Rawdah Clean (partner) |
| safa@ghaslago.test | Laundry staff, Al Safa Laundry (partner) |
| facility@ghaslago.test | Laundry staff, Ghasla Go Laundry (in-house) |

## Live demo script (about 6 minutes)

1. **Faisal**: book 2 bags with Al Rawdah Clean.
2. **Dispatcher**: assign the pickup driver.
3. **Driver**: enter tags `BAG-1001`, `BAG-1002`, confirm pickup.
4. **Rawdah staff**: enter a wrong tag first (the handoff is blocked), then the right ones; tick the checklist and mark ready.
5. **Faisal**: show the return code.
6. **Dispatcher**: assign the return driver.
7. **Driver**: collect from the laundry, enter a wrong code (rejected), then the right code with cash confirmed.
8. **Faisal**: show the finished timeline.

For the failed-delivery case: after collection use "Report a failed attempt", then the laundry checks the bags back in and dispatch assigns a new return trip.

## Tests

```
./mvnw test
```

Reports are written to `target/surefire-reports/`.

## Production deployment

1. Create the MySQL 8 database with [db/mysql-setup.sql](db/mysql-setup.sql), then apply `src/main/resources/schema.sql` as an administrator.
2. Set the environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `GHASLA_DATA_KEY` (Base64 of 32 random bytes), `TLS_KEYSTORE`, `TLS_KEYSTORE_PASSWORD`.
3. Build with `./mvnw -DskipTests package` and start with `java -jar target/ghasla-go-1.0.0.jar --spring.profiles.active=prod`.
4. Provision staff accounts. The pilot has no administration screen, so this is a manual step.
5. Encrypt database backups and expire them within 30 days.

The `prod` profile has not been run against a real MySQL server yet.

## Documents

- [docs/TECHNICAL_REPORT.md](docs/TECHNICAL_REPORT.md): architecture, ER diagram, API, security, testing, Agile.

## Libraries and AI acknowledgement

Spring Boot (Web, Data JPA, Validation, Security), Hibernate, H2, MySQL Connector/J, Bouncy Castle (Argon2id), JUnit 5, AssertJ. The web interface uses no external library.

The code, its tests and the draft report were made with an AI coding agent (Claude Code, Anthropic) from the team's requirements, backlog and security assignment.

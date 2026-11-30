# Renewalphant

**A self-hosted watchdog for contract deadlines and recurring costs.** Renewalphant remembers when each of your contracts can be cancelled, warns you before a contract silently renews, and shows what your subscriptions and contracts cost per month, in one place, for one person.

![Renewalphant start page with sample data](docs/bilder/startseite.png)

> The app and its documentation are in German (Swiss spelling). Domain terms such as *Kündigungsstichtag* (last day to cancel) or *Laufzeitende* (end of term) are explained in the [glossary](GLOSSARY.md).

## What it does

- **Deadlines:** For every contract it works out the next *Kündigungsstichtag* (the last day a cancellation must reach the provider) and the end of the term, from the start date, term, notice period and renewal period. The start page leads with the most urgent deadline.
- **Timeline:** A timeline shows what comes up in the next 1, 4 or 12 months: deadlines, ends of term and the next payment of each subscription. Deadlines further out appear under “Später” (later), so no contract drops off the radar.
- **Costs:** Monthly and yearly totals in CHF, split into subscriptions and fixed-term contracts. Contracts in EUR or USD are converted with fixed rates you set yourself.
- **Notifications:** Reminders before a deadline by e-mail and/or push ([ntfy](https://ntfy.sh)), at lead times you choose.
- **Cancellation letter:** A ready-to-send cancellation letter as PDF or text, addressed to the provider and dated for the right deadline.
- **Sign-in:** One user, password plus TOTP code from an authenticator app.

## Stack

- **API first:** The HTTP API is specified in [`api/openapi.yaml`](api/openapi.yaml). The frontend's types are generated from it, and every backend response in the tests is validated against it ([ADR-0001](docs/adr/0001-openapi-first.md)).
- **Backend:** Kotlin, Ktor, Exposed and Flyway on SQLite ([ADR-0002](docs/adr/0002-sqlite.md)), split into `fachschicht` (domain rules), `persistenz`, `benachrichtigung` and `http`.
- **Frontend:** React, Vite, TanStack Router and Query, Tailwind CSS.
- **Operations:** Docker Compose behind Caddy, deployed by GitHub Actions on every push to `main`, with nightly SQLite backups.

The code uses German domain names on purpose ([ADR-0004](docs/adr/0004-deutsche-fachsprache-im-code.md)).

## Running it locally

You need JDK 21 and Node.js 24.

1. Create an Argon2id hash for your password (the command is in [`docs/betrieb.md`](docs/betrieb.md), section *`.env` auf dem Server*) and export it:

   ```bash
   export PASSWORT_HASH='$argon2id$v=19$m=…'
   ```

2. Set up the TOTP secret once and add it to your authenticator app:

   ```bash
   cd backend && ./gradlew :http:run --args=setup-totp
   ```

3. Start the backend (port 8080, database in `backend/daten/`):

   ```bash
   cd backend && ./gradlew :http:run
   ```

4. Start the frontend in a second terminal and open http://localhost:5173:

   ```bash
   npm --prefix frontend install && npm --prefix frontend run dev
   ```

## Tests

```bash
cd backend && ./gradlew test
```

```bash
npm --prefix frontend run build
```

```bash
bash deploy/test/betrieb-test.sh
```

The backend tests run the real Ktor app in-process against a fresh SQLite file per test and check every response against the OpenAPI spec. The frontend build includes type generation and type checking. The last command tests the deploy and backup scripts.

## Deployment

How the server is set up, how deploys and backups work and how to restore: [`docs/betrieb.md`](docs/betrieb.md) (German).

## Further reading

- [`GLOSSARY.md`](GLOSSARY.md): the domain language
- [`docs/adr/`](docs/adr/): architecture decisions
- [`docs/design/startseite.md`](docs/design/startseite.md): design of the start page

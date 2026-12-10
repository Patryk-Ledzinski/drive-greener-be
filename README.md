# Drive Greener – Backend

REST API for an electric vehicle charging application that helps users understand the UK electricity generation mix, find cleaner charging periods and reserve charging stations. Developed for the Codibly IT Academy 2026 recruitment assignment.

## Technology stack

- Java 21, Spring Boot, Gradle Wrapper
- Spring MVC, Spring Data JPA, Hibernate and Bean Validation
- PostgreSQL hosted on Neon; Flyway for database migrations
- JUnit 5, Mockito and Testcontainers
- Docker and Render for deployment

The React/TypeScript frontend is maintained separately in `drive-greener-fe`.

## Running locally

### Prerequisites

Java 21 and access to a PostgreSQL database (a local instance or a separate Neon development database). Docker is required to run the PostgreSQL integration tests. No separate Gradle installation is needed.

Create an empty database and provide the following environment variables in your IDE run configuration or terminal. The database role must have permission to create tables and execute migrations.

| Variable | Required | Default / example |
| --- | --- | --- |
| `DATABASE_URL` | Yes | `jdbc:postgresql://localhost:5432/drive_greener` (for Neon, append `?sslmode=require` and use its host) |
| `DATABASE_USERNAME` | Yes | PostgreSQL role |
| `DATABASE_PASSWORD` | Yes | PostgreSQL password |
| `PORT` | No | `8080` |
| `FRONTEND_URL` | No | `http://localhost:5173` (origin without trailing slash) |
| `SESSION_COOKIE_HTTP_ONLY` | No | `true` |
| `SESSION_COOKIE_SECURE` | No | `false` (set `true` for production HTTPS) |
| `SESSION_COOKIE_SAME_SITE` | No | `lax` |

Never commit actual credentials. Use a dedicated development database for local experiments.

Run from the repository root:

```bash
./gradlew bootRun
```

On Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

Flyway automatically creates the database schema and seeds three sample chargers. Hibernate validates the schema at startup. The API is available at `http://localhost:8080`; the root path is not a frontend page.

## API overview

| Method | Path | Description |
| --- | --- | --- |
| GET | `/api/energy/mix` | Daily generation mix and clean energy share for today, tomorrow and the day after tomorrow |
| GET | `/api/energy/best-window?hours=3` | Best continuous charging windows for tomorrow and the day after tomorrow (1–6 hours) |
| GET | `/api/chargers` | Available charger definitions |
| GET | `/api/chargers/{id}/reservations?from=...&to=...` | Occupied intervals overlapping the specified range; no owner details |
| GET | `/api/reservations` | Current session's reservations |
| POST | `/api/reservations` | Create a reservation |
| DELETE | `/api/reservations/{id}` | Cancel a reservation owned by the current session |
| GET | `/api/health` | Lightweight health check |

Dates used in reservation requests and availability queries are ISO-8601 timestamps (UTC recommended). Example reservation request (choose a future start time):

```json
{
  "chargerId": 1,
  "startTime": "2027-01-15T12:00:00Z",
  "durationHours": 3
}
```

A successful creation returns `201 Created` with the reservation ID, charger ID and name, start and end times, and duration. Cancellation returns `204 No Content`. Invalid input returns `400`, missing or inaccessible resources `404`, overlapping bookings `409`, rejected reservation write requests `403`, and upstream energy API failures `503`.

### Session handling

Call `GET /api/reservations` to establish a session before creating bookings. Preserve the session cookie in subsequent requests. Browser clients should use `credentials: "include"`. Both POST and DELETE reservation requests require the header `X-Drive-Greener-CSRF: 1`.

Example using curl (Bash; replace the example start date with a future date if necessary):

```bash
curl -c cookies.txt http://localhost:8080/api/reservations
curl -b cookies.txt -c cookies.txt -X POST http://localhost:8080/api/reservations \
  -H 'Content-Type: application/json' \
  -H 'X-Drive-Greener-CSRF: 1' \
  -d '{"chargerId":1,"startTime":"2027-01-15T12:00:00Z","durationHours":3}'
curl -b cookies.txt http://localhost:8080/api/reservations
# Replace 1 with the reservation ID returned by POST.
curl -b cookies.txt -X DELETE http://localhost:8080/api/reservations/1 \
  -H 'X-Drive-Greener-CSRF: 1'
```

Keep the cookie file local and delete it after testing.

## Key design decisions

### Architecture and persistence

The backend is organized by feature (`energy`, `charger`, `reservation`, `common`), with controllers, services, repositories and DTOs where appropriate. This keeps HTTP handling, business rules and persistence separate without introducing unnecessary abstraction. Java records represent API DTOs rather than exposing JPA entities directly.

PostgreSQL provides relational integrity and transaction support. The schema contains chargers and reservations, linked by a foreign key. Database constraints enforce valid reservation durations and timestamp ordering. Flyway keeps schema changes reproducible and versioned; Hibernate validates rather than modifies the schema automatically.

### Energy data and incomplete forecasts

The energy module uses the public [Carbon Intensity API](https://carbon-intensity.github.io/api-definitions/?shell#get-generation-from-to). Clean energy is defined as the sum of biomass, nuclear, hydro, wind and solar shares, as specified by the assignment.

The API client uses Spring RestClient with connection and read timeouts. The service validates half-hour intervals, removes duplicate starts and rejects incomplete or invalid fuel mixes. Each usable interval must contain all nine expected fuel types, with individual percentages between 0 and 100 and a total between 99 and 101 to accommodate upstream rounding. Clean energy above 100% is rejected.

Daily averages use the same set of valid intervals for every fuel. Responses include `availableIntervals`, `expectedIntervals` and `complete` so the frontend can distinguish complete data from partial forecasts. A day without valid data has an empty mix and a null clean energy percentage. Missing values are not fabricated.

Calendar days use `Europe/London`, while timestamps use UTC instants. Expected interval counts are 46, 48 or 50 depending on daylight saving time. BigDecimal arithmetic avoids floating-point comparison errors; averages are rounded to two decimal places only at the end.

### Charging window optimization

The optimizer interprets the next two forecast days as tomorrow and the day after tomorrow in London time. A queue-based sliding window examines `2 × hours` consecutive half-hour intervals. It maintains a running sum and resets when a gap occurs, preventing recommendations that bridge missing data. Windows may cross midnight.

For chronologically ordered valid intervals, the sliding-window scan takes O(n) time and O(hours) auxiliary space, excluding input and returned results. Upstream sorting is a separate operation. All equally optimal windows are returned; ties are compared before rounding. If no complete window exists, the result contains an empty list and a null clean energy percentage.

### Booking consistency and ownership

Reservations are half-open intervals `[startTime, endTime)`, allowing adjacent bookings without treating them as overlapping. A reservation conflicts when an existing start is before the requested end and the existing end is after the requested start.

To prevent double bookings under concurrent requests, reservation creation locks the selected charger row with `PESSIMISTIC_WRITE` in a `READ_COMMITTED` transaction. The conflict check and insert happen within that same transaction. Requests for different chargers do not need to acquire the same row lock.

Anonymous HTTP sessions identify owners with server-generated UUIDs. The backend checks ownership when listing and deleting reservations instead of trusting a client-supplied owner ID. This avoids introducing a registration system that the assignment does not require.

CORS allows a configured frontend origin with credentials. Reservation writes require a custom header and reject unexpected origins when present, protecting against ordinary browser-based cross-origin request forgery. Session-dependent reservation responses use `Cache-Control: no-store, private`.

## Testing

Run the complete test suite:

```bash
./gradlew test --rerun-tasks
```

Windows:

```powershell
.\gradlew.bat test --rerun-tasks
```

The HTML report is generated at `build/reports/tests/test/index.html`. Start Docker first so PostgreSQL integration tests are not skipped. Automated tests use controlled inputs and a local PostgreSQL container, not the hosted Neon database.

The testing priorities are:

| Area | Why it matters |
| --- | --- |
| HTTP client and response parsing | Upstream errors and missing data must not crash or mislead the application. |
| Daily energy calculations | Incorrect averages or time-zone boundaries would produce misleading recommendations. |
| Sliding window | Gaps, midnight crossings, ties and duration limits are central to correct charging advice. |
| Database migrations and constraints | Persistent data must remain valid and reproducible. |
| Reservation conflicts and concurrency | Double booking is a critical business failure; real PostgreSQL tests verify locking with independent transactions. |
| Session isolation and cancellation | Users must not access or cancel another user's bookings. |
| REST contracts and security headers | The frontend depends on predictable responses, validation and session handling. |

The deployment preparation run reported 88 passing tests, including 20 PostgreSQL integration tests, with no skipped tests. The Docker image was also built and smoke-tested locally under a 512 MiB memory limit. This was not a load test.

## Deployment

The backend is deployed on Render using the repository's Dockerfile, and the relational database is hosted on Neon. The multi-stage image builds the Spring Boot JAR with Java 21 and runs it as a non-root user. JVM and connection-pool settings are constrained for a small hosting instance.

For a new deployment, select Docker as the runtime, set the database environment variables, configure `/api/health` as the health check and set the session cookie Secure flag to `true`. Render supplies the application port. Configure `FRONTEND_URL` to match the actual frontend origin.

A same-origin frontend proxy is recommended for production session requests to avoid third-party cookie restrictions. Forward cookies and the custom CSRF header, and do not cache reservation responses.

## Additional improvements beyond the core requirements

- Return every equally optimal charging window rather than selecting an arbitrary winner.
- Expose forecast coverage and distinguish unavailable data from zero clean energy.
- Handle UK daylight saving time explicitly.
- Protect against concurrent double bookings at the database transaction level.
- Expose a privacy-preserving occupied-interval endpoint for the calendar.
- Provide a lightweight health endpoint, containerized deployment and deterministic test setup.

## Known limitations

- Recommendations depend on available forecast data and may cover only part of the requested two-day period.
- Anonymous sessions are stored in memory. Expiry, cookie loss or a backend restart can make earlier bookings inaccessible to their original owner, although the reservations remain in PostgreSQL.
- Free hosting can introduce cold-start delays. Local container smoke tests do not establish production throughput or availability guarantees.
- Cross-site cookie policies vary by browser. Production session behavior must be verified with the actual frontend deployment.

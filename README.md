# Availability Service

Spring Boot microservice for calculating event-member availability from normalized busy intervals.

## Technology

- Java 21
- Spring Boot 3.5
- Maven
- PostgreSQL + Flyway
- Kafka
- Spring Security OAuth2 Resource Server (JWT)

## Responsibilities

- Check a proposed time range against all invited users in one database query.
- Count each user once, even if several busy intervals overlap.
- Maintain busy intervals from internal events and Google/Outlook calendar events.
- Return member-level `BUSY` / `AVAILABLE` statuses.
- Return actual percentage plus the requested five-level display band and color.

## Percentage bands

The display band is rounded down to the supported level:

| Actual availability | Display band | Color |
|---|---:|---|
| 0% to <25% | 0% | `#FF0000` Red |
| 25% to <50% | 25% | `#FFFF00` Yellow |
| 50% to <75% | 50% | `#FFA500` Orange |
| 75% to <100% | 75% | `#39FF14` Neon |
| 100% | 100% | `#008000` Green |

For example, 7 available out of 10 means 70% actual and a 50% Orange display band.

## Run locally

Requirements: Java 21, Maven, PostgreSQL, and Kafka.

Create database:

```sql
CREATE DATABASE availability_db;
```

Set environment variables if needed:

```bash
export DB_URL=jdbc:postgresql://localhost:5432/availability_db
export DB_USERNAME=postgres
export DB_PASSWORD=postgres
export JWT_ISSUER_URI=http://localhost:8081
export KAFKA_BOOTSTRAP_SERVERS=localhost:9092
```

Run:

```bash
mvn spring-boot:run
```

Flyway creates the database table automatically.

## Check availability API

`POST /api/v1/availability/check`

Requires a JWT issued by the configured issuer. The JWT `sub` claim is expected to be a user UUID by the surrounding application, although this endpoint currently accepts the member IDs in the request body.

Example:

```json
{
  "startTime": "2026-11-04T07:30:00Z",
  "endTime": "2026-11-04T08:30:00Z",
  "memberIds": [
    "11111111-1111-1111-1111-111111111111",
    "22222222-2222-2222-2222-222222222222",
    "33333333-3333-3333-3333-333333333333"
  ]
}
```

Example response:

```json
{
  "totalMembers": 3,
  "availableMembers": 2,
  "busyMembers": 1,
  "actualAvailabilityPercentage": 66.6666666667,
  "availabilityPercentage": 50,
  "colorCode": "#FFA500",
  "colorName": "Orange",
  "members": [
    {
      "userId": "11111111-1111-1111-1111-111111111111",
      "status": "BUSY"
    },
    {
      "userId": "22222222-2222-2222-2222-222222222222",
      "status": "AVAILABLE"
    },
    {
      "userId": "33333333-3333-3333-3333-333333333333",
      "status": "AVAILABLE"
    }
  ]
}
```

## Kafka event contracts expected by the consumers

The consumers accept either a raw event object or an envelope with an object-valued `payload` property.

### Internal event created/updated

Topics: `event.created.v1`, `event.updated.v1`

```json
{
  "messageId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "payload": {
    "eventId": "11111111-1111-1111-1111-111111111111",
    "ownerId": "22222222-2222-2222-2222-222222222222",
    "startTime": "2026-11-04T07:30:00Z",
    "endTime": "2026-11-04T08:30:00Z",
    "acceptedMemberIds": [
      "33333333-3333-3333-3333-333333333333"
    ]
  }
}
```

### Member accepted

Topic: `event.member.accepted.v1`

Payload fields: `eventId`, `userId`, `startTime`, `endTime`.

### Member declined/removed

Topics: `event.member.declined.v1`, `event.member.removed.v1`

Payload fields: `eventId`, `userId`.

### Event deleted

Topic: `event.deleted.v1`

Payload field: `eventId`.

### Calendar busy block upsert

Topic: `calendar.busy-block.upserted.v1`

Payload fields: `userId`, `provider` (`GOOGLE` or `OUTLOOK`), `providerEventId`, `startTime`, `endTime`, `showAs` (`BUSY`, `TENTATIVE`, `OOO`, or `FREE`).

### Calendar busy block deleted

Topic: `calendar.busy-block.deleted.v1`

Payload fields: `userId`, `provider`, `providerEventId`.

## Important integration and production notes

1. The Event Service must publish only accepted attendees in `acceptedMemberIds`. The owner is always busy for the event.
2. Calendar Service owns provider OAuth credentials, recurring-event expansion, all-day event normalization, and provider synchronization. This service stores only normalized busy intervals.
3. Kafka listeners are starter implementations. Add a `processed_events` inbox table keyed by consumer name and `messageId`, and process the inbox record with the projection update in one transaction before production.
4. Add event aggregate versions/sequence numbers to reject stale updates arriving out of order.
5. The unique constraint protects against duplicate source blocks. Handle concurrent upsert conflicts by retrying/reloading.
6. The API currently trusts the supplied member IDs as the requested group. In production, authorize the caller and validate that they may check those users (for example, by asking Event Service or a dedicated permission endpoint).
7. A newly accepted invitation or calendar update is reflected after its Kafka event is consumed. For strict freshness, expose sync status or use a synchronous authoritative check for recently changed data.
8. No private calendar titles, descriptions, or locations are returned by the availability API.
9. The sample does not include automatic slot search, Redis caching, calendar OAuth, or a full Kafka outbox/inbox framework.

## Time handling

Send ISO-8601 timestamps with an offset or `Z`. Store all intervals as instants in UTC. Overlap is checked using:

`busy.startTime < requested.endTime && busy.endTime > requested.startTime`

Thus, a meeting ending at 14:00 does not conflict with one beginning at exactly 14:00.

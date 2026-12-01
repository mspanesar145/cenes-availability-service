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

## Kafka contracts

Internal event snapshots use only `event.availability.snapshot.v2`, with a raw JSON object:

```json
{
  "messageId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "eventId": "11111111-1111-1111-1111-111111111111",
  "ownerId": "22222222-2222-2222-2222-222222222222",
  "revision": 12,
  "eventType": "NORMAL",
  "visibility": "SHARED",
  "startTime": "2026-12-12T10:00:00Z",
  "endTime": "2026-12-12T11:00:00Z",
  "acceptedMemberIds": [],
  "eventStatus": "ACTIVE",
  "occurredAt": "2026-12-02T10:00:00Z"
}
```

ACTIVE synchronizes owner and accepted members; CANCELLED releases all event blocks; DELETED releases blocks and is terminal. A higher revision ACTIVE snapshot restores a cancelled event. Message registration and projection updates share a transaction. No v1 listener, deleted flag or envelope fallback is supported for internal event snapshots.

Calendar topics remain `calendar.busy-block.upserted.v1` and `calendar.busy-block.deleted.v1`, with their existing contract. Fields: userId, provider (GOOGLE or OUTLOOK), providerEventId; upserts also include startTime, endTime and showAs (BUSY, TENTATIVE, OOO or FREE). Calendar intervals are unaffected by event cancellation.

## Staging cutover (breaking change)

1. Pause event mutations until the Event Service v2 producer is deployed. Drain existing v1 outbox and consumer lag before replacing Availability Service. Keep existing topics for inspection; do not delete data.
2. Create `event.availability.snapshot.v2` and `event.availability.snapshot.v2.DLT` with matching partition counts (staging: 3 partitions, replication factor 1).
3. Run `mvn clean verify`, merge into master, deploy to staging. Flyway V3 converts existing deletion state to event_status and drops deleted. V1/V2 are unchanged. Existing blocks and revisions remain intact. No new secret is required.
4. Event Service must publish raw v2 snapshots with the new field and no deleted flag. Republish authoritative snapshots for all existing events, including deleted events, with fresh message IDs and incremented revisions, then verify projections before resuming mutations. Do not replay v1 records into v2.
5. Verify health, Flyway, Kafka logs, cancellation, restoration, stale/duplicate handling and calendar availability. End-to-end cancellation requires the new Event Service.

Rollback after V3 requires a coordinated database restore or forward repair; the old application expects the removed column. Back up before deployment.

## Remaining production considerations

Availability API currently accepts arbitrary member IDs from authenticated callers; enforce relationship-based authorization before public production. Calendar Service owns provider synchronization and OAuth. Calendar event delivery remains eventually consistent. No private calendar details are returned. Tests in this archive cover internal snapshot lifecycle with mocked dependencies; run database/Kafka integration tests in staging.

## Time handling

Send ISO-8601 timestamps with an offset or `Z`. Store all intervals as instants in UTC. Overlap is checked using:

`busy.startTime < requested.endTime && busy.endTime > requested.startTime`

Thus, a meeting ending at 14:00 does not conflict with one beginning at exactly 14:00.

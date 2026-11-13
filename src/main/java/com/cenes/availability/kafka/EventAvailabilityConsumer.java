package com.cenes.availability.kafka;

import com.cenes.availability.service.AvailabilityBlockService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

@Component
public class EventAvailabilityConsumer {

    private final ObjectMapper mapper;
    private final AvailabilityBlockService blockService;

    public EventAvailabilityConsumer(ObjectMapper mapper,
                                     AvailabilityBlockService blockService) {
        this.mapper = mapper;
        this.blockService = blockService;
    }

    @KafkaListener(topics = {"event.created.v1", "event.updated.v1"})
    public void onEventCreatedOrUpdated(String message) throws Exception {
        JsonNode p = payload(message);
        UUID eventId = uuid(p, "eventId");
        UUID ownerId = uuid(p, "ownerId");
        Instant start = instant(p, "startTime");
        Instant end = instant(p, "endTime");
        List<UUID> accepted = parseIds(p.path("acceptedMemberIds"));

        blockService.syncInternalEvent(eventId, ownerId, accepted, start, end);
    }

    @KafkaListener(topics = "event.deleted.v1")
    public void onEventDeleted(String message) throws Exception {
        blockService.deleteInternalEvent(uuid(payload(message), "eventId"));
    }

    @KafkaListener(topics = "event.member.accepted.v1")
    public void onMemberAccepted(String message) throws Exception {
        JsonNode p = payload(message);
        blockService.addAcceptedMember(
            uuid(p, "eventId"), uuid(p, "userId"),
            instant(p, "startTime"), instant(p, "endTime")
        );
    }

    @KafkaListener(topics = {"event.member.declined.v1", "event.member.removed.v1"})
    public void onMemberNoLongerAttending(String message) throws Exception {
        JsonNode p = payload(message);
        blockService.removeInternalEventMember(
            uuid(p, "eventId"), uuid(p, "userId")
        );
    }

    private JsonNode payload(String message) throws Exception {
        JsonNode root = mapper.readTree(message);
        JsonNode p = root.path("payload");
        return p.isObject() ? p : root;
    }

    private UUID uuid(JsonNode node, String field) {
        String value = node.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing field: " + field);
        }
        return UUID.fromString(value);
    }

    private Instant instant(JsonNode node, String field) {
        String value = node.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing field: " + field);
        }
        return Instant.parse(value);
    }

    private List<UUID> parseIds(JsonNode array) {
        if (!array.isArray()) return List.of();
        return StreamSupport.stream(array.spliterator(), false)
            .map(JsonNode::asText)
            .map(UUID::fromString)
            .toList();
    }
}

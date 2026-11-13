package com.cenes.availability.kafka;

import com.cenes.availability.enums.AvailabilitySourceType;
import com.cenes.availability.service.AvailabilityBlockService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class CalendarAvailabilityConsumer {

    private final ObjectMapper mapper;
    private final AvailabilityBlockService blockService;

    public CalendarAvailabilityConsumer(ObjectMapper mapper,
                                        AvailabilityBlockService blockService) {
        this.mapper = mapper;
        this.blockService = blockService;
    }

    @KafkaListener(topics = "calendar.busy-block.upserted.v1")
    public void onUpsert(String message) throws Exception {
        JsonNode p = payload(message);
        UUID userId = uuid(p, "userId");
        AvailabilitySourceType source = AvailabilitySourceType.valueOf(
            p.path("provider").asText()
        );
        String providerEventId = required(p, "providerEventId");
        String showAs = p.path("showAs").asText("BUSY");

        if ("FREE".equalsIgnoreCase(showAs)) {
            blockService.deleteExternalBlock(userId, source, providerEventId);
            return;
        }

        if (!("BUSY".equalsIgnoreCase(showAs)
                || "TENTATIVE".equalsIgnoreCase(showAs)
                || "OOO".equalsIgnoreCase(showAs))) {
            throw new IllegalArgumentException("Unsupported showAs value: " + showAs);
        }

        blockService.upsertExternalBlock(
            userId, source, providerEventId,
            Instant.parse(required(p, "startTime")),
            Instant.parse(required(p, "endTime"))
        );
    }

    @KafkaListener(topics = "calendar.busy-block.deleted.v1")
    public void onDelete(String message) throws Exception {
        JsonNode p = payload(message);
        blockService.deleteExternalBlock(
            uuid(p, "userId"),
            AvailabilitySourceType.valueOf(required(p, "provider")),
            required(p, "providerEventId")
        );
    }

    private JsonNode payload(String message) throws Exception {
        JsonNode root = mapper.readTree(message);
        JsonNode p = root.path("payload");
        return p.isObject() ? p : root;
    }

    private UUID uuid(JsonNode node, String field) {
        return UUID.fromString(required(node, field));
    }

    private String required(JsonNode node, String field) {
        String value = node.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing field: " + field);
        }
        return value;
    }
}

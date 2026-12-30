package com.ducami.contracts.user.v2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.ducami.contracts.event.EventEnvelope;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

class UserUpdateContractTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UserUpdate UPDATE = new UserUpdate(4294967296L);

    @Test
    void userUpdatedV2IncludesOnlyNumericUserIdInData() {
        var mapper = JsonMapper.builder().build();
        var event = EventEnvelope.of(UPDATE, NOW);
        var expected =
                """
                {
                  "eventId": "%s",
                  "eventType": "user.updated",
                  "version": 2,
                  "occurredAt": "2026-01-01T00:00:00Z",
                  "data": { "userId": 4294967296 }
                }
                """
                        .formatted(event.eventId());

        assertEquals(mapper.readTree(expected), mapper.readTree(mapper.writeValueAsBytes(event)));
        assertEquals(
                event,
                mapper.readValue(expected, new TypeReference<EventEnvelope<UserUpdate>>() {}));
    }

    @Test
    void separatePublicationsReceiveDifferentEventIds() {
        assertNotEquals(
                EventEnvelope.of(UPDATE, NOW).eventId(), EventEnvelope.of(UPDATE, NOW).eventId());
    }
}

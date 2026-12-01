package com.cenes.availability;

import com.cenes.availability.enums.EventStatus;
import com.cenes.availability.kafka.EventAvailabilityConsumer;
import com.cenes.availability.repository.EventSyncStateRepository;
import com.cenes.availability.repository.ProcessedMessageRepository;
import com.cenes.availability.service.AvailabilityBlockService;
import com.cenes.availability.service.EventSynchronizationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class EventLifecycleTest {
    private final UUID event = UUID.randomUUID(), owner = UUID.randomUUID(), message = UUID.randomUUID();
    private final List<UUID> members = List.of(UUID.randomUUID());
    private final Instant start = Instant.parse("2026-12-12T10:00:00Z"), end = start.plusSeconds(3600);
    private final String topic = "event.availability.snapshot.v2";
    private final ProcessedMessageRepository inbox = mock(ProcessedMessageRepository.class);
    private final EventSyncStateRepository states = mock(EventSyncStateRepository.class);
    private final AvailabilityBlockService blocks = mock(AvailabilityBlockService.class);
    private final EventSynchronizationService service = new EventSynchronizationService(inbox, states, blocks);

    private void apply(EventStatus previous, long previousRevision, EventStatus next, long revision) {
        when(inbox.tryRegister(message,event,topic)).thenReturn(true);
        when(states.lock(event)).thenReturn(new EventSyncStateRepository.EventSyncState(event,previousRevision,previous));
        service.synchronize(message,event,topic,revision,owner,members,start,end,next);
    }
    @Test void cancelReleasesAllEventBlocks() {
        apply(EventStatus.ACTIVE,1,EventStatus.CANCELLED,2);
        verify(blocks).deleteInternalEvent(event);
        verify(states).update(event,2,EventStatus.CANCELLED);
    }
    @Test void restoreRecreatesBlocks() {
        apply(EventStatus.CANCELLED,2,EventStatus.ACTIVE,3);
        verify(blocks).syncInternalEvent(event,owner,members,start,end);
        verify(states).update(event,3,EventStatus.ACTIVE);
    }
    @Test void deleteCancelledEvent() {
        apply(EventStatus.CANCELLED,2,EventStatus.DELETED,3);
        verify(blocks).deleteInternalEvent(event);
        verify(states).update(event,3,EventStatus.DELETED);
    }
    @Test void deletedCannotResurrect() {
        apply(EventStatus.DELETED,3,EventStatus.ACTIVE,4);
        verifyNoInteractions(blocks);
        verify(states,never()).update(any(),anyLong(),any());
    }
    @Test void staleUpdateIgnored() {
        apply(EventStatus.CANCELLED,3,EventStatus.ACTIVE,2);
        verifyNoInteractions(blocks);
        verify(states,never()).update(any(),anyLong(),any());
    }
    @Test void duplicateIgnored() {
        service.synchronize(message,event,topic,1,owner,members,start,end,EventStatus.ACTIVE);
        verifyNoInteractions(states,blocks);
    }
    @Test void legacyPayloadRejected() {
        var consumer = new EventAvailabilityConsumer(new ObjectMapper().findAndRegisterModules(),service);
        assertThrows(IllegalArgumentException.class, () -> consumer.onEventSnapshot("{\"deleted\":true}"));
        verifyNoInteractions(inbox);
    }
    @Test void validCancellationConsumed() {
        var consumer = new EventAvailabilityConsumer(new ObjectMapper().findAndRegisterModules(),service);
        when(inbox.tryRegister(message,event,topic)).thenReturn(true);
        when(states.lock(event)).thenReturn(new EventSyncStateRepository.EventSyncState(event,1,EventStatus.ACTIVE));
        consumer.onEventSnapshot("{\"messageId\":\""+message+"\",\"eventId\":\""+event+"\",\"revision\":2,\"eventStatus\":\"CANCELLED\"}");
        verify(blocks).deleteInternalEvent(event);
    }
}

package io.github.hps03.seatlock.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import static org.mockito.Mockito.*;

class BookingPublisherTest {
    @Test
    @SuppressWarnings("unchecked")
    void retainsFailureAndAcknowledgesOnlyAfterSuccessfulRetry() throws Exception {
        var outbox = mock(BookingOutbox.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        var json = new ObjectMapper().findAndRegisterModules();
        var event = new BookingOutbox.Confirmation(17, 8, 500, Instant.EPOCH);
        when(outbox.pending()).thenReturn(List.of(event));
        String payload = json.writeValueAsString(event);
        CompletableFuture<SendResult<String, String>> failed =
                CompletableFuture.failedFuture(new IllegalStateException("offline"));
        when(kafka.send("confirmations", "17", payload)).thenReturn(failed)
                .thenReturn(CompletableFuture.completedFuture(null));

        var publisher = new BookingPublisher(outbox, kafka, json, "confirmations");
        publisher.publishPending();
        verify(outbox, never()).acknowledge(anyLong());
        publisher.publishPending();
        verify(kafka, times(2)).send("confirmations", "17", payload);
        verify(outbox).acknowledge(17L);
    }
}

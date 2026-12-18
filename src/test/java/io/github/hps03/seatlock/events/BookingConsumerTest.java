package io.github.hps03.seatlock.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookingConsumerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final BookingConsumer consumer = new BookingConsumer(jdbc, json);
    private final BookingOutbox.Confirmation event =
            new BookingOutbox.Confirmation(7, 12, 0, Instant.EPOCH);

    @Test
    void producerFormatRoundTripsAndRedeliveryChecksOriginal() throws Exception {
        String payload = json.writeValueAsString(event);
        assertEquals(event, consumer.decode("7", payload));
        var record = new ConsumerRecord<>("bookings", 0, 1L, "7", payload);
        var time = Timestamp.from(Instant.EPOCH);
        when(jdbc.update(anyString(), eq(7L), eq(12L), eq(0L), eq(time))).thenReturn(1, 0, 0);
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq(7L), eq(12L), eq(0L), eq(time)))
                .thenReturn(true, false);
        consumer.receive(record);
        consumer.receive(record);
        assertThrows(IllegalArgumentException.class, () -> consumer.receive(record));
    }

    @Test
    void rejectsBadKeysAndInvalidValuesBeforeWriting() throws Exception {
        String payload = json.writeValueAsString(event);
        assertThrows(IllegalArgumentException.class, () -> consumer.decode("8", payload));
        for (String bad : new String[]{null, "{", "{}", payload.replace("\"amountPaise\":0", "\"amountPaise\":-1"),
                payload.replace("1970-01-01T00:00:00Z", "not-an-instant")}) {
            var record = new ConsumerRecord<String, String>("bookings", 0, 2L, "7", bad);
            assertThrows(IllegalArgumentException.class, () -> consumer.receive(record));
        }
        verifyNoInteractions(jdbc);
    }
}

package io.github.hps03.seatlock.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "seatlock.kafka.enabled", havingValue = "true")
public class BookingConsumer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public BookingConsumer(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @KafkaListener(topics = "${seatlock.kafka.topic}")
    public void receive(ConsumerRecord<String, String> record) {
        var event = decode(record.key(), record.value());
        var bookedAt = Timestamp.from(event.bookedAt());
        int inserted = jdbc.update("""
                INSERT INTO booking_inbox (booking_id, seat_id, amount_paise, booked_at)
                VALUES (?, ?, ?, ?) ON CONFLICT (booking_id) DO NOTHING
                """, event.bookingId(), event.seatId(), event.amountPaise(), bookedAt);

        if (inserted == 0) {
            // Redelivery is safe only when the original facts agree.
            Boolean same = jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM booking_inbox
                        WHERE booking_id = ? AND seat_id = ? AND amount_paise = ? AND booked_at = ?)
                    """, Boolean.class, event.bookingId(), event.seatId(), event.amountPaise(), bookedAt);
            if (!Boolean.TRUE.equals(same)) {
                throw new IllegalArgumentException("Conflicting booking confirmation");
            }
        }
    }

    BookingOutbox.Confirmation decode(String key, String payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Missing confirmation");
        }
        try {
            JsonNode data = json.readTree(payload);
            long id = number(data, "bookingId", 1);
            long seat = number(data, "seatId", 1);
            long amount = number(data, "amountPaise", 0);
            if (!Long.toString(id).equals(key) || !data.path("bookedAt").isTextual()) {
                throw new IllegalArgumentException("Invalid confirmation key or timestamp");
            }
            return new BookingOutbox.Confirmation(id, seat, amount,
                    Instant.parse(data.get("bookedAt").textValue()));
        } catch (JsonProcessingException | DateTimeParseException malformed) {
            throw new IllegalArgumentException("Invalid booking confirmation", malformed);
        }
    }

    private static long number(JsonNode data, String field, long min) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < min) {
            throw new IllegalArgumentException("Invalid " + field);
        }
        return value.longValue();
    }
}

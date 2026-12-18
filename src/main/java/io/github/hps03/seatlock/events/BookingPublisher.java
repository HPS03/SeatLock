package io.github.hps03.seatlock.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "seatlock.kafka.enabled", havingValue = "true")
public class BookingPublisher {
    private static final Logger log = LoggerFactory.getLogger(BookingPublisher.class);
    private final BookingOutbox outbox;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    public BookingPublisher(BookingOutbox outbox, KafkaTemplate<String, String> kafka,
                            ObjectMapper json, @Value("${seatlock.kafka.topic}") String topic) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    @Scheduled(fixedDelay = 2000)
    public void publishPending() {
        for (var event : outbox.pending()) {
            try {
                String key = Long.toString(event.bookingId());
                kafka.send(topic, key, json.writeValueAsString(event)).get(20, TimeUnit.SECONDS);
                outbox.acknowledge(event.bookingId());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException | TimeoutException | JsonProcessingException | RuntimeException failure) {
                log.warn("Booking {} remains pending for Kafka delivery", event.bookingId(), failure);
                return;
            }
        }
    }
}

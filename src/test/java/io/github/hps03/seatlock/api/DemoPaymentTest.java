package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.*;
import io.github.hps03.seatlock.repository.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:payments;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "seatlock.demo-payments.enabled=true"
})
@AutoConfigureMockMvc
class DemoPaymentTest {
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired VenueRepository venues;
    @Autowired EventRepository events;
    @Autowired SeatRepository seats;
    @Autowired BookingRepository bookings;

    @Test
    void ownerCanRetryDeclineButApprovalIsFinal() throws Exception {
        var owner = users.save(new AppUser("fan@example.org", "test"));
        var venue = venues.save(new Venue("Stage", "Gwalior"));
        var now = Instant.now();
        var event = events.save(new Event(venue, "Show", now.plusSeconds(3600)));
        var seat = seats.save(new Seat(event, "A1", 5000));
        var booking = bookings.save(new Booking(owner, seat, now, 5000));
        String url = "/api/bookings/" + booking.getId() + "/demo-payment";
        String email = owner.getEmail();
        mvc.perform(get("/api/bookings").with(user(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoPaymentsEnabled").value(true))
                .andExpect(jsonPath("$.items[0].seatLabel").value("A1"))
                .andExpect(jsonPath("$.items[0].event.title").value("Show"))
                .andExpect(jsonPath("$.items[0].event.venueName").value("Stage"));
        String body = """
                {"scenario":"APPROVE","expectedAmountPaise":5000}
                """;
        mvc.perform(get(url).with(user("other"))).andExpect(status().isNotFound());
        mvc.perform(post(url).with(user("other")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isNotFound());
        mvc.perform(post(url).with(user(email)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user(email)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("5000", "1"))).andExpect(status().isConflict());
        mvc.perform(get(url).with(user(email))).andExpect(jsonPath("$.status").value("UNPAID"));
        String decline = body.replace("APPROVE", "DECLINE");
        mvc.perform(post(url).with(user(email)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(decline)).andExpect(jsonPath("$.status").value("DEMO_DECLINED"));
        for (String attempt : new String[]{body, body, decline}) {
            mvc.perform(post(url).with(user(email)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(attempt)).andExpect(jsonPath("$.status").value("DEMO_APPROVED"));
        }
        mvc.perform(get(url).with(user(email))).andExpect(jsonPath("$.status").value("DEMO_APPROVED"));
    }
}

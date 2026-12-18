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
    "spring.datasource.url=jdbc:h2:mem:seats;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class SeatControllerTest {
    @Autowired MockMvc mvc;
    @Autowired VenueRepository venues;
    @Autowired EventRepository events;
    @Autowired SeatRepository seats;
    @Autowired BookingRepository bookings;
    @Autowired AppUserRepository users;

    private Event show() {
        var venue = venues.save(new Venue("Stage", "Gwalior"));
        return events.save(new Event(venue, "Live", Instant.now().plusSeconds(7200)));
    }

    @Test
    void creationRequiresAdminAndUniqueLabel() throws Exception {
        String url = "/api/admin/events/" + show().getId() + "/seats";
        String body = """
                {"label":" A1 ","pricePaise":12000}
                """;
        mvc.perform(post(url).with(user("fan").roles("CUSTOMER")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body.replace("12000", "-1")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.label").value("A1"));
        mvc.perform(post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
    }

    @Test
    void publicAvailabilityTracksActiveBookingsOnly() throws Exception {
        var event = show();
        var seat = seats.save(new Seat(event, "A1", 12000));
        seats.save(new Seat(show(), "A1", 5000));
        var customer = users.save(new AppUser("seat@example.org", "test-hash"));
        var now = Instant.now();
        var booking = bookings.save(new Booking(customer, seat, now, 12000));
        String url = "/api/events/" + event.getId() + "/seats";
        mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pricePaise").value(12000))
                .andExpect(jsonPath("$[0].available").value(false));
        booking.cancel(now.plusSeconds(1));
        bookings.saveAndFlush(booking);
        mvc.perform(get(url)).andExpect(jsonPath("$[0].available").value(true));
        mvc.perform(get("/api/events/-1/seats")).andExpect(status().isNotFound());
    }
}

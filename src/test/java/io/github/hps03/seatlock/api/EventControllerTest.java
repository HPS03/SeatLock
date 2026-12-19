package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Event;
import io.github.hps03.seatlock.domain.Venue;
import io.github.hps03.seatlock.repository.EventRepository;
import io.github.hps03.seatlock.repository.VenueRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:catalog;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class EventControllerTest {
    @Autowired MockMvc mvc;
    @Autowired EventRepository events;
    @Autowired VenueRepository venues;

    @Test
    void publicListExcludesPastEventsAndPaginatesInTimeOrder() throws Exception {
        var venue = venues.save(new Venue("Hall", "Gwalior"));
        var now = Instant.now();
        events.save(new Event(venue, "Past", now.minusSeconds(3600)));
        events.save(new Event(venue, "Later", now.plusSeconds(7200)));
        events.save(new Event(venue, "First", now.plusSeconds(3600)));
        mvc.perform(get("/api/events?size=1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("First"));
        mvc.perform(get("/api/events?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/events/-1")).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminWithCsrfCanPublish() throws Exception {
        var venue = venues.save(new Venue("Hall", "Gwalior"));
        var body = """
                {"venueId":%d,"title":"Music night","startsAt":"%s"}
                """.formatted(venue.getId(), Instant.now().plusSeconds(7200));
        String url = "/api/admin/events";
        mvc.perform(post(url).with(user("fan").roles("CUSTOMER")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        var response = mvc.perform(post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse();
        mvc.perform(get(response.getHeader("Location"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Music night"))
                .andExpect(jsonPath("$.city").value("Gwalior"));
    }

    @Test
    void venueManagementRequiresAdminRoleAndCsrf() throws Exception {
        String path = "/api/admin/venues";
        String body = """
                {"name":" Auditorium ","city":"Gwalior"}
                """;
        var admin = user("manager").roles("ADMIN");
        var customer = user("fan").roles("CUSTOMER");
        mvc.perform(get("/api/auth/me").with(admin)).andExpect(jsonPath("$.admin").value(true));
        mvc.perform(get("/api/auth/me").with(customer)).andExpect(jsonPath("$.admin").value(false));
        mvc.perform(get(path).with(customer)).andExpect(status().isForbidden());
        mvc.perform(post(path).with(customer).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Auditorium"));
        mvc.perform(get(path).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].city").value("Gwalior"));
    }
}

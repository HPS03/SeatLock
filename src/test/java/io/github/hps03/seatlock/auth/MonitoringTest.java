package io.github.hps03.seatlock.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:monitoring;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "seatlock.monitoring.token=test-only"
})
@AutoConfigureMockMvc
@AutoConfigureObservability
class MonitoringTest {
    @Autowired MockMvc mvc;

    @Test
    void livenessExposesOnlyStatus() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void scrapingRequiresDedicatedToken() throws Exception {
        String path = "/actuator/prometheus";
        assertFalse(SecurityConfig.validScrapeToken("", "Bearer "));
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", "Bearer test-only"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("seatlock_bookings_confirmed_total")));
    }
}

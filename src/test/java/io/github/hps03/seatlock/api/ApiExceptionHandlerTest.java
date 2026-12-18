package io.github.hps03.seatlock.api;

import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiExceptionHandlerTest {
    @RestController
    static class TestController {
        @PostMapping("/test/bookings")
        void book(@Valid @RequestBody BookingRequest request) {
            if (request.seatId() == 1L) {
                throw new ResourceNotFoundException();
            }
            throw new SeatUnavailableException();
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new ApiExceptionHandler()).build();

    @Test
    void rejectsMissingAndNonPositiveSeatIds() throws Exception {
        for (String body : new String[]{"{}", "{\"seatId\":0}", "{\"seatId\":-1}"}) {
            mvc.perform(post("/test/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.seatId").isString());
        }
    }

    @Test
    void hidesParserDetails() throws Exception {
        mvc.perform(post("/test/bookings").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid request format."));
    }

    @Test
    void distinguishesMissingAndUnavailableSeats() throws Exception {
        mvc.perform(post("/test/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatId\":1}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        mvc.perform(post("/test/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatId\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
    }
}

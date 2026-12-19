package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Venue;
import io.github.hps03.seatlock.repository.VenueRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/venues")
public class VenueController {
    private final VenueRepository venues;

    public VenueController(VenueRepository venues) {
        this.venues = venues;
    }

    public record CreateVenue(@NotBlank @Size(max = 160) String name,
                              @NotBlank @Size(max = 100) String city) {}

    public record VenueInfo(long id, String name, String city) {
        static VenueInfo from(Venue venue) {
            return new VenueInfo(venue.getId(), venue.getName(), venue.getCity());
        }
    }

    @GetMapping
    public List<VenueInfo> list() {
        return venues.findAll(Sort.by("city", "name", "id")).stream().map(VenueInfo::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VenueInfo create(@Valid @RequestBody CreateVenue input) {
        return VenueInfo.from(venues.save(new Venue(input.name().strip(), input.city().strip())));
    }
}

package io.github.hps03.seatlock.auth;

import io.github.hps03.seatlock.domain.AppUser;
import io.github.hps03.seatlock.repository.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AppUserRepository users;
    private final PasswordEncoder passwords;

    public AuthController(AppUserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    public record Registration(@NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 12, max = 128) String password) {
        @Override
        public String toString() {
            return "Registration[redacted]";
        }
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody Registration input) {
        String email = SecurityConfig.canonicalEmail(input.email());
        String hash = passwords.encode(input.password());
        try {
            users.saveAndFlush(new AppUser(email, hash));
        } catch (DataIntegrityViolationException ex) {
            if (users.findByEmail(email).isEmpty()) {
                throw ex;
            }
            return ResponseEntity.of(ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT, "Email already registered.")).build();
        }
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication principal) {
        boolean admin = principal.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        return Map.of("email", principal.getName(), "admin", admin);
    }
}

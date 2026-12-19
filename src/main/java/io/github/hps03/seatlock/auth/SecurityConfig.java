package io.github.hps03.seatlock.auth;

import io.github.hps03.seatlock.repository.AppUserRepository;
import jakarta.servlet.DispatcherType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    static boolean validScrapeToken(String token, String header) {
        return !token.isBlank() && header != null && MessageDigest.isEqual(
                ("Bearer " + token).getBytes(StandardCharsets.UTF_8),
                header.getBytes(StandardCharsets.UTF_8));
    }

    static String canonicalEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    UserDetailsService accounts(AppUserRepository users) {
        return email -> users.findByEmail(canonicalEmail(email))
                .map(account -> User.withUsername(account.getEmail())
                        .password(account.getPasswordHash())
                        .roles(account.isAdmin() ? "ADMIN" : "CUSTOMER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http,
            @Value("${seatlock.monitoring.token:}") String scrapeToken) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus")
                        .access((authentication, context) -> new AuthorizationDecision(
                                validScrapeToken(scrapeToken, context.getRequest().getHeader("Authorization"))))
                        .requestMatchers("/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/events", "/api/events/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/admin/venues").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/venues", "/api/admin/events",
                                "/api/admin/events/{eventId}/seats").hasRole("ADMIN")
                        .requestMatchers("/api/admin/**").denyAll()
                        .anyRequest().authenticated())
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                        (request, response, cause) -> response.setStatus(401)))
                .formLogin(form -> form.loginProcessingUrl("/api/auth/login")
                        .usernameParameter("email")
                        .successHandler((request, response, user) -> response.setStatus(204))
                        .failureHandler((request, response, cause) -> response.setStatus(401)))
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, user) -> response.setStatus(204)))
                .build();
    }
}

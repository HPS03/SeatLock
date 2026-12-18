package io.github.hps03.seatlock.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.hps03.seatlock.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:auth;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class AuthFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwords;

    private String token(MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void registrationRequiresCsrfAndLoginCreatesAnAuthenticatedSession() throws Exception {
        var session = new MockHttpSession();
        String body = """
                {"email":"Fan@example.org","password":"a test passphrase"}
                """;
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        String csrf = token(session);
        mvc.perform(post("/api/auth/register").session(session).header("X-CSRF-TOKEN", csrf)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        String hash = users.findByEmail("fan@example.org").orElseThrow().getPasswordHash();
        assertThat(hash).isNotEqualTo("a test passphrase");
        assertThat(passwords.matches("a test passphrase", hash)).isTrue();
        mvc.perform(post("/api/auth/register").session(session).header("X-CSRF-TOKEN", csrf)
                .contentType(MediaType.APPLICATION_JSON).content(body.replace("Fan", "fan")))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/auth/login").session(session).header("X-CSRF-TOKEN", csrf)
                .param("email", "fan@example.org").param("password", "wrong"))
                .andExpect(status().isUnauthorized());
        var login = mvc.perform(post("/api/auth/login").session(session).header("X-CSRF-TOKEN", csrf)
                .param("email", "Fan@example.org").param("password", "a test passphrase"))
                .andExpect(status().isNoContent()).andReturn();
        var signedIn = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(signedIn)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("fan@example.org"));
        mvc.perform(post("/api/auth/logout").session(signedIn).header("X-CSRF-TOKEN", token(signedIn)))
                .andExpect(status().isNoContent());
        assertThat(signedIn.isInvalid()).isTrue();
    }
}

package de.acme.speclab.identity;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Same context configuration as AuthApiTest so the Spring context is reused.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class CurrentPersonaTest {
    static final String PASSWORD = "tom-test-pw-1";
    // Allowlisted in NoXPersonaHeaderLeftTest: this regression test must send the legacy header.
    static final String LEGACY_HEADER = "X-Persona";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;

    @BeforeEach
    void ensureAccount() {
        if (users.findByUsername("tom").isEmpty()) {
            accounts.create("tom", PASSWORD, "tom", false);
        }
    }

    @Test void currentPersonaMatchesLoggedInAccount() throws Exception {
        mvc.perform(get("/api/persona-check").cookie(loginAsTom()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value("tom"))
           .andExpect(jsonPath("$.role").value("DEV"));
    }

    @Test void headerIsIgnored() throws Exception {
        mvc.perform(get("/api/persona-check").cookie(loginAsTom()).header(LEGACY_HEADER, "lena"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value("tom"));
    }

    @Test void headerWithoutSessionDoesNotAuthenticate() throws Exception {
        mvc.perform(get("/api/persona-check").header(LEGACY_HEADER, "lena"))
           .andExpect(status().isUnauthorized());
    }

    @Test void personaListRequiresSession() throws Exception {
        mvc.perform(get("/api/personas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/personas").cookie(loginAsTom()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(4)));
    }

    private Cookie loginAsTom() throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).as("XSRF-TOKEN cookie from /api/auth/status").isNotNull();
        Cookie session = mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"tom\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk())
           .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).as("SESSION cookie after login").isNotNull();
        return session;
    }
}

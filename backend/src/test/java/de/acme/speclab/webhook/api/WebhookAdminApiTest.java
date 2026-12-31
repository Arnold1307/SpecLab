package de.acme.speclab.webhook.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.Role;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Eigene Konten (wh-admin, wh-user) statt der Konten anderer Tests. Die Testumgebung hat keinen
// SPECLAB_SECRET_KEY: Anlage muss deshalb mit 409 (Fachregel) scheitern, nachdem die Eingabe geprüft wurde.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class WebhookAdminApiTest {

    static final String ADMIN_PASSWORD = "wh-admin-pw-1";
    static final String USER_PASSWORD = "wh-user-pw-1";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @Autowired Personas personas;

    @BeforeEach
    void ensureAccounts() {
        // Eigene Personen: die Konten von paul/tom gehören anderen Testklassen (Persona ist eindeutig verknüpft).
        personas.provisionIfAbsent("wh-admin", "WH Admin", Role.RE, "#4f46e5");
        personas.provisionIfAbsent("wh-user", "WH User", Role.RE, "#4f46e5");
        if (users.findByUsername("wh-admin").isEmpty()) accounts.create("wh-admin", ADMIN_PASSWORD, "wh-admin", true);
        if (users.findByUsername("wh-user").isEmpty()) accounts.create("wh-user", USER_PASSWORD, "wh-user", false);
    }

    // AdminUserApiTest teilt sich die Datenbank und erwartet genau einen aktiven Admin.
    @AfterEach
    void removeAdmin() {
        users.findByUsername("wh-admin").ifPresent(users::delete);
    }

    @Test void withoutSessionReturns401() throws Exception {
        mvc.perform(get("/api/admin/webhooks")).andExpect(status().isUnauthorized());
    }

    @Test void nonAdminGets403() throws Exception {
        Cookie user = login("wh-user", USER_PASSWORD);
        mvc.perform(get("/api/admin/webhooks").cookie(user)).andExpect(status().isForbidden());
        mvc.perform(withCsrf(post("/api/admin/webhooks"), user).contentType(MediaType.APPLICATION_JSON)
                .content(body("https://93.184.216.34/hook", "[\"spec.approved\"]")))
           .andExpect(status().isForbidden());
    }

    @Test void adminListsSubscriptions() throws Exception {
        mvc.perform(get("/api/admin/webhooks").cookie(login("wh-admin", ADMIN_PASSWORD)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$").isArray());
    }

    @Test void internalTargetIsRejectedWith409() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/webhooks"), login("wh-admin", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("https://127.0.0.1/hook", "[\"spec.approved\"]")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("interne Adresse")));
    }

    @Test void unknownEventTypeIsRejectedWith409() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/webhooks"), login("wh-admin", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("https://93.184.216.34/hook", "[\"nope.event\"]")))
           .andExpect(status().isConflict());
    }

    @Test void validSubscriptionWithoutSecretKeyIsRejectedWith409() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/webhooks"), login("wh-admin", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("https://93.184.216.34/hook", "[\"spec.approved\"]")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("SPECLAB_SECRET_KEY")));
    }

    private static String body(String url, String eventTypesJson) {
        return "{\"name\":\"Test\",\"url\":\"" + url + "\",\"eventTypes\":" + eventTypesJson + "}";
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder req, Cookie session) throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return req.cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    private Cookie login(String username, String password) throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        Cookie session = mvc.perform(post("/api/auth/login").cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        return session;
    }
}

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// RANDOM_PORT: with the default MOCK environment Boot treats the context as a WAR deployment and
// builds the session cookie serializer from MockServletContext instead of server.servlet.session.cookie.*,
// so the HttpOnly/SameSite assertion would not cover the production (embedded server) configuration.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AuthApiTest {
    static final String PASSWORD = "lena-demo-pw-1";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;

    @BeforeEach
    void ensureAccount() {
        if (users.findByUsername("lena").isEmpty()) {
            accounts.create("lena", PASSWORD, "lena", false);
        }
    }

    @Test void apiRouteWithoutSessionReturns401() throws Exception {
        mvc.perform(get("/api/features")).andExpect(status().isUnauthorized())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.status").value(401))
           .andExpect(jsonPath("$.title").value("Nicht angemeldet"));
    }

    @Test void statusIsPublicAndMaterializesCsrfCookie() throws Exception {
        MvcResult res = mvc.perform(get("/api/auth/status"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.accountsExist").value(true))
           .andReturn();
        assertThat(res.getResponse().getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(res.getResponse().getCookie("XSRF-TOKEN").isHttpOnly()).isFalse();
    }

    @Test void loginWithCorrectCredentialsCreatesSession() throws Exception {
        MvcResult res = login("lena", PASSWORD)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.personaId").value("lena"))
           .andExpect(jsonPath("$.username").value("lena"))
           .andExpect(jsonPath("$.admin").value(false))
           .andReturn();
        String setCookie = String.join("\n", res.getResponse().getHeaders(HttpHeaders.SET_COOKIE));
        assertThat(setCookie).contains("SESSION=").contains("HttpOnly").contains("SameSite=Lax");
        assertThat(res.getResponse().getCookie("SESSION")).isNotNull();
    }

    @Test void wrongPasswordAndUnknownUserReturnIdenticalBody() throws Exception {
        String wrongPassword = login("lena", "wrong")
           .andExpect(status().isUnauthorized())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.title").value("Anmeldung fehlgeschlagen"))
           .andReturn().getResponse().getContentAsString();
        String unknownUser = login("nobody", "x")
           .andExpect(status().isUnauthorized())
           .andReturn().getResponse().getContentAsString();
        assertThat(unknownUser).isEqualTo(wrongPassword);
    }

    @Test void meWithoutSessionReturns401() throws Exception {
        mvc.perform(get("/api/auth/me"))
           .andExpect(status().isUnauthorized())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test void meReturnsPersonaForSession() throws Exception {
        Cookie session = sessionCookie();
        mvc.perform(get("/api/auth/me").cookie(session))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.personaId").value("lena"))
           .andExpect(jsonPath("$.username").value("lena"))
           .andExpect(jsonPath("$.admin").value(false));
    }

    @Test void logoutInvalidatesSession() throws Exception {
        Cookie session = sessionCookie();
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isOk());
        Cookie xsrf = xsrfCookie();
        mvc.perform(post("/api/auth/logout").cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
           .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/features").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test void postWithoutCsrfTokenIsForbidden() throws Exception {
        Cookie session = sessionCookie();
        mvc.perform(post("/api/auth/logout").cookie(session))
           .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"lena\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isForbidden());
    }

    private Cookie xsrfCookie() throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).as("XSRF-TOKEN cookie from /api/auth/status").isNotNull();
        return xsrf;
    }

    private ResultActions login(String username, String password) throws Exception {
        Cookie xsrf = xsrfCookie();
        return mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private Cookie sessionCookie() throws Exception {
        Cookie session = login("lena", PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        return session;
    }
}

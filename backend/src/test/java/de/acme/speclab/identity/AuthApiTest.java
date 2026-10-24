package de.acme.speclab.identity;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.LoginThrottle;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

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
    static final String PASSWORD = "lena-test-pw-1";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired LoginThrottle loginThrottle;

    @BeforeEach
    void ensureAccount() {
        loginThrottle.forgetAll();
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
        String sessionSetCookie = setCookieLine(res, "SESSION");
        assertThat(sessionSetCookie).contains("HttpOnly").contains("SameSite=Lax");
        assertThat(res.getResponse().getCookie("SESSION")).isNotNull();
    }

    @Test void sessionIsPersistedInJdbcStoreAndRemovedOnLogout() throws Exception {
        Cookie session = sessionCookie();
        String sessionId = new String(Base64.getDecoder().decode(session.getValue()), StandardCharsets.UTF_8);
        assertThat(jdbc.queryForObject(
            "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = 'lena'", Long.class)).isPositive();
        assertThat(sessionRows(sessionId)).isEqualTo(1);

        Cookie xsrf = xsrfCookie();
        mvc.perform(post("/api/auth/logout").cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
           .andExpect(status().isNoContent());
        assertThat(sessionRows(sessionId)).isZero();
    }

    @Test void loginWithExistingSessionIssuesNewSessionId() throws Exception {
        Cookie first = sessionCookie();
        Cookie xsrf = xsrfCookie();
        Cookie second = mvc.perform(post("/api/auth/login")
                .cookie(first, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"lena\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk())
           .andReturn().getResponse().getCookie("SESSION");
        assertThat(second).isNotNull();
        assertThat(second.getValue()).isNotEqualTo(first.getValue());
    }

    @Test void loginRotatesCsrfToken() throws Exception {
        Cookie xsrf = xsrfCookie();
        MvcResult res = mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"lena\",\"password\":\"" + PASSWORD + "\"}"))
           .andExpect(status().isOk())
           .andReturn();
        // The pre-login token is cleared and a fresh, different one is issued in the same response.
        List<String> xsrfLines = res.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
            .filter(h -> h.startsWith("XSRF-TOKEN=")).toList();
        assertThat(xsrfLines).as("XSRF-TOKEN Set-Cookie lines").isNotEmpty();
        String finalValue = cookieValue(xsrfLines.getLast());
        assertThat(finalValue).isNotEmpty().isNotEqualTo(xsrf.getValue());
    }

    @Test void meMaterializesCsrfCookie() throws Exception {
        MvcResult res = mvc.perform(get("/api/auth/me"))
           .andExpect(status().isUnauthorized())
           .andReturn();
        assertThat(res.getResponse().getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(res.getResponse().getCookie("XSRF-TOKEN").isHttpOnly()).isFalse();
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

    @Test void repeatedFailuresLockTheAddressUserPairEvenForTheCorrectPassword() throws Exception {
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) {
            login("lena", "wrong").andExpect(status().isUnauthorized());
        }
        login("lena", PASSWORD)
           .andExpect(status().isTooManyRequests())
           .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.title").value("Zu viele Anmeldeversuche"));
    }

    @Test void lockDoesNotAffectOtherUsernames() throws Exception {
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) {
            login("lena", "wrong").andExpect(status().isUnauthorized());
        }
        login("nobody", "x").andExpect(status().isUnauthorized());
    }

    @Test void lockIsPerClientAddressBehindTheProxy() throws Exception {
        Cookie xsrf = xsrfCookie();
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) {
            loginFrom("10.1.1.1", xsrf, "lena", "wrong").andExpect(status().isUnauthorized());
        }
        loginFrom("10.1.1.1", xsrf, "lena", PASSWORD).andExpect(status().isTooManyRequests());
        loginFrom("10.1.1.2", xsrf, "lena", PASSWORD).andExpect(status().isOk());
    }

    private ResultActions loginFrom(String clientAddress, Cookie xsrf, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").header("X-Forwarded-For", clientAddress)
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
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

    private long sessionRows(String sessionId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = ?", Long.class, sessionId);
    }

    private static String setCookieLine(MvcResult res, String name) {
        List<String> lines = res.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
            .filter(h -> h.startsWith(name + "=")).toList();
        assertThat(lines).as("Set-Cookie lines for " + name).hasSize(1);
        return lines.getFirst();
    }

    private static String cookieValue(String setCookieLine) {
        String pair = setCookieLine.split(";", 2)[0];
        return pair.substring(pair.indexOf('=') + 1);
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

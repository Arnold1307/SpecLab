package de.acme.speclab.identity;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Same context configuration as AuthApiTest so the Spring context (and its database) is reused.
// Accounts used here: paul (admin), tom (shared with CurrentPersonaTest, same password, re-enabled
// after each test), sara (owned by this class, deleted after each test).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AdminUserApiTest {
    static final String ADMIN_PASSWORD = "paul-admin-pw-1";
    static final String TOM_PASSWORD = "tom-test-pw-1";
    static final String SARA_PASSWORD = "sara-test-pw-1";

    @Autowired MockMvc mvc;
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void ensureAccounts() {
        if (users.findByUsername("paul").isEmpty()) accounts.create("paul", ADMIN_PASSWORD, "paul", true);
        if (users.findByUsername("tom").isEmpty()) accounts.create("tom", TOM_PASSWORD, "tom", false);
        deleteSara();
    }

    @AfterEach
    void restore() {
        jdbc.update("UPDATE app_users SET enabled = true WHERE username IN ('tom', 'paul')");
        deleteSara();
    }

    private void deleteSara() {
        jdbc.update("DELETE FROM app_users WHERE persona_id = 'sara'");
    }

    @Test void nonAdminGets403OnAdminRoutes() throws Exception {
        Cookie tom = login("tom", TOM_PASSWORD);
        mvc.perform(get("/api/admin/users").cookie(tom)).andExpect(status().isForbidden());
        mvc.perform(withCsrf(post("/api/admin/users"), tom).contentType(MediaType.APPLICATION_JSON)
                .content(createBody("sara", SARA_PASSWORD, "sara", true)))
           .andExpect(status().isForbidden());
        mvc.perform(withCsrf(patch("/api/admin/users/" + id("tom")), tom).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}"))
           .andExpect(status().isForbidden());
        assertThat(users.findByPersonaId("sara")).isEmpty();
        assertThat(users.findByUsername("tom").orElseThrow().isEnabled()).isTrue();
    }

    @Test void adminRoutesWithoutSessionReturn401() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test void adminListsAccountsWithoutPasswordHashes() throws Exception {
        String body = mvc.perform(get("/api/admin/users").cookie(login("paul", ADMIN_PASSWORD)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[?(@.username == 'paul')].admin").value(true))
           .andExpect(jsonPath("$[?(@.username == 'paul')].enabled").value(true))
           .andExpect(jsonPath("$[?(@.username == 'paul')].personaId").value("paul"))
           .andExpect(jsonPath("$[?(@.username == 'tom')].admin").value(false))
           .andExpect(jsonPath("$[?(@.username == 'tom')].id").value(id("tom").toString()))
           .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("password").doesNotContain("$2");
    }

    @Test void adminCreatesAccountThatCanLogIn() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/users"), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody("Sara", SARA_PASSWORD, "sara", false)))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.id").isNotEmpty())
           .andExpect(jsonPath("$.username").value("sara"))
           .andExpect(jsonPath("$.personaId").value("sara"))
           .andExpect(jsonPath("$.admin").value(false))
           .andExpect(jsonPath("$.enabled").value(true))
           .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/auth/me").cookie(login("sara", SARA_PASSWORD)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.personaId").value("sara"));
    }

    @Test void createAccountForUnknownPersonaIs400() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/users"), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody("ghost", "ghost-pw-12345", "nobody", false)))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.findByUsername("ghost")).isEmpty();
    }

    @Test void duplicatePersonaLinkIs409() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/users"), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody("tom2", "tom2-pw-12345", "tom", false)))
           .andExpect(status().isConflict());
        assertThat(users.findByUsername("tom2")).isEmpty();
    }

    @Test void duplicateUsernameIs409() throws Exception {
        mvc.perform(withCsrf(post("/api/admin/users"), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody("TOM", "tom3-pw-12345", "sara", false)))
           .andExpect(status().isConflict());
        assertThat(users.findByPersonaId("sara")).isEmpty();
    }

    @Test void disablingAccountEndsItsSession() throws Exception {
        Cookie sessionA = login("tom", TOM_PASSWORD);
        mvc.perform(get("/api/work-items").cookie(sessionA)).andExpect(status().isOk());
        assertThat(sessionRowsFor("tom")).isPositive();

        mvc.perform(withCsrf(patch("/api/admin/users/" + id("tom")), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value("tom"))
           .andExpect(jsonPath("$.enabled").value(false));

        mvc.perform(get("/api/features").cookie(sessionA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/work-items").cookie(sessionA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").cookie(sessionA)).andExpect(status().isUnauthorized());
        assertThat(sessionRowsFor("tom")).isZero();
        loginAttempt("tom", TOM_PASSWORD).andExpect(status().isUnauthorized());
        // The admin's own sessions are untouched.
        assertThat(sessionRowsFor("paul")).isPositive();
    }

    @Test void reEnablingAccountAllowsLoginAgain() throws Exception {
        Cookie admin = login("paul", ADMIN_PASSWORD);
        String path = "/api/admin/users/" + id("tom");
        mvc.perform(withCsrf(patch(path), admin).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
           .andExpect(status().isOk());
        mvc.perform(withCsrf(patch(path), admin).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.enabled").value(true));
        loginAttempt("tom", TOM_PASSWORD).andExpect(status().isOk());
    }

    @Test void patchUnknownAccountIs404() throws Exception {
        mvc.perform(withCsrf(patch("/api/admin/users/00000000-0000-0000-0000-000000000000"), login("paul", ADMIN_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
           .andExpect(status().isNotFound());
    }

    @Test void passwordChangeRequiresCurrentPassword() throws Exception {
        accounts.create("sara", SARA_PASSWORD, "sara", false);
        mvc.perform(withCsrf(post("/api/auth/password"), login("sara", SARA_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(passwordBody("wrong-current-pw", "sara-new-pw-123")))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        loginAttempt("sara", SARA_PASSWORD).andExpect(status().isOk());
        loginAttempt("sara", "sara-new-pw-123").andExpect(status().isUnauthorized());
    }

    @Test void passwordChangeRejectsShortNewPassword() throws Exception {
        accounts.create("sara", SARA_PASSWORD, "sara", false);
        mvc.perform(withCsrf(post("/api/auth/password"), login("sara", SARA_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(passwordBody(SARA_PASSWORD, "123456789")))
           .andExpect(status().isBadRequest());
        loginAttempt("sara", "123456789").andExpect(status().isUnauthorized());
    }

    @Test void passwordChangeWithCorrectCurrentPasswordReturns204() throws Exception {
        accounts.create("sara", SARA_PASSWORD, "sara", false);
        mvc.perform(withCsrf(post("/api/auth/password"), login("sara", SARA_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content(passwordBody(SARA_PASSWORD, "1234567890")))
           .andExpect(status().isNoContent());
        loginAttempt("sara", SARA_PASSWORD).andExpect(status().isUnauthorized());
        loginAttempt("sara", "1234567890").andExpect(status().isOk());
    }

    @Test void passwordChangeEndsOtherSessionsButKeepsCurrent() throws Exception {
        accounts.create("sara", SARA_PASSWORD, "sara", false);
        Cookie sessionA = login("sara", SARA_PASSWORD);
        Cookie sessionB = login("sara", SARA_PASSWORD);
        mvc.perform(get("/api/work-items").cookie(sessionB)).andExpect(status().isOk());

        mvc.perform(withCsrf(post("/api/auth/password"), sessionA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(passwordBody(SARA_PASSWORD, "sara-new-pw-123")))
           .andExpect(status().isNoContent());

        mvc.perform(get("/api/features").cookie(sessionB)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").cookie(sessionA))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value("sara"));
        assertThat(sessionRowsFor("sara")).isEqualTo(1);
    }

    @Test void adminCannotDisableOwnAccount() throws Exception {
        // A second enabled admin exists, so only the self rule can refuse.
        accounts.create("sara", SARA_PASSWORD, "sara", true);
        Cookie admin = login("paul", ADMIN_PASSWORD);
        mvc.perform(withCsrf(patch("/api/admin/users/" + id("paul")), admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
           .andExpect(status().isConflict());
        assertThat(users.findByUsername("paul").orElseThrow().isEnabled()).isTrue();
        mvc.perform(get("/api/auth/me").cookie(admin)).andExpect(status().isOk());
    }

    @Test void adminCannotDisableLastEnabledAdmin() throws Exception {
        // Through the API the caller is always an enabled admin, so the last enabled admin can only be
        // reached as the caller's own account; the service rule itself is pinned in AccountServiceTest.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM app_users WHERE admin AND enabled", Long.class))
            .isEqualTo(1);
        Cookie admin = login("paul", ADMIN_PASSWORD);
        mvc.perform(withCsrf(patch("/api/admin/users/" + id("paul")), admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
           .andExpect(status().isConflict());
        assertThat(users.findByUsername("paul").orElseThrow().isEnabled()).isTrue();
    }

    @Test void createAccountWithBlankUsernameOrPasswordIs400() throws Exception {
        Cookie admin = login("paul", ADMIN_PASSWORD);
        mvc.perform(withCsrf(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(createBody("   ", SARA_PASSWORD, "sara", false)))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(withCsrf(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(createBody("sara", "", "sara", false)))
           .andExpect(status().isBadRequest());
        mvc.perform(withCsrf(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(createBody("sara", "   ", "sara", false)))
           .andExpect(status().isBadRequest());
        assertThat(users.findByPersonaId("sara")).isEmpty();
    }

    @Test void passwordChangeWithoutSessionIs401() throws Exception {
        Cookie xsrf = xsrfCookie();
        mvc.perform(post("/api/auth/password").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(passwordBody(SARA_PASSWORD, "1234567890")))
           .andExpect(status().isUnauthorized());
    }

    private static String createBody(String username, String password, String personaId, boolean admin) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password
            + "\",\"personaId\":\"" + personaId + "\",\"admin\":" + admin + "}";
    }

    private static String passwordBody(String current, String next) {
        return "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}";
    }

    private java.util.UUID id(String username) {
        return users.findByUsername(username).map(AppUser::getId).orElseThrow();
    }

    private long sessionRowsFor(String principal) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Long.class, principal);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder req, Cookie session) throws Exception {
        Cookie xsrf = xsrfCookie();
        return req.cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    private Cookie xsrfCookie() throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return xsrf;
    }

    private ResultActions loginAttempt(String username, String password) throws Exception {
        Cookie xsrf = xsrfCookie();
        return mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private Cookie login(String username, String password) throws Exception {
        Cookie session = loginAttempt(username, password).andExpect(status().isOk())
            .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        return session;
    }
}

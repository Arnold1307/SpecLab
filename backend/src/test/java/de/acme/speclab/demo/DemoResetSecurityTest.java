package de.acme.speclab.demo;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Same context configuration as DemoApiTest (demo profile, scripted AI), so the context and its
// database are shared. The demo accounts come from DemoAccountSeeder, not from this test.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
@TestPropertySource(properties = "speclab.ai.provider=scripted")
class DemoResetSecurityTest {
    static final String DEMO_PASSWORD = "speclab-demo";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test void resetRequiresAdmin() throws Exception {
        Cookie tom = DemoLogin.login(mvc, "tom", DEMO_PASSWORD);
        mvc.perform(DemoLogin.withCsrf(mvc, post("/api/demo/reset"), tom)).andExpect(status().isForbidden());
    }

    @Test void resetAsAdminRestoresDemoAccounts() throws Exception {
        Cookie tomBefore = DemoLogin.login(mvc, "tom", DEMO_PASSWORD);
        Cookie lena = DemoLogin.login(mvc, "lena", DEMO_PASSWORD);
        // Remove an account so the reset has something to restore.
        jdbc.update("DELETE FROM app_users WHERE username = 'sara'");

        mvc.perform(DemoLogin.withCsrf(mvc, post("/api/demo/reset"), lena)).andExpect(status().isNoContent());

        DemoLogin.loginAttempt(mvc, "tom", DEMO_PASSWORD).andExpect(status().isOk());
        DemoLogin.loginAttempt(mvc, "sara", DEMO_PASSWORD).andExpect(status().isOk());
        assertThat(jdbc.queryForList("SELECT username FROM app_users WHERE admin", String.class))
            .containsExactly("lena");
        // The clean drops the Spring Session tables: every session that existed before the reset is gone,
        // including the admin's own.
        mvc.perform(get("/api/auth/me").cookie(tomBefore)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").cookie(lena)).andExpect(status().isUnauthorized());
    }

    // Same context configuration as AuthApiTest/AdminUserApiTest (no demo profile), so that context is reused.
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @AutoConfigureMockMvc
    @Import(TestcontainersConfig.class)
    class OutsideDemoProfile {
        static final String ADMIN_PASSWORD = "paul-admin-pw-1";

        @Autowired MockMvc mvc;
        @Autowired AccountService accounts;
        @Autowired AppUserRepository users;

        @Test void resetRouteAbsentOutsideDemoProfile() throws Exception {
            if (users.findByUsername("paul").isEmpty()) accounts.create("paul", ADMIN_PASSWORD, "paul", true);
            // An authenticated admin with a valid CSRF token: neither 401 nor 403 can explain the result.
            Cookie admin = DemoLogin.login(mvc, "paul", ADMIN_PASSWORD);
            mvc.perform(DemoLogin.withCsrf(mvc, post("/api/demo/reset"), admin)).andExpect(status().isNotFound());
        }
    }
}

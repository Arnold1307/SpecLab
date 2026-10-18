package de.acme.speclab.identity.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.AuthProperties;
import de.acme.speclab.identity.application.JitUserProvisioningService;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SsoIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired AuthProperties authProperties;
    @Autowired AccountService accountService;
    @Autowired AppUserRepository userRepo;
    @Autowired OAuth2AuthenticationSuccessHandler oauth2SuccessHandler;
    @Autowired JitUserProvisioningService jitProvisioningService;

    @BeforeEach
    void setUp() {
        authProperties.setLocalLoginEnabled(true);
        if (userRepo.findByUsername("regular-user").isEmpty()) {
            accountService.create("regular-user", "user-pass", "tom", false);
        }
        if (userRepo.findByUsername("emergency-admin").isEmpty()) {
            accountService.create("emergency-admin", "admin-pass", "sara", true);
        }
    }

    @AfterEach
    void tearDown() {
        authProperties.setLocalLoginEnabled(true);
    }

    @Test
    void shouldReturnSsoProviderStatus() throws Exception {
        mvc.perform(get("/api/auth/sso/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localLoginEnabled").value(true))
                .andExpect(jsonPath("$.providers").isArray());
    }

    @Test
    void shouldEnforceSsoAndAllowOnlyEmergencyAdminWhenLocalLoginDisabled() throws Exception {
        authProperties.setLocalLoginEnabled(false);
        Cookie xsrf = xsrf();

        // 1. Regular user local login rejected with 403 Forbidden
        mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"regular-user\",\"password\":\"user-pass\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(
                        "Die lokale Anmeldung ist für reguläre Benutzer deaktiviert. Bitte verwende Single Sign-On."));

        // 2. Emergency admin local login still permitted
        mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"emergency-admin\",\"password\":\"admin-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(true));
    }

    @Test
    void shouldHandleOAuth2SuccessAndCreateSession() throws Exception {
        OAuth2User oauthUser = new DefaultOAuth2User(
                AuthorityUtils.createAuthorityList("ROLE_USER"),
                Map.of(
                        "preferred_username", "sso.developer",
                        "name", "SSO Developer",
                        "groups", List.of("speclab-devs")
                ),
                "preferred_username"
        );

        OAuth2AuthenticationToken authToken = new OAuth2AuthenticationToken(
                oauthUser,
                Collections.emptyList(),
                "test-idp"
        );

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        oauth2SuccessHandler.onAuthenticationSuccess(request, response, authToken);

        assertThat(response.getRedirectedUrl()).isEqualTo("/");
        assertThat(userRepo.findByUsername("sso.developer")).isPresent();
        assertThat(userRepo.findByUsername("sso.developer").get().getPersonaId()).isEqualTo("sso.developer");
    }

    private Cookie xsrf() throws Exception {
        return mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }
}

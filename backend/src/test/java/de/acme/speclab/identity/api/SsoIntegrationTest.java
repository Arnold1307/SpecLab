package de.acme.speclab.identity.api;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.AuthProperties;
import de.acme.speclab.identity.application.JitUserProvisioningService;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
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
    @Autowired Personas personas;
    @Autowired OAuth2AuthenticationSuccessHandler oauth2SuccessHandler;
    @Autowired JitUserProvisioningService jitProvisioningService;

    @BeforeEach
    void setUp() {
        authProperties.setLocalLoginEnabled(true);
        personas.provisionIfAbsent("sso-reg-persona", "SSO Regular Persona", Role.DEV, "#3b82f6");
        personas.provisionIfAbsent("sso-admin-persona", "SSO Admin Persona", Role.PO, "#ef4444");
        if (userRepo.findByUsername("sso-regular-user").isEmpty()) {
            accountService.create("sso-regular-user", "user-pass", "sso-reg-persona", false);
        }
        if (userRepo.findByUsername("sso-emergency-admin").isEmpty()) {
            accountService.create("sso-emergency-admin", "admin-pass", "sso-admin-persona", true);
        }
    }

    @AfterEach
    void tearDown() {
        authProperties.setLocalLoginEnabled(true);
        // AdminUserApiTest teilt sich die Datenbank und erwartet genau einen aktiven Admin.
        userRepo.findByUsername("sso-emergency-admin").ifPresent(userRepo::delete);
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
                .content("{\"username\":\"sso-regular-user\",\"password\":\"user-pass\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(
                        "Die lokale Anmeldung ist für reguläre Benutzer deaktiviert. Bitte verwende Single Sign-On."));

        // 2. Emergency admin local login still permitted
        mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"sso-emergency-admin\",\"password\":\"admin-pass\"}"))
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

        // Verify session has security context
        Object scObj = request.getSession().getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(scObj).isInstanceOf(SecurityContext.class);
        SecurityContext sc = (SecurityContext) scObj;
        assertThat(sc.getAuthentication()).isNotNull();
        assertThat(sc.getAuthentication().getName()).isEqualTo("sso.developer");
    }

    @Test
    void rejectedSsoLoginLeavesNoSession() throws Exception {
        OAuth2User oauthUser = new DefaultOAuth2User(AuthorityUtils.createAuthorityList("ROLE_USER"),
                Map.of("sub", "stranger", "preferred_username", "sso-emergency-admin"), "sub");
        MockHttpServletRequest request = new MockHttpServletRequest();
        var session = (org.springframework.mock.web.MockHttpSession) request.getSession(true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        oauth2SuccessHandler.onAuthenticationSuccess(request, response,
                new OAuth2AuthenticationToken(oauthUser, Collections.emptyList(), "test-idp"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/?sso_error=rejected");
        assertThat(session.isInvalid()).isTrue();
        assertThat(userRepo.findByUsername("sso-emergency-admin").orElseThrow().isLinkedToSso()).isFalse();
    }

    private Cookie xsrf() throws Exception {
        var res = mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        return res.getCookie("XSRF-TOKEN");
    }
}

package de.acme.speclab.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import de.acme.speclab.TestcontainersConfig;

/** Das XSRF-Cookie trägt Secure (nur über HTTPS) und bleibt für die SPA lesbar (kein HttpOnly). */
@SpringBootTest
@Import(TestcontainersConfig.class)
class SecureCookieTest {

    @Autowired CsrfTokenRepository csrfTokenRepository;

    @Test
    void xsrf_cookie_is_secure_and_readable_by_the_spa() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        CsrfToken token = csrfTokenRepository.generateToken(request);
        csrfTokenRepository.saveToken(token, request, response);

        jakarta.servlet.http.Cookie cookie = response.getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.isHttpOnly()).isFalse();
    }
}

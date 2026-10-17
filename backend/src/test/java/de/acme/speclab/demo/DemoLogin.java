package de.acme.speclab.demo;

import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login and CSRF helpers for the demo tests (same flow as the identity API tests). */
final class DemoLogin {
    private DemoLogin() {}

    static MockHttpServletRequestBuilder withCsrf(MockMvc mvc, MockHttpServletRequestBuilder req, Cookie session)
            throws Exception {
        Cookie xsrf = xsrfCookie(mvc);
        return req.cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    static ResultActions loginAttempt(MockMvc mvc, String username, String password) throws Exception {
        Cookie xsrf = xsrfCookie(mvc);
        return mvc.perform(post("/api/auth/login")
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    static Cookie login(MockMvc mvc, String username, String password) throws Exception {
        Cookie session = loginAttempt(mvc, username, password).andExpect(status().isOk())
            .andReturn().getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();
        return session;
    }

    private static Cookie xsrfCookie(MockMvc mvc) throws Exception {
        Cookie xsrf = mvc.perform(get("/api/auth/status")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        return xsrf;
    }
}

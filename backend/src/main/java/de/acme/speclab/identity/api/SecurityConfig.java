package de.acme.speclab.identity.api;

import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.ApiTokenService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Session-based security: the session (Spring Session JDBC, cookie {@code SESSION}) carries a
 * {@link SpeclabPrincipal}. Unauthenticated {@code /api/**} calls get a 401 ProblemDetail, never a
 * redirect. CSRF uses the SPA pattern: readable {@code XSRF-TOKEN} cookie, echoed as {@code X-XSRF-TOKEN}.
 * Method security is on for {@code @PreAuthorize} on routes outside {@code /api/admin/**} (admin routes).
 * API token authentication via {@link ApiTokenAuthenticationFilter} supports Bearer slk_ tokens.
 * Optional OIDC/OAuth2 authentication via {@link OAuth2AuthenticationSuccessHandler}.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contextRepository,
                                            CsrfTokenRepository csrfTokenRepository,
                                            ApiTokenService apiTokenService,
                                            OAuth2AuthenticationSuccessHandler oauth2SuccessHandler,
                                            Optional<ClientRegistrationRepository> clientRegistrations) throws Exception {
        http.authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/status", "/api/auth/login", "/api/auth/me", "/api/auth/sso/providers").permitAll()
                .requestMatchers("/login/oauth2/**", "/oauth2/**").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Probes are public for the container healthchecks; every other actuator endpoint needs an admin.
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/audit/**", "/api/audit", "/api/compliance/**").hasAnyRole("ADMIN", "AUDITOR")
                // Gate approval endpoints MUST NEVER be called via API tokens (fail-closed).
                .requestMatchers("/api/features/*/workflow/approve", "/api/work-items/*/workflow/approve").hasRole("USER")
                // API tokens never read or change spec content through the ordinary routes; export and MCP are their only spec paths.
                .requestMatchers("/api/specs/**", "/api/spec-questions/**", "/api/work-items/*/spec", "/api/work-items/*/spec/**").hasRole("USER")
                .requestMatchers("/api/comments/**").hasRole("USER")
                // No token scope covers these writes, and a token must never create or revoke tokens.
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/tokens/**").hasAnyRole("USER", "AUDITOR")
                .requestMatchers("/api/tokens/**").hasRole("USER")
                .requestMatchers(writes("/api/tickets/**", "/api/projects", "/api/projects/*/members/**",
                        "/api/projects/*/mappings/**", "/api/projects/*/knowledge/**",
                        "/api/work-items/*/retros", "/api/workflows/templates/**")).hasRole("USER")
                // Dedicated auditors have no ordinary write authority.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/**").hasAnyRole("USER", "API_CLIENT")
                .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/**").hasAnyRole("USER", "API_CLIENT")
                .requestMatchers(org.springframework.http.HttpMethod.PATCH, "/api/**").hasAnyRole("USER", "API_CLIENT")
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/**").hasAnyRole("USER", "API_CLIENT")
                // Read-only MCP endpoint: only API tokens with the spec:export scope.
                .requestMatchers("/mcp").hasAuthority("SCOPE_spec:export")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            // spa(): CookieCsrfTokenRepository.withHttpOnlyFalse() plus a handler that accepts the raw
            // cookie value in the X-XSRF-TOKEN header. AuthController materializes the cookie and
            // rotates it on login.
            .csrf(c -> c.spa().csrfTokenRepository(csrfTokenRepository)
                .ignoringRequestMatchers(request -> {
                    String auth = request.getHeader("Authorization");
                    return auth != null && auth.regionMatches(true, 0, "Bearer slk_", 0, 11);
                }))
            .addFilterBefore(new ApiTokenAuthenticationFilter(apiTokenService), UsernamePasswordAuthenticationFilter.class)
            .securityContext(c -> c.securityContextRepository(contextRepository))
            .requestCache(c -> c.disable())
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .logout(l -> l.logoutUrl("/api/auth/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) ->
                    writeProblem(res, HttpStatus.UNAUTHORIZED, "Nicht angemeldet", "Bitte melde dich an."))
                .accessDeniedHandler((req, res, ex) ->
                    writeProblem(res, HttpStatus.FORBIDDEN, "Zugriff verweigert",
                        "Die Anfrage wurde abgelehnt. Bitte Seite neu laden.")));

        clientRegistrations.ifPresent(repo -> {
            try {
                http.oauth2Login(oauth2 -> oauth2
                        .clientRegistrationRepository(repo)
                        .successHandler(oauth2SuccessHandler));
            } catch (Exception e) {
                throw new IllegalStateException("Failed to configure oauth2Login", e);
            }
        });

        return http.build();
    }

    /** Changing requests (everything but GET, HEAD and OPTIONS) on the given paths. */
    private static RequestMatcher writes(String... patterns) {
        RequestMatcher[] matchers = Arrays.stream(new HttpMethod[] {
                        HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE})
                .flatMap(method -> Arrays.stream(patterns)
                        .map(pattern -> PathPatternRequestMatcher.withDefaults().matcher(method, pattern)))
                .toArray(RequestMatcher[]::new);
        return new OrRequestMatcher(matchers);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
            new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /** Shared by the CSRF filter and AuthController (token rotation at login). */
    @Bean
    CsrfTokenRepository csrfTokenRepository(@Value("${server.servlet.session.cookie.secure:true}") boolean secure) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.secure(secure));
        return repository;
    }

    /** Delegates to {@link AccountService#authenticate}; unknown user, wrong password and disabled account fail identically. */
    @Bean
    AuthenticationManager authenticationManager(AccountService accounts) {
        return auth -> accounts.authenticate(auth.getName(), String.valueOf(auth.getCredentials()))
            .map(u -> UsernamePasswordAuthenticationToken.authenticated(
                new SpeclabPrincipal(u.getId(), u.getUsername(), u.getPersonaId(), u.isAdmin(), u.isAuditor()),
                null,
                u.isAdmin() ? AuthorityUtils.createAuthorityList("ROLE_USER", "ROLE_ADMIN")
                            : u.isAuditor() ? AuthorityUtils.createAuthorityList("ROLE_AUDITOR")
                            : AuthorityUtils.createAuthorityList("ROLE_USER")))
            .orElseThrow(() -> new BadCredentialsException("Anmeldung fehlgeschlagen"));
    }

    private static final JsonMapper PROBLEM_JSON = JsonMapper.builder().build();

    private static void writeProblem(HttpServletResponse res, HttpStatus status, String title, String detail)
            throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write(PROBLEM_JSON.writeValueAsString(new ProblemBody(status.value(), title, detail)));
    }

    /** Same field names as ProblemDetail, serialized by Jackson so quotes in the text cannot break the JSON. */
    private record ProblemBody(int status, String title, String detail) {}
}

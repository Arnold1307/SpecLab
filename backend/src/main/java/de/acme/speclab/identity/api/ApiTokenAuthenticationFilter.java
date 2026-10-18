package de.acme.speclab.identity.api;

import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.identity.domain.ApiToken;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class ApiTokenAuthenticationFilter extends OncePerRequestFilter {

    private final ApiTokenService apiTokenService;

    public ApiTokenAuthenticationFilter(ApiTokenService apiTokenService) {
        this.apiTokenService = apiTokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer slk_", 0, 11)) {
            String rawToken = authHeader.substring(7).trim();
            Optional<ApiToken> tokenOpt = apiTokenService.authenticate(rawToken);
            if (tokenOpt.isPresent()) {
                ApiToken token = tokenOpt.get();
                ApiTokenPrincipal principal = new ApiTokenPrincipal(
                        token.getId(),
                        token.getName(),
                        token.getCreatorPersonaId(),
                        token.getProjectId(),
                        token.getScopes()
                );
                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                authorities.add(new SimpleGrantedAuthority("ROLE_API_CLIENT"));
                for (String scope : token.getScopes()) {
                    authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope));
                }
                UsernamePasswordAuthenticationToken authentication =
                        UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
            }
        }
        filterChain.doFilter(request, response);
    }
}

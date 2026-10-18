package de.acme.speclab.identity.api;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.identity.application.JitUserProvisioningService;
import de.acme.speclab.identity.domain.AppUser;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

@Component
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final JitUserProvisioningService provisioningService;
    private final SecurityContextRepository contextRepository;
    private final ApplicationEventPublisher events;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    public OAuth2AuthenticationSuccessHandler(JitUserProvisioningService provisioningService,
                                             SecurityContextRepository contextRepository,
                                             ApplicationEventPublisher events) {
        this.provisioningService = provisioningService;
        this.contextRepository = contextRepository;
        this.events = events;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        if (authentication.getPrincipal() instanceof OAuth2User oauth2User) {
            AppUser user = provisioningService.provisionAndSync(oauth2User);
            SpeclabPrincipal principal = new SpeclabPrincipal(user.getId(), user.getUsername(), user.getPersonaId(), user.isAdmin(), user.isAuditor());

            var authorities = user.isAdmin()
                    ? AuthorityUtils.createAuthorityList("ROLE_USER", "ROLE_ADMIN")
                    : user.isAuditor() ? AuthorityUtils.createAuthorityList("ROLE_AUDITOR")
                    : AuthorityUtils.createAuthorityList("ROLE_USER");

            var newAuth = UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
            SecurityContext context = contextHolder.createEmptyContext();
            context.setAuthentication(newAuth);
            contextHolder.setContext(context);
            contextRepository.saveContext(context, request, response);

            if (events != null) {
                events.publishEvent(new AuditEvent(
                        user.getId().toString(),
                        ActorKind.USER,
                        null,
                        "AUTH_LOGIN_SUCCESS",
                        "SESSION",
                        user.getId().toString(),
                        Map.of("authSource", "OIDC")
                ));
            }
        }
        response.sendRedirect("/");
    }
}

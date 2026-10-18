package de.acme.speclab.audit.api;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditTrail;
import de.acme.speclab.persona.PersonaPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Logs authorized requests before reading the ledger, so a report includes its own access event. */
@Configuration
class AuditAccessConfiguration implements WebMvcConfigurer {
    private final AuditTrail audit;
    AuditAccessConfiguration(AuditTrail audit) { this.audit = audit; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                String actor = auth.getPrincipal() instanceof PersonaPrincipal p ? p.personaId() : "auditor";
                audit.recordEvent(actor, ActorKind.USER, null, "AUDIT_ACCESS_REQUESTED", "AUDIT",
                        request.getRequestURI().startsWith("/api/compliance") ? "compliance" : "audit",
                        Map.of("method", request.getMethod(), "export", request.getRequestURI().contains("/export")));
                return true;
            }
        }).addPathPatterns("/api/audit", "/api/audit/**", "/api/compliance/**");
    }
}

package de.acme.speclab.persona.api;

import de.acme.speclab.persona.application.PersonaService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Component
public class PersonaFilter extends OncePerRequestFilter {
    public static final String ATTR = "speclab.persona";
    private final PersonaService personas;

    public PersonaFilter(PersonaService personas) {
        this.personas = personas;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        String p = req.getRequestURI();
        return !p.startsWith("/api/") || p.equals("/api/personas") || p.startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var persona = personas.find(req.getHeader("X-Persona"));
        if (persona.isEmpty()) {
            res.setStatus(HttpStatus.BAD_REQUEST.value());
            res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            res.setCharacterEncoding("UTF-8");
            res.getWriter().write("{\"status\":400,\"title\":\"Person fehlt\","
                    + "\"detail\":\"Bitte oben rechts eine Person auswählen.\"}");
            return;
        }
        req.setAttribute(ATTR, persona.get());
        chain.doFilter(req, res);
    }
}

package de.acme.speclab.persona.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.application.PersonaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
public class PersonaController {
    private final PersonaService personas;
    private final CurrentPersona current;

    public PersonaController(PersonaService personas, CurrentPersona current) {
        this.personas = personas;
        this.current = current;
    }

    @GetMapping("/api/personas")
    List<PersonaView> all() {
        return personas.all();
    }

    /** Technischer Prüfpunkt: welche Persona sieht das Backend? */
    @GetMapping("/api/persona-check")
    PersonaView check() {
        return current.get();
    }
}

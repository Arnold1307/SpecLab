package de.acme.speclab.persona.application;

import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.Role;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

@Service
public class PersonaService implements Personas {
    private static final List<String> ORDER = List.of("lena", "tom", "sara", "paul");
    private final PersonaRepository repo;

    public PersonaService(PersonaRepository repo) {
        this.repo = repo;
    }

    @Override
    public Optional<PersonaView> find(String id) {
        return id == null ? Optional.empty() : repo.findById(id).map(PersonaService::view);
    }

    @Override
    public List<PersonaView> all() {
        return repo.findAll().stream()
                .sorted((a, b) -> Integer.compare(ORDER.indexOf(a.getId()), ORDER.indexOf(b.getId())))
                .map(PersonaService::view).toList();
    }

    @Override
    public void provisionIfAbsent(String id, String name, Role role, String avatarColor) {
        if (!repo.existsById(id)) repo.save(new Persona(id, name, role, avatarColor));
    }

    static PersonaView view(Persona p) {
        return new PersonaView(p.getId(), p.getName(), p.getRole(), p.getAvatarColor());
    }
}

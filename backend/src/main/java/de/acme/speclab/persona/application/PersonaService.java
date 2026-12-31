package de.acme.speclab.persona.application;

import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.Role;
import org.springframework.stereotype.Service;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class PersonaService implements Personas {
    private static final List<String> ORDER = List.of("lena", "tom", "sara", "paul");
    private static final String MEMBER_AVATAR_COLOR = "#64748b";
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
        // Unknown ids (members added later) sort after the seeded personas
        return repo.findAll().stream()
                .sorted((a, b) -> Integer.compare(rank(a.getId()), rank(b.getId())))
                .map(PersonaService::view).toList();
    }

    private static int rank(String id) {
        int index = ORDER.indexOf(id);
        return index < 0 ? ORDER.size() : index;
    }

    @Override
    public void provisionIfAbsent(String id, String name, Role role, String avatarColor) {
        if (!repo.existsById(id)) repo.save(new Persona(id, name, role, avatarColor));
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public PersonaView registerMember(String name, String email, Role role) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return repo.findFirstByEmailIgnoreCase(normalizedEmail)
                .map(PersonaService::view)
                .orElseGet(() -> {
                    Persona persona = new Persona(newMemberId(name), name.trim(), role, MEMBER_AVATAR_COLOR);
                    persona.setEmail(normalizedEmail);
                    return view(repo.save(persona));
                });
    }

    @Override
    public Optional<String> emailOf(String id) {
        return id == null ? Optional.empty() : repo.findById(id).map(Persona::getEmail);
    }

    /** Readable id from the name (e.g. "max-mustermann-3f9a2c"), made unique by a random suffix. */
    private String newMemberId(String name) {
        String ascii = Normalizer.normalize(name.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.length() > 20) {
            slug = slug.substring(0, 20).replaceAll("-+$", "");
        }
        String base = slug.isEmpty() ? "member" : slug;
        String id;
        do {
            id = base + "-" + UUID.randomUUID().toString().substring(0, 6);
        } while (repo.existsById(id));
        return id;
    }

    static PersonaView view(Persona p) {
        return new PersonaView(p.getId(), p.getName(), p.getRole(), p.getAvatarColor());
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean pseudonymize(String id) {
        Persona persona = repo.findById(id).orElseThrow();
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(id.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String name = "Ehemalige Person #" + java.util.HexFormat.of().formatHex(hash).substring(0, 12);
            if (name.equals(persona.getName())) return false;
            persona.setName(name);
            return true;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

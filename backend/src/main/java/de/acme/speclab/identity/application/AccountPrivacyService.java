package de.acme.speclab.identity.application;

import de.acme.speclab.identity.AccountPrivacy;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.persona.Personas;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountPrivacyService implements AccountPrivacy {
    private final AppUserRepository users;
    private final Personas personas;

    AccountPrivacyService(AppUserRepository users, Personas personas) {
        this.users = users;
        this.personas = personas;
    }

    @Override
    @Transactional
    public int pseudonymizeDepartedPersonas(Instant disabledBefore) {
        int count = 0;
        for (var user : users.findDepartedForPrivacy(disabledBefore)) {
            if (personas.pseudonymize(user.getPersonaId())) count++;
        }
        return count;
    }
}

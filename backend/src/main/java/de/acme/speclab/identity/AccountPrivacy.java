package de.acme.speclab.identity;

import java.time.Instant;

public interface AccountPrivacy {
    int pseudonymizeDepartedPersonas(Instant disabledBefore);
}

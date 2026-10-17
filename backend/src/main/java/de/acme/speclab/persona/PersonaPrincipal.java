package de.acme.speclab.persona;

/**
 * An authenticated principal that acts as a persona. Implemented by the identity module's session
 * principal, so persona can resolve {@link CurrentPersona} without depending on identity
 * (identity already depends on persona).
 */
public interface PersonaPrincipal {
    String personaId();
}

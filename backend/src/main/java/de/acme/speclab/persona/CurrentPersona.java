package de.acme.speclab.persona;

/** Die Person, in deren Namen die aktuelle Anfrage läuft (aus der angemeldeten Session). */
public interface CurrentPersona {
    PersonaView get();
}

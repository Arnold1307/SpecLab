package de.acme.speclab.persona;

/** Die Person, in deren Namen die aktuelle Anfrage läuft (aus dem Header X-Persona). */
public interface CurrentPersona {
    PersonaView get();
}

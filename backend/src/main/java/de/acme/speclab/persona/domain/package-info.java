// Stufe 2 (Approval, Acceptance, DemoPhase) bildet die Beziehung zu Persona als echte JPA-
// @ManyToOne-Assoziation ab (siehe task-1-brief.md). Damit das kein Spring-Modulith-
// Grenzverstoß ist, wird dieses Package explizit als Named Interface freigegeben.
@org.springframework.modulith.NamedInterface("domain")
package de.acme.speclab.persona.domain;

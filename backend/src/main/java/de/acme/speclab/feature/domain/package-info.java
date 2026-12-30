// Stufe 2 (Release) bildet die Beziehung zu WorkItem als echte JPA-@ManyToOne-Assoziation ab
// (siehe task-1-brief.md). Damit das kein Spring-Modulith-Grenzverstoß ist, wird dieses
// Package explizit als Named Interface freigegeben.
@org.springframework.modulith.NamedInterface("domain")
package de.acme.speclab.feature.domain;

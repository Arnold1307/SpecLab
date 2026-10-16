package de.acme.speclab.persona;

import de.acme.speclab.shared.Role;

public record PersonaView(String id, String name, Role role, String avatarColor) {}

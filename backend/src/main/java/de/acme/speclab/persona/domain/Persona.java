package de.acme.speclab.persona.domain;

import de.acme.speclab.shared.Role;
import jakarta.persistence.*;

@Entity
@Table(name = "persona")
public class Persona {
    @Id private String id;
    private String name;
    @Enumerated(EnumType.STRING) private Role role;
    @Column(name = "avatar_color") private String avatarColor;
    private String email;

    protected Persona() {}

    public Persona(String id, String name, Role role, String avatarColor) {
        this.id = id;
        this.name = name;
        this.role = role;
        this.avatarColor = avatarColor;
    }
    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Role getRole() { return role; }
    public String getAvatarColor() { return avatarColor; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}

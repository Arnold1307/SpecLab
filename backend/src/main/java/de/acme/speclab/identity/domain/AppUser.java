package de.acme.speclab.identity.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id private UUID id;
    @Column(nullable = false, unique = true) private String username;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Column(name = "persona_id", nullable = false, unique = true) private String personaId;
    @Column(nullable = false) private boolean admin;
    @Column(nullable = false) private boolean enabled = true;
    @Column(name = "disabled_at") private Instant disabledAt;
    @Column(nullable = false) private boolean auditor;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected AppUser() {}

    public AppUser(String username, String passwordHash, String personaId, boolean admin) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.passwordHash = passwordHash;
        this.personaId = personaId;
        this.admin = admin;
        this.enabled = true;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getPersonaId() { return personaId; }
    public boolean isAdmin() { return admin; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) {
        if (this.enabled && !enabled) disabledAt = Instant.now();
        if (enabled) disabledAt = null;
        this.enabled = enabled;
    }
    public boolean isAuditor() { return auditor; }
    public void setAuditor(boolean auditor) { this.auditor = auditor; }
    public void changePasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Instant getCreatedAt() { return createdAt; }
}

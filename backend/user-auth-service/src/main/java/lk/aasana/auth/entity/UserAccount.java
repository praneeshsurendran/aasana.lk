package lk.aasana.auth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserAccount {
    @Id
    private UUID id;
    private String email;
    private String passwordHash;
    private String fullName;
    private String phoneNumber;
    private String avatarUrl;
    @Enumerated(EnumType.STRING)
    private AuthProvider authProvider;
    private String providerId;
    private String role;
    private boolean enabled;
    private Instant createdAt;
    private Instant updatedAt;

    protected UserAccount() {
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getFullName() { return fullName; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getAvatarUrl() { return avatarUrl; }
    public AuthProvider getAuthProvider() { return authProvider; }
    public String getProviderId() { return providerId; }
    public String getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }

    public void linkGoogle(String subject, String avatar, Instant now) {
        providerId = subject;
        avatarUrl = avatar;
        updatedAt = now;
    }

    public void updateProfile(String name, String phone, Instant now) {
        fullName = name;
        phoneNumber = phone;
        updatedAt = now;
    }

    public void changeRole(String newRole, Instant now) {
        role = newRole;
        updatedAt = now;
    }
}

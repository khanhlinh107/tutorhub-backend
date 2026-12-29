package com.tutorhub.auth.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.organization.entity.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(name = "email", nullable = false, updatable = false, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform_role", updatable = false, length = 20)
    private Role platformRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    protected User() {
    }

    public User(String email, String passwordHash, String fullName) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.status = UserStatus.PENDING;
    }

    public static User superAdmin(String email, String passwordHash, String fullName) {
        User user = new User(email, passwordHash, fullName);
        user.platformRole = Role.SUPER_ADMIN;
        user.confirmEmail();
        return user;
    }

    /** Marks the address as owned by the user. A locked account stays locked. */
    public void confirmEmail() {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = Instant.now();
        }
        if (status == UserStatus.PENDING) {
            status = UserStatus.ACTIVE;
        }
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public Role getPlatformRole() {
        return platformRole;
    }

    public UserStatus getStatus() {
        return status;
    }
}

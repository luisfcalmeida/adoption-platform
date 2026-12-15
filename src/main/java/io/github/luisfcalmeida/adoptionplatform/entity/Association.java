package io.github.luisfcalmeida.adoptionplatform.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "association")
public class Association {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    private String phone;

    private String address;

    private String description;

    /** BCrypt hash with its algorithm prefix, e.g. {@code {bcrypt}$2a$12$...}. Null until the operator sets a password. */
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(nullable = false)
    private boolean enabled = true;

    /** True after the operator sets an initial password: it must be changed at the first login. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = true;

    /** When an initial password stops working. Null for a password the association chose itself. */
    @Column(name = "password_expires_at")
    private Instant passwordExpiresAt;

    /** The TOTP secret, encrypted by {@code TotpSecretCipher}. Null until enrolment starts. */
    @Column(name = "totp_secret_encrypted")
    private String totpSecretEncrypted;

    /** True once the association proved its app works by sending a first code. */
    @Column(name = "totp_confirmed", nullable = false)
    private boolean totpConfirmed;

    /**
     * The last step whose code was accepted. Read-only here: only AssociationRepository.recordTotpStep writes it,
     * with a conditional update, so a stale copy of this entity can never lower it and let a code work twice.
     */
    @Column(name = "totp_last_used_step", insertable = false, updatable = false)
    private Long totpLastUsedStep;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Association() {

    }

    public Association(String name, String email, String phone, String address, String description) {
        this.name = name;
        this.email = EmailAddresses.normalize(email);
        this.phone = phone;
        this.address = address;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = EmailAddresses.normalize(email);
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public Instant getPasswordExpiresAt() {
        return passwordExpiresAt;
    }

    /** A password set by the operator: it expires, and must be changed at the first login. */
    public void setInitialPassword(String passwordHash, Instant expiresAt) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = true;
        this.passwordExpiresAt = expiresAt;
    }

    /** A password the association chose itself: it doesn't expire. */
    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = false;
        this.passwordExpiresAt = null;
    }

    public boolean isPasswordExpired(Instant now) {
        return passwordExpiresAt != null && !now.isBefore(passwordExpiresAt);
    }

    public String getTotpSecretEncrypted() {
        return totpSecretEncrypted;
    }

    public boolean isTotpConfirmed() {
        return totpConfirmed;
    }

    public Long getTotpLastUsedStep() {
        return totpLastUsedStep;
    }

    /** A new, not yet confirmed secret. Only allowed while TOTP isn't set up (a reset by the operator clears it). */
    public void startTotpEnrolment(String encryptedSecret) {
        if (totpConfirmed) {
            throw new IllegalStateException("TOTP is already set up");
        }
        this.totpSecretEncrypted = encryptedSecret;
    }

    public void confirmTotp() {
        this.totpConfirmed = true;
    }

}
package egov.scholarship.escholar.auth.model;

import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.security.AesStringConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** Represents a user account across student, provider, and admin roles. */
@Table(name = "users" , indexes = {
        @Index(name = "idx_users_role",columnList = "role"),
        @Index(name = "idx_users_status",columnList = "status"),
        @Index(name = "idx_users_delete_stage",columnList = "delete_stage"),
})
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 50)
    private String username;

    @Column(nullable = false, length = 255)
    private String email;

    /** Encrypted backup email used for account recovery. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "recovery_email", length = 512)
    private String recoveryEmail;

    /** Role that controls what parts of the system the user can access. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** Current account status such as ACTIVE, LOCK, or ARCHIVE. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.ACTIVE;

    @Column(name = "status_remarks", length = 255)
    private String statusRemarks;

    @Column(name = "email_verified", nullable = false)
    private Boolean emailVerified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Column(name = "mfa_enabled")
    private Boolean mfaEnabled;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    /** Tracks whether the user is active, soft-deleted, or permanently purged. */
    @Enumerated(EnumType.STRING)
    @Column(name = "delete_stage", nullable = false, length = 20)
    private DeleteStage deleteStage = DeleteStage.NONE;

    /** Timestamp set when the account is soft-deleted. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "purged_at")
    private LocalDateTime purgedAt;







}

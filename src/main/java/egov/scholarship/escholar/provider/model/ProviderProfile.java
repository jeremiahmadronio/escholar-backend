package egov.scholarship.escholar.provider.model;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.shared.enums.OrganizationType;
import egov.scholarship.escholar.shared.security.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** Stores organization and representative details for a scholarship provider account. */
@Entity
@Table(name = "provider_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProviderProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** User account linked to this provider profile. */
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "organization_name", nullable = false, length = 200)
    private String organizationName;

    /** Category of the provider organization such as LGU, NGO, or private entity. */
    @Enumerated(EnumType.STRING)
    @Column(name = "organization_type", nullable = false, length = 50)
    private OrganizationType organizationType;

    @Column(name = "parent_agency", length = 200)
    private String parentAgency;

    /** Encrypted government or SEC registration number. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "registration_no", length = 255)
    private String registrationNo;

    /** Encrypted tax identification number. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "tin", length = 255)
    private String tin;

    /** Encrypted office street address. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "street", length = 512)
    private String street;

    @Column(name = "barangay", length = 100)
    private String barangay;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "province", length = 100)
    private String province;

    @Column(name = "zip_code", length = 10)
    private String zipCode;

    @Column(name = "psgc_code", length = 20)
    private String psgcCode;

    @Column(name = "website", length = 255)
    private String website;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "representative_name", nullable = false, length = 150)
    private String representativeName;

    @Column(name = "designation", length = 100)
    private String designation;

    /** Encrypted representative contact phone number. */
    @Convert(converter = AesStringConverter.class)
    @Column(name = "contact_phone", length = 255)
    private String contactPhone;

    @Column(name = "logo_url", length = 255)
    private String logoUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
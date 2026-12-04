package com.rtb.manageyourmoneybackend.renters.entity;

import com.rtb.manageyourmoneybackend.renters.enums.RenterStatus;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "renters")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Renter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(name = "firestore_key", nullable = false, unique = true)
    private String firestoreKey;

    @Column(nullable = false)
    private String name;

    @Column(name = "mobile_number")
    private String mobileNumber;

    @Column(name = "email_id")
    private String emailId;

    @Column(name = "room_number")
    private String roomNumber;

    private String occupation;

    @Column(name = "no_of_family_members")
    @Builder.Default
    private Integer noOfFamilyMembers = 1;

    @Column(name = "renter_id")
    private String renterId;

    @Column(name = "renter_password")
    private String renterPassword;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private RenterStatus status = RenterStatus.ACTIVE;

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl;

    // Renter Documents Array mapped to JSONB
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<RenterDocument> documents;

    @Builder.Default
    private boolean synced = false;

    @Column(nullable = false, updatable = false)
    private Instant created;

    @Column(nullable = false)
    private Instant modified;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.created == null) this.created = now;
        if (this.modified == null) this.modified = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.modified = Instant.now();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RenterDocument {
        private String documentName;
        private String documentValue;
    }
}
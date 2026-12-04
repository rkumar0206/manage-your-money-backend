package com.rtb.manageyourmoneybackend.renters.entity;

import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "properties")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "firestore_key", nullable = false, unique = true)
    private String firestoreKey;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String address;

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
}
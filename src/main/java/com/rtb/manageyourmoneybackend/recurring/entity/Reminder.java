package com.rtb.manageyourmoneybackend.recurring.entity;

import com.rtb.manageyourmoneybackend.recurring.enums.ReminderChannel;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderRefType;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderType;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "reminders")
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "key", length = 100)
    private String key;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private ReminderType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "ref_type", nullable = false, length = 30)
    private ReminderRefType refType;

    @Column(name = "ref_id")
    private Long refId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "remind_at", nullable = false)
    private Instant remindAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReminderStatus status = ReminderStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 20)
    private ReminderChannel channel = ReminderChannel.IN_APP;

    //@CreationTimestamp
    @Column(name = "created", nullable = false)
    private Instant created;

    //@UpdateTimestamp
    @Column(name = "modified", nullable = false)
    private Instant modified;
}
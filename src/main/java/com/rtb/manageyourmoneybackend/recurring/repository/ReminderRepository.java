package com.rtb.manageyourmoneybackend.recurring.repository;

import com.rtb.manageyourmoneybackend.recurring.entity.Reminder;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderRefType;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    Optional<Reminder> findByIdAndUser_Id(Long id, Long userId);

    /**
     * Active = PENDING and remindAt <= now.
     * The service additionally drops (and lazily marks DONE) any reminder whose
     * referenced occurrence is no longer PENDING/OVERDUE — there is no FK to join on.
     */
    @Query("""
        select r from Reminder r
        where r.user.id = :userId
          and r.status = :status
          and r.remindAt <= :now
        order by r.remindAt asc, r.id asc
        """)
    List<Reminder> findActive(@Param("userId") Long userId,
                              @Param("status") ReminderStatus status,
                              @Param("now") Instant now);

    long countByUser_IdAndStatusAndRemindAtLessThanEqual(Long userId,
                                                         ReminderStatus status,
                                                         Instant now);

    boolean existsByRefTypeAndRefIdAndStatusIn(ReminderRefType refType,
                                               Long refId,
                                               Collection<ReminderStatus> statuses);

    // -------------------------------------------------------------------------
    // Bulk status transitions for an occurrence's reminders
    //   paid / skipped   -> DONE        from [PENDING, DISMISSED]
    //   occurrence gone  -> CANCELLED   from [PENDING, DISMISSED]
    // -------------------------------------------------------------------------

    @Modifying(flushAutomatically = true)
    @Query("""
        update Reminder r
        set r.status = :newStatus,
            r.modified = :now
        where r.refType = :refType
          and r.refId = :refId
          and r.status in :currentStatuses
        """)
    int updateStatusByRef(@Param("refType") ReminderRefType refType,
                          @Param("refId") Long refId,
                          @Param("currentStatuses") Collection<ReminderStatus> currentStatuses,
                          @Param("newStatus") ReminderStatus newStatus,
                          @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("""
        update Reminder r
        set r.status = :newStatus,
            r.modified = :now
        where r.refType = :refType
          and r.refId in :refIds
          and r.status in :currentStatuses
        """)
    int updateStatusByRefIds(@Param("refType") ReminderRefType refType,
                             @Param("refIds") Collection<Long> refIds,
                             @Param("currentStatuses") Collection<ReminderStatus> currentStatuses,
                             @Param("newStatus") ReminderStatus newStatus,
                             @Param("now") Instant now);

    @Query("""
    select r from Reminder r
    where r.user.id = :userId
      and r.type = :type
      and r.status = :status
      and r.remindAt > :now
    order by r.remindAt asc, r.id asc
    """)
    List<Reminder> findScheduledByType(@Param("userId") Long userId,
                                       @Param("type") ReminderType type,
                                       @Param("status") ReminderStatus status,
                                       @Param("now") Instant now);
}
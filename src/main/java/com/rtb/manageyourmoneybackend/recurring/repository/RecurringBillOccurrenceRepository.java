package com.rtb.manageyourmoneybackend.recurring.repository;

import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RecurringBillOccurrenceRepository extends JpaRepository<RecurringBillOccurrence, Long> {

    // -------------------------------------------------------------------------
    // Ownership / single fetch
    // -------------------------------------------------------------------------

    @EntityGraph(attributePaths = {"bill", "bill.category"})
    Optional<RecurringBillOccurrence> findByIdAndUser_Id(Long id, Long userId);

    /**
     * Row-level lock for pay / skip / reopen. No fetch joins on purpose:
     * FOR UPDATE on joined rows would also lock bill/category rows in Postgres.
     * Lazy access to bill/category happens inside the service transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select o from RecurringBillOccurrence o
        where o.id = :id
          and o.user.id = :userId
        """)
    Optional<RecurringBillOccurrence> findByIdAndUserIdForUpdate(@Param("id") Long id,
                                                                 @Param("userId") Long userId);

    // -------------------------------------------------------------------------
    // Paginated search (GET /recurring-bills/occurrences)
    //   billId / status / from / to are optional (null = no filter)
    // -------------------------------------------------------------------------

    @Query(
            value = """
            select o from RecurringBillOccurrence o
            join fetch o.bill b
            join fetch b.category
            where o.user.id = :userId
              and (:billId is null or b.id = :billId)
              and (:status is null or o.status = :status)
              and (:from is null or o.dueDate >= :from)
              and (:to is null or o.dueDate <= :to)
            """,
            countQuery = """
            select count(o) from RecurringBillOccurrence o
            where o.user.id = :userId
              and (:billId is null or o.bill.id = :billId)
              and (:status is null or o.status = :status)
              and (:from is null or o.dueDate >= :from)
              and (:to is null or o.dueDate <= :to)
            """
    )
    Page<RecurringBillOccurrence> search(@Param("userId") Long userId,
                                         @Param("billId") Long billId,
                                         @Param("status") OccurrenceStatus status,
                                         @Param("from") LocalDate from,
                                         @Param("to") LocalDate to,
                                         Pageable pageable);

    // -------------------------------------------------------------------------
    // Upcoming (GET /recurring-bills/upcoming?days=N)
    //   overdue + everything due up to `until` (today + N days)
    // -------------------------------------------------------------------------

    @Query("""
        select o from RecurringBillOccurrence o
        join fetch o.bill b
        join fetch b.category
        where o.user.id = :userId
          and o.status in :statuses
          and o.dueDate <= :until
        order by o.dueDate asc, o.id asc
        """)
    List<RecurringBillOccurrence> findOpenUpTo(@Param("userId") Long userId,
                                               @Param("statuses") Collection<OccurrenceStatus> statuses,
                                               @Param("until") LocalDate until);

    // -------------------------------------------------------------------------
    // Earliest open occurrence for the summary ("nextDue")
    // Caller passes PageRequest.of(0, 1).
    // -------------------------------------------------------------------------

    @Query("""
        select o from RecurringBillOccurrence o
        join fetch o.bill b
        where o.user.id = :userId
          and o.status in :statuses
        order by o.dueDate asc, o.id asc
        """)
    List<RecurringBillOccurrence> findOpenOrdered(@Param("userId") Long userId,
                                                  @Param("statuses") Collection<OccurrenceStatus> statuses,
                                                  Pageable pageable);

    // -------------------------------------------------------------------------
    // nextDueDate per bill for the bill list (one query for all bills on the page)
    // Earliest unresolved (PENDING or OVERDUE) occurrence per bill.
    // Skip the call when billIds is empty.
    // -------------------------------------------------------------------------

    @Query("""
        select o.bill.id as billId, min(o.dueDate) as nextDueDate
        from RecurringBillOccurrence o
        where o.bill.id in :billIds
          and o.status in :statuses
        group by o.bill.id
        """)
    List<BillNextDueProjection> findNextDueDatesByBillIds(@Param("billIds") Collection<Long> billIds,
                                                          @Param("statuses") Collection<OccurrenceStatus> statuses);

    // -------------------------------------------------------------------------
    // Counts for summary
    // -------------------------------------------------------------------------

    long countByUser_IdAndStatus(Long userId, OccurrenceStatus status);

    /** Overdue = still open and due date already passed (works even before the daily job runs). */
    long countByUser_IdAndStatusInAndDueDateLessThan(Long userId,
                                                     Collection<OccurrenceStatus> statuses,
                                                     LocalDate date);

    /** Due within [from, to] inclusive, still open. */
    long countByUser_IdAndStatusInAndDueDateBetween(Long userId,
                                                    Collection<OccurrenceStatus> statuses,
                                                    LocalDate from,
                                                    LocalDate to);

    // -------------------------------------------------------------------------
    // Bill completion check (no open occurrences left)
    // -------------------------------------------------------------------------

    boolean existsByBill_IdAndStatusIn(Long billId, Collection<OccurrenceStatus> statuses);

    // -------------------------------------------------------------------------
    // Generation idempotency
    // -------------------------------------------------------------------------

    @Query("""
        select o.dueDate from RecurringBillOccurrence o
        where o.bill.id = :billId
          and o.dueDate between :from and :to
        """)
    List<LocalDate> findExistingDueDates(@Param("billId") Long billId,
                                         @Param("from") LocalDate from,
                                         @Param("to") LocalDate to);

    // -------------------------------------------------------------------------
    // Scheduler: auto-post (active + autoPost bills, due/overdue occurrences)
    // -------------------------------------------------------------------------

    @Query("""
        select o from RecurringBillOccurrence o
        join fetch o.bill b
        join fetch b.category
        where b.status = :billStatus
          and b.autoPost = true
          and o.status in :statuses
          and o.dueDate <= :today
        order by o.dueDate asc, o.id asc
        """)
    List<RecurringBillOccurrence> findAutoPostDue(@Param("billStatus") BillStatus billStatus,
                                                  @Param("statuses") Collection<OccurrenceStatus> statuses,
                                                  @Param("today") LocalDate today);

    // -------------------------------------------------------------------------
    // Scheduler: mark overdue
    // -------------------------------------------------------------------------

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update RecurringBillOccurrence o
        set o.status = :overdue,
            o.modified = :now
        where o.status = :pending
          and o.dueDate < :today
        """)
    int markOverdue(@Param("pending") OccurrenceStatus pending,
                    @Param("overdue") OccurrenceStatus overdue,
                    @Param("today") LocalDate today,
                    @Param("now") Instant now);

    // -------------------------------------------------------------------------
    // Edit / pause: remove future PENDING occurrences (dueDate >= from)
    //   - find ids first so the service can cancel their reminders
    //   - then bulk delete
    // -------------------------------------------------------------------------

    @Query("""
        select o.id from RecurringBillOccurrence o
        where o.bill.id = :billId
          and o.status = :status
          and o.dueDate >= :from
        """)
    List<Long> findIdsByBillAndStatusAndDueDateGreaterThanEqual(@Param("billId") Long billId,
                                                                @Param("status") OccurrenceStatus status,
                                                                @Param("from") LocalDate from);

    @Modifying(flushAutomatically = true)
    @Query("""
        delete from RecurringBillOccurrence o
        where o.bill.id = :billId
          and o.status = :status
          and o.dueDate >= :from
        """)
    int deleteByBillAndStatusAndDueDateGreaterThanEqual(@Param("billId") Long billId,
                                                        @Param("status") OccurrenceStatus status,
                                                        @Param("from") LocalDate from);

    // -------------------------------------------------------------------------
    // Archive: remove all open (PENDING + OVERDUE) occurrences
    // -------------------------------------------------------------------------

    @Query("""
        select o.id from RecurringBillOccurrence o
        where o.bill.id = :billId
          and o.status in :statuses
        """)
    List<Long> findIdsByBillAndStatusIn(@Param("billId") Long billId,
                                        @Param("statuses") Collection<OccurrenceStatus> statuses);

    @Modifying(flushAutomatically = true)
    @Query("""
        delete from RecurringBillOccurrence o
        where o.bill.id = :billId
          and o.status in :statuses
        """)
    int deleteByBillAndStatusIn(@Param("billId") Long billId,
                                @Param("statuses") Collection<OccurrenceStatus> statuses);

    Optional<RecurringBillOccurrence> findByExpense_Id(Long expenseId);

    @Query("""
    select o from RecurringBillOccurrence o
    join fetch o.bill b
    where o.id in :ids
    """)
    List<RecurringBillOccurrence> findAllByIdInWithBill(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RecurringBillOccurrence o where o.id = :id")
    Optional<RecurringBillOccurrence> findByIdForUpdate(@Param("id") Long id);
}
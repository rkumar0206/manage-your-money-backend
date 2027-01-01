package com.rtb.manageyourmoneybackend.recurring.repository;

import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBill;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RecurringBillRepository extends JpaRepository<RecurringBill, Long> {

    // -------------------------------------------------------------------------
    // Ownership / single fetch
    // -------------------------------------------------------------------------

    @EntityGraph(attributePaths = "category")
    Optional<RecurringBill> findByIdAndUser_Id(Long id, Long userId);

    // -------------------------------------------------------------------------
    // List (GET /recurring-bills)
    //   status != null  -> findByUser_IdAndStatus
    //   status == null, includeArchived == false -> findByUser_IdAndStatusNot(ARCHIVED)
    //   status == null, includeArchived == true  -> findByUser_Id
    // -------------------------------------------------------------------------

    @EntityGraph(attributePaths = "category")
    Page<RecurringBill> findByUser_Id(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Page<RecurringBill> findByUser_IdAndStatus(Long userId, BillStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Page<RecurringBill> findByUser_IdAndStatusNot(Long userId, BillStatus status, Pageable pageable);

    // -------------------------------------------------------------------------
    // Summary
    // -------------------------------------------------------------------------

    @Query("""
        select b from RecurringBill b
        join fetch b.category
        where b.user.id = :userId
          and b.status = :status
        """)
    List<RecurringBill> findAllByUserAndStatusWithCategory(@Param("userId") Long userId,
                                                           @Param("status") BillStatus status);

    long countByUser_IdAndStatus(Long userId, BillStatus status);

    // -------------------------------------------------------------------------
    // Category-deletion guard: how many non-terminal bills still use the category
    // (service checks > 0 -> 409, e.g. with statuses = [ACTIVE, PAUSED])
    // -------------------------------------------------------------------------

    long countByCategory_IdAndStatusIn(Long categoryId, Collection<BillStatus> statuses);

    // -------------------------------------------------------------------------
    // Scheduler
    // -------------------------------------------------------------------------

    List<RecurringBill> findByStatus(BillStatus status);

    List<RecurringBill> findByStatusAndEndDateBefore(BillStatus status, LocalDate date);

    @Query("select b.id from RecurringBill b where b.status = :status")
    List<Long> findIdsByStatus(@Param("status") BillStatus status);

    @Query("select b from RecurringBill b join fetch b.user where b.id = :id")
    Optional<RecurringBill> findByIdWithUser(@Param("id") Long id);
}
package com.rtb.manageyourmoneybackend.recurring.service;

import com.rtb.manageyourmoneybackend.common.model.PageResponse;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceAdjustRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.PayOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.SkipOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

/**
 * Operations on recurring-bill occurrences (the concrete due instances).
 * All methods are scoped to {@code userId}.
 */
public interface RecurringOccurrenceService {

    /**
     * Paginated occurrence search with optional filters. Null parameters mean "no filter".
     * Supports {@code billId}, {@code status}, inclusive {@code from}/{@code to} due-date range.
     */
    PageResponse<OccurrenceResponseDTO> search(
            Long userId,
            Long billId,
            OccurrenceStatus status,
            LocalDate from,
            LocalDate to,
            Pageable pageable
    );

    /** Single occurrence by id, or 404 when missing / not owned by {@code userId}. */
    OccurrenceResponseDTO getById(Long userId, Long id);

    /**
     * Marks an open ({@code PENDING} / {@code OVERDUE}) occurrence as {@code PAID}:
     * creates a regular expense in the bill's category, links it on the occurrence,
     * and marks the occurrence's active reminders {@code DONE}.
     * Row is locked to prevent double payment.
     */
    OccurrenceResponseDTO pay(Long userId, Long id, PayOccurrenceRequest req);

    /**
     * Marks an open occurrence as {@code SKIPPED} (no expense) and marks its
     * active reminders {@code DONE}. Idempotent when already skipped.
     */
    OccurrenceResponseDTO skip(Long userId, Long id, SkipOccurrenceRequest req);

    /**
     * Reverts a {@code PAID} or {@code SKIPPED} occurrence back to open
     * ({@code PENDING}, or {@code OVERDUE} if the due date already passed).
     * If the occurrence was paid, the linked expense is deleted.
     * A fresh reminder is created when none is active. Idempotent when already open.
     */
    OccurrenceResponseDTO reopen(Long userId, Long id);

    /**
     * Adjusts an open occurrence: due date, expected amount, and/or note.
     * Rejects a due-date change that collides with another occurrence of the same bill.
     * When the due date moves, active reminders are cancelled and recreated.
     */
    OccurrenceResponseDTO adjust(Long userId, Long id, OccurrenceAdjustRequest req);

    /**
     * Integration hook for the expense-deletion flow: when a recurring-created
     * expense is deleted, revert its occurrence to open and recreate a reminder.
     * Must be called BEFORE deleting the expense (same transaction).
     */
    void revertForDeletedExpense(Long expenseId);

    /**
     * Scheduler-facing auto-pay for a due/overdue occurrence. Idempotent: returns
     * the current state unchanged if the occurrence is already PAID/SKIPPED, or if
     * the bill is no longer eligible (archived / paused / not auto-post / not FIXED).
     * Creates the expense with {@code created = dueDate 09:00 IST}, {@code paidSource = AUTO}.
     */
    OccurrenceResponseDTO autoPost(Long occurrenceId);
}
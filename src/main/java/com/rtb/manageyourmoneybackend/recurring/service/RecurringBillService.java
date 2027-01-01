package com.rtb.manageyourmoneybackend.recurring.service;

import com.rtb.manageyourmoneybackend.common.model.PageResponse;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillCreateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillSummaryResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillUpdateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.UpcomingOccurrencesResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Recurring bills (bills/subscriptions templates) + their upcoming occurrences
 * and summary/upcoming views.
 *
 * <p>All methods are scoped to the authenticated user passed in as {@code userId}.</p>
 */
public interface RecurringBillService {

    /**
     * Paginated list of the user's recurring bills.
     *
     * @param status          optional exact status filter; when null, uses {@code includeArchived}
     * @param includeArchived when {@code status == null}: true → all statuses,
     *                        false → everything except {@code ARCHIVED}
     */
    PageResponse<RecurringBillResponseDTO> list(
            Long userId,
            BillStatus status,
            boolean includeArchived,
            Pageable pageable
    );

    /** Single bill by id, or 404 when missing / not owned by {@code userId}. */
    RecurringBillResponseDTO getById(Long userId, Long id);

    /**
     * Creates a bill as {@code ACTIVE}, materializes upcoming occurrences and
     * reminders (horizon policy from {@code RecurrenceCalculator}), and returns it
     * with {@code nextDueDate}.
     */
    RecurringBillResponseDTO create(Long userId, RecurringBillCreateRequest req);

    /**
     * Updates the bill, drops future {@code PENDING} occurrences (+ cancels their
     * reminders) and regenerates from the new schedule when the bill is {@code ACTIVE}.
     * Overdue and paid/skipped history is preserved.
     */
    RecurringBillResponseDTO update(Long userId, Long id, RecurringBillUpdateRequest req);

    /**
     * Pauses an {@code ACTIVE} bill: sets {@code PAUSED}, clears future
     * {@code PENDING} occurrences and cancels their reminders. Idempotent when
     * already paused; 400 for other statuses.
     */
    RecurringBillResponseDTO pause(Long userId, Long id);

    /**
     * Resumes a {@code PAUSED} bill: sets {@code ACTIVE} and regenerates occurrences
     * from today onward (paused period is not backfilled). Idempotent when already
     * active; 400 for other statuses.
     */
    RecurringBillResponseDTO resume(Long userId, Long id);

    /**
     * Soft-archives a bill: sets {@code ARCHIVED}, deletes all open
     * ({@code PENDING} / {@code OVERDUE}) occurrences and cancels their reminders.
     * Paid/skipped history is kept. Idempotent.
     */
    void archive(Long userId, Long id);

    /**
     * Summary for the dashboard: active/paused counts, overdue and due-this-week
     * counts, normalized monthly/yearly totals (fixed-amount active bills only),
     * subscription monthly total, per-category monthly breakdown, and the earliest
     * open occurrence as {@code nextDue}.
     */
    RecurringBillSummaryResponseDTO getSummary(Long userId);

    /**
     * Open occurrences ({@code PENDING} / {@code OVERDUE}) due on or before
     * {@code today + days}, ordered by due date.
     *
     * @param days 0..365
     */
    UpcomingOccurrencesResponseDTO getUpcoming(Long userId, int days);

    /**
     * Guard to call from the category deletion flow: throws 409 when any
     * {@code ACTIVE} or {@code PAUSED} recurring bill still references the category.
     */
    void ensureCategoryNotInUse(Long categoryId);
}

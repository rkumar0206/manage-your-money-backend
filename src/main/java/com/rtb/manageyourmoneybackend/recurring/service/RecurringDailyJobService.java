package com.rtb.manageyourmoneybackend.recurring.service;

import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBill;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillOccurrenceRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Orchestrates the 4 daily recurring-bill phases. Each item (bill / occurrence)
 * runs in its own transaction via {@link TransactionTemplate}; one failure is
 * logged and skipped so the rest of the run completes.
 *
 * <p>Order matters: generation → auto-post → mark overdue → complete ended.
 * Re-running any phase is idempotent.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecurringDailyJobService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");
    private static final List<OccurrenceStatus> OPEN_STATUSES =
            List.of(OccurrenceStatus.PENDING, OccurrenceStatus.OVERDUE);

    private final RecurringBillRepository billRepository;
    private final RecurringBillOccurrenceRepository occurrenceRepository;
    private final RecurringOccurrenceGenerator generator;
    private final RecurringOccurrenceService occurrenceService;
    private final TransactionTemplate transactionTemplate;

    public void runDaily() {
        LocalDate today = LocalDate.now(APP_ZONE);
        Instant now = Instant.now();

        int generated = generateUpcoming(today, now);
        int autoPosted = autoPost(today);
        int markedOverdue = markOverdue(today, now);
        int completed = completeEnded(today, now);

        log.info("Recurring bills daily job done: generatedBills={}, autoPosted={}, "
                        + "markedOverdue={}, completedBills={}",
                generated, autoPosted, markedOverdue, completed);
    }

    // =========================================================================
    // Phase 1: generate upcoming occurrences + reminders for active bills
    // =========================================================================

    private int generateUpcoming(LocalDate today, Instant now) {
        List<Long> billIds = billRepository.findIdsByStatus(BillStatus.ACTIVE);
        int processed = 0;

        for (Long billId : billIds) {
            try {
                Boolean ok = transactionTemplate.execute(status -> {
                    RecurringBill bill = billRepository.findByIdWithUser(billId).orElse(null);
                    if (bill == null || bill.getStatus() != BillStatus.ACTIVE) {
                        return false;
                    }
                    generator.generateForBill(bill, today, now);
                    return true;
                });
                if (Boolean.TRUE.equals(ok)) {
                    processed++;
                }
            } catch (Exception e) {
                log.error("Occurrence generation failed for bill {}", billId, e);
            }
        }
        return processed;
    }

    // =========================================================================
    // Phase 2: auto-post due/overdue occurrences (ACTIVE + autoPost + FIXED)
    // =========================================================================

    private int autoPost(LocalDate today) {
        List<RecurringBillOccurrence> due = occurrenceRepository
                .findAutoPostDue(BillStatus.ACTIVE, OPEN_STATUSES, today);
        int posted = 0;

        for (RecurringBillOccurrence occ : due) {
            try {
                Boolean wasAutoPosted = transactionTemplate.execute(status -> {
                    boolean wasOpen = occ.getStatus() == OccurrenceStatus.PENDING
                            || occ.getStatus() == OccurrenceStatus.OVERDUE;
                    occurrenceService.autoPost(occ.getId());
                    return wasOpen;
                });
                if (Boolean.TRUE.equals(wasAutoPosted)) {
                    posted++;
                }
            } catch (Exception e) {
                log.error("Auto-post failed for occurrence {}", occ.getId(), e);
            }
        }
        return posted;
    }

    // =========================================================================
    // Phase 3: mark PENDING occurrences with dueDate < today as OVERDUE
    // =========================================================================

    private int markOverdue(LocalDate today, Instant now) {
        try {
            Integer updated = transactionTemplate.execute(status ->
                    occurrenceRepository.markOverdue(
                            OccurrenceStatus.PENDING,
                            OccurrenceStatus.OVERDUE,
                            today,
                            now));
            return updated != null ? updated : 0;
        } catch (Exception e) {
            log.error("Mark-overdue sweep failed", e);
            return 0;
        }
    }

    // =========================================================================
    // Phase 4: complete ACTIVE bills whose endDate has passed and no open occurrences
    // =========================================================================

    private int completeEnded(LocalDate today, Instant now) {
        List<RecurringBill> candidates =
                billRepository.findByStatusAndEndDateBefore(BillStatus.ACTIVE, today);
        int completed = 0;

        for (RecurringBill bill : candidates) {
            try {
                Boolean ok = transactionTemplate.execute(status -> {
                    if (occurrenceRepository.existsByBill_IdAndStatusIn(
                            bill.getId(), OPEN_STATUSES)) {
                        return false;
                    }
                    RecurringBill fresh = billRepository.findById(bill.getId()).orElse(null);
                    if (fresh == null || fresh.getStatus() != BillStatus.ACTIVE) {
                        return false;
                    }
                    fresh.setStatus(BillStatus.COMPLETED);
                    fresh.setModified(now);
                    billRepository.save(fresh);
                    return true;
                });
                if (Boolean.TRUE.equals(ok)) {
                    completed++;
                }
            } catch (Exception e) {
                log.error("Bill completion failed for bill {}", bill.getId(), e);
            }
        }
        return completed;
    }
}
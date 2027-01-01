package com.rtb.manageyourmoneybackend.recurring.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.exception.BadRequestException;
import com.rtb.manageyourmoneybackend.common.exception.DuplicateResourceException;
import com.rtb.manageyourmoneybackend.common.exception.ResourceNotFoundException;
import com.rtb.manageyourmoneybackend.common.model.PageResponse;
import com.rtb.manageyourmoneybackend.expense.dto.ExpenseCreateRequestDTO;
import com.rtb.manageyourmoneybackend.expense.dto.ExpenseResponseDTO;
import com.rtb.manageyourmoneybackend.expense.entity.Expense;
import com.rtb.manageyourmoneybackend.expense.event.ExpenseDeletedEvent;
import com.rtb.manageyourmoneybackend.expense.repository.ExpenseRepository;
import com.rtb.manageyourmoneybackend.expense.service.ExpenseService;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceAdjustRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.PayOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.SkipOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBill;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.enums.*;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillOccurrenceRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.ReminderRepository;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringOccurrenceGenerator;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringOccurrenceService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecurringOccurrenceServiceImpl implements RecurringOccurrenceService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");

    private static final List<ReminderStatus> ACTIVE_REMINDER_STATUSES =
            List.of(ReminderStatus.PENDING, ReminderStatus.DISMISSED);

    private final RecurringBillOccurrenceRepository occurrenceRepository;
    private final ReminderRepository reminderRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseService expenseService;
    private final RecurringOccurrenceGenerator generator;
    private final CacheEvictionService cacheEvictionService;

    private static final String[] RECURRING_USER_CACHES = {
            CacheNameConstants.RECURRING_BILL_BY_ID,
            CacheNameConstants.RECURRING_BILL_LIST,
            CacheNameConstants.RECURRING_BILL_SUMMARY,
            CacheNameConstants.RECURRING_UPCOMING,
            CacheNameConstants.RECURRING_OCCURRENCE_BY_ID,
            CacheNameConstants.RECURRING_OCCURRENCE_LIST,
            CacheNameConstants.REMINDER_ACTIVE,
            CacheNameConstants.REMINDER_COUNT,
            CacheNameConstants.REMINDER_SCHEDULED
    };

    @PersistenceContext
    private EntityManager entityManager;

    // =========================================================================
    // Read
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_OCCURRENCE_LIST,
            key = "#userId + ':bill=' + (#billId == null ? '' : #billId)"
                    + " + ':status=' + (#status == null ? '' : #status)"
                    + " + ':from=' + (#from == null ? '' : #from)"
                    + " + ':to=' + (#to == null ? '' : #to)"
                    + " + ':page:' + #pageable.pageNumber"
                    + " + ':' + #pageable.pageSize"
                    + " + ':' + #pageable.sort.toString()")
    public PageResponse<OccurrenceResponseDTO> search(
            Long userId,
            Long billId,
            OccurrenceStatus status,
            LocalDate from,
            LocalDate to,
            Pageable pageable
    ) {
        LocalDate today = LocalDate.now(APP_ZONE);
        return PageResponse.fromPage(
                occurrenceRepository
                        .search(userId, billId, status, from, to, pageable)
                        .map(o -> toResponse(o, today)));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_OCCURRENCE_BY_ID,
            key = "#userId + ':' + #id",
            condition = "#userId != null && #id != null")
    public OccurrenceResponseDTO getById(Long userId, Long id) {
        RecurringBillOccurrence occ = occurrenceRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Occurrence not found"));
        return toResponse(occ, LocalDate.now(APP_ZONE));
    }

    // =========================================================================
    // Pay
    // =========================================================================

    @Override
    @Transactional
    public OccurrenceResponseDTO pay(Long userId, Long id, PayOccurrenceRequest req) {
        RecurringBillOccurrence occ = loadForUpdate(userId, id);
        RecurringBill bill = occ.getBill();
        ensureBillNotArchived(bill);

        if (occ.getStatus() == OccurrenceStatus.PAID) {
            throw new DuplicateResourceException("Occurrence is already paid");
        }
        if (occ.getStatus() == OccurrenceStatus.SKIPPED) {
            throw new DuplicateResourceException("Occurrence is skipped. Reopen it before paying.");
        }

        BigDecimal amount = req != null && req.getAmount() != null
                ? req.getAmount()
                : occ.getExpectedAmount();
        if (amount == null) {
            throw new BadRequestException("Amount is required for variable-amount bills");
        }
        if (amount.signum() < 0) {
            throw new BadRequestException("Amount must be >= 0");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);

        Instant now = Instant.now();
        Instant paidAt = req != null && req.getPaidAt() != null ? req.getPaidAt() : now;

        List<String> methods = req != null && req.getPaymentMethods() != null
                ? normalizePaymentMethods(req.getPaymentMethods())
                : bill.getPaymentMethods();

        String spentOn = req != null ? trimToNull(req.getSpentOn()) : null;
        if (spentOn == null) {
            spentOn = bill.getName();
        }

        String note = req != null ? trimToNull(req.getNote()) : null;
        if (note != null && note.length() > 500) {
            throw new BadRequestException("Note must not exceed 500 characters");
        }

        ExpenseCreateRequestDTO expenseReq = ExpenseCreateRequestDTO.builder()
                .spentOn(spentOn)
                .currency(bill.getCurrency())
                .amount(amount)
                .categoryId(bill.getCategory().getId())
                .paymentMethods(methods)
                .created(paidAt)
                .build();

        ExpenseResponseDTO created = expenseService.create(userId, expenseReq);
        Expense expenseRef = expenseRepository.getReferenceById(created.getId());

        occ.setStatus(OccurrenceStatus.PAID);
        occ.setPaidAt(paidAt);
        occ.setPaidAmount(amount);
        occ.setPaidSource(PaidSource.MANUAL);
        occ.setExpense(expenseRef);
        if (note != null) {
            occ.setNote(note);
        }
        occ.setModified(now);
        occurrenceRepository.save(occ);

        reminderRepository.updateStatusByRef(
                ReminderRefType.RECURRING_OCCURRENCE,
                occ.getId(),
                ACTIVE_REMINDER_STATUSES,
                ReminderStatus.DONE,
                now
        );

        evictUserCaches(userId);
        return toResponse(occ, LocalDate.now(APP_ZONE));
    }

    // =========================================================================
    // Skip
    // =========================================================================

    @Override
    @Transactional
    public OccurrenceResponseDTO skip(Long userId, Long id, SkipOccurrenceRequest req) {
        RecurringBillOccurrence occ = loadForUpdate(userId, id);
        RecurringBill bill = occ.getBill();
        ensureBillNotArchived(bill);

        if (occ.getStatus() == OccurrenceStatus.SKIPPED) {
            return toResponse(occ, LocalDate.now(APP_ZONE));
        }
        if (occ.getStatus() == OccurrenceStatus.PAID) {
            throw new DuplicateResourceException("Occurrence is already paid. Reopen it before skipping.");
        }

        Instant now = Instant.now();
        occ.setStatus(OccurrenceStatus.SKIPPED);

        if (req != null) {
            String note = trimToNull(req.getNote());
            if (note != null) {
                if (note.length() > 500) {
                    throw new BadRequestException("Note must not exceed 500 characters");
                }
                occ.setNote(note);
            }
        }

        occ.setModified(now);
        occurrenceRepository.save(occ);

        reminderRepository.updateStatusByRef(
                ReminderRefType.RECURRING_OCCURRENCE,
                occ.getId(),
                ACTIVE_REMINDER_STATUSES,
                ReminderStatus.DONE,
                now
        );

        evictUserCaches(userId);
        return toResponse(occ, LocalDate.now(APP_ZONE));
    }

    // =========================================================================
    // Reopen
    // =========================================================================

    @Override
    @Transactional
    public OccurrenceResponseDTO reopen(Long userId, Long id) {
        RecurringBillOccurrence occ = loadForUpdate(userId, id);
        RecurringBill bill = occ.getBill();
        ensureBillNotArchived(bill);
        if (bill.getStatus() == BillStatus.COMPLETED) {
            throw new DuplicateResourceException("Bill is completed; reopen is not allowed");
        }

        if (occ.getStatus() == OccurrenceStatus.PENDING
                || occ.getStatus() == OccurrenceStatus.OVERDUE) {
            return toResponse(occ, LocalDate.now(APP_ZONE));
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        Expense linkedExpense = occ.getExpense();
        Long linkedExpenseId = linkedExpense != null ? linkedExpense.getId() : null;

        occ.setExpense(null);
        occ.setPaidAt(null);
        occ.setPaidAmount(null);
        occ.setPaidSource(null);
        occ.setStatus(today.isAfter(occ.getDueDate())
                ? OccurrenceStatus.OVERDUE
                : OccurrenceStatus.PENDING);
        occ.setModified(now);
        occurrenceRepository.save(occ);

        if (linkedExpenseId != null) {
            expenseService.delete(userId, linkedExpenseId);
        }

        ensureActiveReminder(bill, occ, now);

        evictUserCaches(userId);
        return toResponse(occ, today);
    }

    // =========================================================================
    // Adjust (optional PATCH)
    // =========================================================================

    @Override
    @Transactional
    public OccurrenceResponseDTO adjust(Long userId, Long id, OccurrenceAdjustRequest req) {
        RecurringBillOccurrence occ = loadForUpdate(userId, id);
        RecurringBill bill = occ.getBill();
        ensureBillNotArchived(bill);

        if (occ.getStatus() == OccurrenceStatus.PAID
                || occ.getStatus() == OccurrenceStatus.SKIPPED) {
            throw new DuplicateResourceException("Only open (pending/overdue) occurrences can be adjusted");
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);
        boolean dueDateChanged = false;
        boolean changed = false;

        if (req != null && req.getDueDate() != null
                && !req.getDueDate().equals(occ.getDueDate())) {
            LocalDate newDue = req.getDueDate();
            List<LocalDate> existing = occurrenceRepository
                    .findExistingDueDates(bill.getId(), newDue, newDue);
            if (!existing.isEmpty()) {
                throw new DuplicateResourceException("Another occurrence for this bill already exists on " + newDue);
            }
            occ.setDueDate(newDue);
            dueDateChanged = true;
            changed = true;
        }

        if (req != null && req.getExpectedAmount() != null) {
            if (req.getExpectedAmount().signum() < 0) {
                throw new BadRequestException("Expected amount must be >= 0");
            }
            occ.setExpectedAmount(req.getExpectedAmount().setScale(2, RoundingMode.HALF_UP));
            changed = true;
        }

        if (req != null) {
            String note = trimToNull(req.getNote());
            if (note != null) {
                if (note.length() > 500) {
                    throw new BadRequestException("Note must not exceed 500 characters");
                }
                occ.setNote(note);
                changed = true;
            }
        }

        if (!changed) {
            return toResponse(occ, today);
        }

        occ.setStatus(today.isAfter(occ.getDueDate())
                ? OccurrenceStatus.OVERDUE
                : OccurrenceStatus.PENDING);
        occ.setModified(now);
        occurrenceRepository.save(occ);

        if (dueDateChanged) {
            reminderRepository.updateStatusByRef(
                    ReminderRefType.RECURRING_OCCURRENCE,
                    occ.getId(),
                    ACTIVE_REMINDER_STATUSES,
                    ReminderStatus.CANCELLED,
                    now
            );
            reminderRepository.save(generator.buildReminder(bill, occ, now));
        }

        evictUserCaches(userId);
        return toResponse(occ, today);
    }

    // =========================================================================
    // Expense-deletion hook
    // =========================================================================

    @Override
    @Transactional
    public void revertForDeletedExpense(Long expenseId) {

        RecurringBillOccurrence occ = occurrenceRepository.findByExpense_Id(expenseId)
                .orElse(null);
        if (occ == null) {
            return;
        }

        if (occ.getBill().getStatus() == BillStatus.ARCHIVED) {
            // Bill is archived — keep the occurrence as a tombstone (PAID with no linked expense)
            // or delete it. Simplest: just leave it alone.
            return;
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        occ.setExpense(null);
        occ.setPaidAt(null);
        occ.setPaidAmount(null);
        occ.setPaidSource(null);
        occ.setStatus(today.isAfter(occ.getDueDate())
                ? OccurrenceStatus.OVERDUE
                : OccurrenceStatus.PENDING);
        occ.setModified(now);
        occurrenceRepository.save(occ);

        evictUserCaches(occ.getUser().getId());
        ensureActiveReminder(occ.getBill(), occ, now);
    }

    @Override
    @Transactional
    public OccurrenceResponseDTO autoPost(Long occurrenceId) {
        RecurringBillOccurrence occ = occurrenceRepository.findByIdForUpdate(occurrenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Occurrence not found"));
        RecurringBill bill = occ.getBill();
        LocalDate today = LocalDate.now(APP_ZONE);

        if (bill.getStatus() != BillStatus.ACTIVE
                || !bill.isAutoPost()
                || bill.getAmountType() != AmountType.FIXED
                || occ.getExpectedAmount() == null) {
            return toResponse(occ, today);
        }
        if (occ.getStatus() == OccurrenceStatus.PAID
                || occ.getStatus() == OccurrenceStatus.SKIPPED) {
            return toResponse(occ, today);
        }

        Instant now = Instant.now();
        Instant expenseCreated = occ.getDueDate().atTime(9, 0).atZone(APP_ZONE).toInstant();

        ExpenseCreateRequestDTO expenseReq = ExpenseCreateRequestDTO.builder()
                .spentOn(bill.getName())
                .currency(bill.getCurrency())
                .amount(occ.getExpectedAmount())
                .categoryId(bill.getCategory().getId())
                .paymentMethods(bill.getPaymentMethods())
                .created(expenseCreated)
                .build();

        ExpenseResponseDTO created = expenseService.create(occ.getUser().getId(), expenseReq);
        Expense expenseRef = expenseRepository.getReferenceById(created.getId());

        occ.setStatus(OccurrenceStatus.PAID);
        occ.setPaidAt(now);
        occ.setPaidAmount(occ.getExpectedAmount());
        occ.setPaidSource(PaidSource.AUTO);
        occ.setExpense(expenseRef);
        occ.setModified(now);
        occurrenceRepository.save(occ);

        reminderRepository.updateStatusByRef(
                ReminderRefType.RECURRING_OCCURRENCE,
                occ.getId(),
                ACTIVE_REMINDER_STATUSES,
                ReminderStatus.DONE,
                now
        );

        evictUserCaches(occ.getUser().getId());
        return toResponse(occ, today);
    }

    @EventListener
    public void onExpenseDeleted(ExpenseDeletedEvent event) {
        revertForDeletedExpense(event.expenseId());
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private RecurringBillOccurrence loadForUpdate(Long userId, Long id) {
        return occurrenceRepository.findByIdAndUserIdForUpdate(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Occurrence not found"));
    }

    private void ensureBillNotArchived(RecurringBill bill) {
        if (bill.getStatus() == BillStatus.ARCHIVED) {
            throw new DuplicateResourceException("Bill is archived");
        }
    }

    // replace private buildReminder usages with generator.buildReminder(...)
    private void ensureActiveReminder(RecurringBill bill, RecurringBillOccurrence occ, Instant now) {
        boolean hasActive = reminderRepository.existsByRefTypeAndRefIdAndStatusIn(
                ReminderRefType.RECURRING_OCCURRENCE,
                occ.getId(),
                ACTIVE_REMINDER_STATUSES
        );
        if (hasActive) return;
        reminderRepository.save(generator.buildReminder(bill, occ, now));
    }

    private OccurrenceResponseDTO toResponse(RecurringBillOccurrence o, LocalDate today) {
        RecurringBill b = o.getBill();
        long daysUntilDue = ChronoUnit.DAYS.between(today, o.getDueDate());

        return new OccurrenceResponseDTO(
                o.getId(),
                b.getId(),
                b.getName(),
                b.getKind(),
                b.getCategory() != null ? b.getCategory().getId() : null,
                b.getCategory() != null ? b.getCategory().getName() : null,
                b.getPaymentMethods(),
                o.getDueDate(),
                o.getExpectedAmount(),
                o.getStatus(),
                o.getPaidAt(),
                o.getPaidAmount(),
                o.getPaidSource(),
                o.getExpense() != null ? o.getExpense().getId() : null,
                o.getNote(),
                daysUntilDue,
                o.getCreated(),
                o.getModified()
        );
    }

    private List<String> normalizePaymentMethods(List<String> methods) {
        if (methods == null) {
            return null;
        }
        List<String> normalized = methods.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        return normalized.isEmpty() ? null : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void evictUserCaches(Long userId) {
        if (userId == null) return;
        try {
            cacheEvictionService.evictByUser(userId, RECURRING_USER_CACHES);
        } catch (Exception ex) {
            log.warn("Occurrence cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
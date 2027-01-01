package com.rtb.manageyourmoneybackend.recurring.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.exception.BadRequestException;
import com.rtb.manageyourmoneybackend.common.model.PageResponse;
import com.rtb.manageyourmoneybackend.expensecategory.entity.ExpenseCategory;
import com.rtb.manageyourmoneybackend.expensecategory.repository.ExpenseCategoryRepository;
import com.rtb.manageyourmoneybackend.recurring.dto.*;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBill;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.enums.*;
import com.rtb.manageyourmoneybackend.recurring.repository.BillNextDueProjection;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillOccurrenceRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.ReminderRepository;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringBillService;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringOccurrenceGenerator;
import com.rtb.manageyourmoneybackend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

import static com.rtb.manageyourmoneybackend.common.util.CommonAppUtil.validateIdField;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecurringBillServiceImpl implements RecurringBillService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");

    private static final List<OccurrenceStatus> OPEN_STATUSES =
            List.of(OccurrenceStatus.PENDING, OccurrenceStatus.OVERDUE);

    private static final List<ReminderStatus> ACTIVE_REMINDER_STATUSES =
            List.of(ReminderStatus.PENDING, ReminderStatus.DISMISSED);

    private final RecurringBillRepository billRepository;
    private final RecurringBillOccurrenceRepository occurrenceRepository;
    private final ReminderRepository reminderRepository;
    private final ExpenseCategoryRepository categoryRepository;
    private final UserRepository userRepository;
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

    // =========================================================================
    // List / Get
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_BILL_LIST,
            key = "#userId + ':status=' + (#status == null ? '' : #status)"
                    + " + ':arch=' + #includeArchived"
                    + " + ':page:' + #pageable.pageNumber"
                    + " + ':' + #pageable.pageSize"
                    + " + ':' + #pageable.sort.toString()")
    public PageResponse<RecurringBillResponseDTO> list(
            Long userId,
            BillStatus status,
            boolean includeArchived,
            Pageable pageable
    ) {
        Page<RecurringBill> page;
        if (status != null) {
            page = billRepository.findByUser_IdAndStatus(userId, status, pageable);
        } else if (includeArchived) {
            page = billRepository.findByUser_Id(userId, pageable);
        } else {
            page = billRepository.findByUser_IdAndStatusNot(userId, BillStatus.ARCHIVED, pageable);
        }

        List<Long> ids = page.getContent().stream().map(RecurringBill::getId).toList();
        Map<Long, LocalDate> nextDue = nextDueDateMap(ids);

        return PageResponse.fromPage(page.map(b -> toResponse(b, nextDue.get(b.getId()))));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_BILL_BY_ID,
            key = "#userId + ':' + #id",
            condition = "#userId != null && #id != null")
    public RecurringBillResponseDTO getById(Long userId, Long id) {

        validateIdField(userId, "userId");
        validateIdField(id, "id");

        RecurringBill bill = loadBill(userId, id);
        Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
        return toResponse(bill, nextDue.get(bill.getId()));
    }

    // =========================================================================
    // Create
    // =========================================================================

    @Override
    @Transactional
    public RecurringBillResponseDTO create(Long userId, RecurringBillCreateRequest req) {

        validateIdField(userId, "userId");

        Validated v = validate(
                req.getName(),
                req.getDescription(),
                req.getKind(),
                req.getAmountType(),
                req.getAmount(),
                req.getCurrency(),
                req.getCategoryId(),
                req.getPaymentMethods(),
                req.getFrequency(),
                req.getInterval(),
                req.getStartDate(),
                req.getEndDate(),
                req.getAutoPost(),
                req.getReminderDaysBefore(),
                req.getNote(),
                userId
        );

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        RecurringBill bill = new RecurringBill();
        bill.setUser(userRepository.getReferenceById(userId));
        setBillValues(v, bill);
        bill.setStatus(BillStatus.ACTIVE);
        bill.setKey(UUID.randomUUID().toString());
        bill.setSynced(false);
        bill.setCreated(now);
        bill.setModified(now);

        billRepository.save(bill);

        generator.generateForBill(bill, today, now);

        evictUserCaches(userId);
        Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
        return toResponse(bill, nextDue.get(bill.getId()));
    }

    private void setBillValues(Validated v, RecurringBill bill) {
        bill.setName(v.name());
        bill.setDescription(v.description());
        bill.setKind(v.kind());
        bill.setAmountType(v.amountType());
        bill.setAmount(v.amount());
        bill.setCurrency(v.currency());
        bill.setCategory(v.category());
        bill.setPaymentMethods(v.paymentMethods());
        bill.setFrequency(v.frequency());
        bill.setIntervalCount(v.interval());
        bill.setStartDate(v.startDate());
        bill.setEndDate(v.endDate());
        bill.setAutoPost(v.autoPost());
        bill.setReminderDaysBefore(v.reminderDaysBefore());
        bill.setNote(v.note());
    }

    // =========================================================================
    // Update
    // =========================================================================

    @Override
    @Transactional
    public RecurringBillResponseDTO update(Long userId, Long id, RecurringBillUpdateRequest req) {

        validateIdField(userId, "userId");
        validateIdField(id, "id");

        RecurringBill bill = loadBill(userId, id);

        if (bill.getStatus() == BillStatus.ARCHIVED) {
            throw new BadRequestException("Archived bill cannot be updated");
        }

        Validated v = validate(
                req.getName(),
                req.getDescription(),
                req.getKind(),
                req.getAmountType(),
                req.getAmount(),
                req.getCurrency(),
                req.getCategoryId(),
                req.getPaymentMethods(),
                req.getFrequency(),
                req.getInterval(),
                req.getStartDate(),
                req.getEndDate(),
                req.getAutoPost(),
                req.getReminderDaysBefore(),
                req.getNote(),
                userId
        );

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        setBillValues(v, bill);

        bill.setModified(now);
        billRepository.save(bill);

        // Future pending occurrences are dropped and re-generated from the new schedule.
        deleteFuturePendingOccurrencesAndCancelReminders(bill.getId(), today, now);

        if (bill.getStatus() == BillStatus.ACTIVE) {
            generator.generateForBill(bill, today, now);
        }

        Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
        evictUserCaches(userId);
        return toResponse(bill, nextDue.get(bill.getId()));
    }

    // =========================================================================
    // Pause / Resume / Archive
    // =========================================================================

    @Override
    @Transactional
    public RecurringBillResponseDTO pause(Long userId, Long id) {

        validateIdField(userId, "userId");
        validateIdField(id, "id");

        RecurringBill bill = loadBill(userId, id);

        if (bill.getStatus() == BillStatus.PAUSED) {
            Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
            return toResponse(bill, nextDue.get(bill.getId()));
        }
        if (bill.getStatus() != BillStatus.ACTIVE) {
            throw new BadRequestException("Only active bills can be paused");
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        bill.setStatus(BillStatus.PAUSED);
        bill.setPausedAt(now);
        bill.setModified(now);
        billRepository.save(bill);

        deleteFuturePendingOccurrencesAndCancelReminders(bill.getId(), today, now);

        Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
        evictUserCaches(userId);
        return toResponse(bill, nextDue.get(bill.getId()));
    }

    @Override
    @Transactional
    public RecurringBillResponseDTO resume(Long userId, Long id) {

        validateIdField(userId, "userId");
        validateIdField(id, "id");

        RecurringBill bill = loadBill(userId, id);

        if (bill.getStatus() == BillStatus.ACTIVE) {
            Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
            return toResponse(bill, nextDue.get(bill.getId()));
        }
        if (bill.getStatus() != BillStatus.PAUSED) {
            throw new BadRequestException("Only paused bills can be resumed");
        }

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(APP_ZONE);

        bill.setStatus(BillStatus.ACTIVE);
        bill.setPausedAt(null);
        bill.setModified(now);
        billRepository.save(bill);

        generator.generateForBill(bill, today, now);

        Map<Long, LocalDate> nextDue = nextDueDateMap(List.of(bill.getId()));
        evictUserCaches(userId);
        return toResponse(bill, nextDue.get(bill.getId()));
    }

    @Override
    @Transactional
    public void archive(Long userId, Long id) {

        validateIdField(userId, "userId");
        validateIdField(id, "id");

        RecurringBill bill = loadBill(userId, id);
        if (bill.getStatus() == BillStatus.ARCHIVED) {
            return;
        }

        Instant now = Instant.now();
        bill.setStatus(BillStatus.ARCHIVED);
        bill.setModified(now);
        billRepository.save(bill);

        deleteAllOpenOccurrencesAndCancelReminders(bill.getId(), now);
        evictUserCaches(userId);
    }

    // =========================================================================
    // Summary / Upcoming
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_BILL_SUMMARY, key = "#userId + ':summary'")
    public RecurringBillSummaryResponseDTO getSummary(Long userId) {

        validateIdField(userId, "userId");

        LocalDate today = LocalDate.now(APP_ZONE);

        List<RecurringBill> active =
                billRepository.findAllByUserAndStatusWithCategory(userId, BillStatus.ACTIVE);
        long pausedCount = billRepository.countByUser_IdAndStatus(userId, BillStatus.PAUSED);
        long overdueCount = occurrenceRepository
                .countByUser_IdAndStatusInAndDueDateLessThan(userId, OPEN_STATUSES, today);
        long dueThisWeekCount = occurrenceRepository
                .countByUser_IdAndStatusInAndDueDateBetween(
                        userId, OPEN_STATUSES, today, today.plusDays(6));

        BigDecimal monthlyTotal = BigDecimal.ZERO;
        BigDecimal yearlyTotal = BigDecimal.ZERO;
        BigDecimal subscriptionMonthlyTotal = BigDecimal.ZERO;
        Map<Long, CategoryAccumulator> byCategory = new LinkedHashMap<>();

        for (RecurringBill b : active) {
            BigDecimal monthly = monthlyEquivalent(b);
            BigDecimal yearly = yearlyEquivalent(b);

            if (monthly != null) {
                monthlyTotal = monthlyTotal.add(monthly);
            }
            if (yearly != null) {
                yearlyTotal = yearlyTotal.add(yearly);
            }
            if (monthly != null && b.getKind() == BillKind.SUBSCRIPTION) {
                subscriptionMonthlyTotal = subscriptionMonthlyTotal.add(monthly);
            }
            if (monthly != null && b.getCategory() != null) {
                Long catId = b.getCategory().getId();
                CategoryAccumulator acc = byCategory.computeIfAbsent(
                        catId, k -> new CategoryAccumulator(k, b.getCategory().getName()));
                acc.amount = acc.amount.add(monthly);
            }
        }

        List<CategoryMonthlyAmountDTO> categoryList = byCategory.values().stream()
                .map(a -> new CategoryMonthlyAmountDTO(
                        a.categoryId, a.categoryName, a.amount.setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(CategoryMonthlyAmountDTO::getMonthlyAmount).reversed()
                        .thenComparing(CategoryMonthlyAmountDTO::getCategoryName,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        NextDueDTO nextDue = null;
        List<RecurringBillOccurrence> nextList = occurrenceRepository
                .findOpenOrdered(userId, OPEN_STATUSES, PageRequest.of(0, 1));
        if (!nextList.isEmpty()) {
            RecurringBillOccurrence o = nextList.getFirst();
            nextDue = new NextDueDTO(
                    o.getId(),
                    o.getBill().getId(),
                    o.getBill().getName(),
                    o.getDueDate(),
                    o.getExpectedAmount(),
                    ChronoUnit.DAYS.between(today, o.getDueDate())
            );
        }

        return new RecurringBillSummaryResponseDTO(
                active.size(),
                pausedCount,
                overdueCount,
                dueThisWeekCount,
                monthlyTotal.setScale(2, RoundingMode.HALF_UP),
                yearlyTotal.setScale(2, RoundingMode.HALF_UP),
                subscriptionMonthlyTotal.setScale(2, RoundingMode.HALF_UP),
                categoryList,
                nextDue
        );
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RECURRING_UPCOMING, key = "#userId + ':' + #days")
    public UpcomingOccurrencesResponseDTO getUpcoming(Long userId, int days) {

        validateIdField(userId, "userId");

        if (days < 0 || days > 365) {
            throw new BadRequestException("Days must be between 0 and 365");
        }

        LocalDate today = LocalDate.now(APP_ZONE);
        LocalDate until = today.plusDays(days);

        List<RecurringBillOccurrence> occurrences =
                occurrenceRepository.findOpenUpTo(userId, OPEN_STATUSES, until);

        List<OccurrenceResponseDTO> dtos = occurrences.stream()
                .map(o -> toOccurrenceResponse(o, today))
                .toList();

        return new UpcomingOccurrencesResponseDTO(dtos);
    }

    // =========================================================================
    // Category deletion guard
    // =========================================================================

    /**
     * Call from the category deletion flow before deleting the category.
     * Throws 409 when ACTIVE or PAUSED recurring bills still reference it.
     */
    @Override
    @Transactional(readOnly = true)
    public void ensureCategoryNotInUse(Long categoryId) {

        validateIdField(categoryId, "categoryId");

        long count = billRepository.countByCategory_IdAndStatusIn(
                categoryId, List.of(BillStatus.ACTIVE, BillStatus.PAUSED));
        if (count > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Category is used by " + count + " recurring bill(s). Archive or reassign them first."
            );
        }
    }

    private void deleteFuturePendingOccurrencesAndCancelReminders(
            Long billId, LocalDate today, Instant now
    ) {
        List<Long> ids = occurrenceRepository
                .findIdsByBillAndStatusAndDueDateGreaterThanEqual(
                        billId, OccurrenceStatus.PENDING, today);
        if (ids.isEmpty()) {
            return;
        }

        reminderRepository.updateStatusByRefIds(
                ReminderRefType.RECURRING_OCCURRENCE,
                ids,
                ACTIVE_REMINDER_STATUSES,
                ReminderStatus.CANCELLED,
                now
        );
        occurrenceRepository.deleteByBillAndStatusAndDueDateGreaterThanEqual(
                billId, OccurrenceStatus.PENDING, today);
    }

    private void deleteAllOpenOccurrencesAndCancelReminders(Long billId, Instant now) {
        List<Long> ids = occurrenceRepository.findIdsByBillAndStatusIn(billId, OPEN_STATUSES);
        if (ids.isEmpty()) {
            return;
        }

        reminderRepository.updateStatusByRefIds(
                ReminderRefType.RECURRING_OCCURRENCE,
                ids,
                ACTIVE_REMINDER_STATUSES,
                ReminderStatus.CANCELLED,
                now
        );
        occurrenceRepository.deleteByBillAndStatusIn(billId, OPEN_STATUSES);
    }

    // =========================================================================
    // Validation
    // =========================================================================

    private Validated validate(
            String rawName,
            String rawDescription,
            BillKind kind,
            AmountType amountType,
            BigDecimal rawAmount,
            String rawCurrency,
            Long categoryId,
            List<String> paymentMethods,
            RecurrenceFrequency frequency,
            Integer interval,
            LocalDate startDate,
            LocalDate endDate,
            Boolean autoPost,
            Integer reminderDaysBefore,
            String note,
            Long userId
    ) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            throw new BadRequestException("Name is required");
        }
        if (name.length() > 255) {
            throw new BadRequestException("Name must not exceed 255 characters");
        }

        String description = trimToNull(rawDescription);
        if (description != null && description.length() > 255) {
            throw new BadRequestException("Description must not exceed 255 characters");
        }

        String noteTrim = trimToNull(note);
        if (noteTrim != null && noteTrim.length() > 500) {
            throw new BadRequestException("Note must not exceed 500 characters");
        }

        BillKind resolvedKind = kind != null ? kind : BillKind.BILL;
        AmountType resolvedAmountType = amountType != null ? amountType : AmountType.FIXED;

        BigDecimal amount = null;
        if (resolvedAmountType == AmountType.FIXED) {
            if (rawAmount == null) {
                throw new BadRequestException("Amount is required for fixed bills");
            }
            if (rawAmount.signum() < 0) {
                throw new BadRequestException("Amount must be >= 0");
            }
            amount = rawAmount.setScale(2, RoundingMode.HALF_UP);
        }

        boolean resolvedAutoPost = Boolean.TRUE.equals(autoPost);
        if (resolvedAutoPost && resolvedAmountType != AmountType.FIXED) {
            throw new BadRequestException("Auto-post is only allowed for fixed-amount bills");
        }

        if (categoryId == null) {
            throw new BadRequestException("Category is required");
        }
        ExpenseCategory category = categoryRepository.findByIdAndUser_Id(categoryId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Category not found"));

        if (frequency == null) {
            throw new BadRequestException("Frequency is required");
        }

        int resolvedInterval = interval == null ? 1 : interval;
        if (resolvedInterval <= 0) {
            throw new BadRequestException("Interval must be greater than 0");
        }

        if (startDate == null) {
            throw new BadRequestException("Start date is required");
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BadRequestException("End date must be on or after start date");
        }

        int resolvedReminderDays = reminderDaysBefore == null ? 3 : reminderDaysBefore;
        if (resolvedReminderDays < 0 || resolvedReminderDays > 30) {
            throw new BadRequestException("Reminder days must be between 0 and 30");
        }

        String currency = trimToNull(rawCurrency);
        if (currency == null) {
            currency = "₹";
        }
        if (currency.length() > 10) {
            throw new BadRequestException("Currency must not exceed 10 characters");
        }

        List<String> methods = normalizePaymentMethods(paymentMethods);

        return new Validated(
                name,
                description,
                resolvedKind,
                resolvedAmountType,
                amount,
                currency,
                category,
                methods,
                frequency,
                resolvedInterval,
                startDate,
                endDate,
                resolvedAutoPost,
                resolvedReminderDays,
                noteTrim
        );
    }

    // =========================================================================
    // Mappers
    // =========================================================================

    private RecurringBillResponseDTO toResponse(RecurringBill b, LocalDate nextDueDate) {
        BigDecimal monthly = monthlyEquivalent(b);
        BigDecimal yearly = yearlyEquivalent(b);

        return new RecurringBillResponseDTO(
                b.getId(),
                b.getName(),
                b.getDescription(),
                b.getKind(),
                b.getAmountType(),
                b.getAmount(),
                b.getCurrency(),
                b.getCategory() != null ? b.getCategory().getId() : null,
                b.getCategory() != null ? b.getCategory().getName() : null,
                b.getPaymentMethods(),
                b.getFrequency(),
                b.getIntervalCount(),
                b.getStartDate(),
                b.getEndDate(),
                nextDueDate,
                b.getStatus(),
                b.isAutoPost(),
                b.getReminderDaysBefore(),
                b.getNote(),
                monthly,
                yearly,
                b.getCreated(),
                b.getModified(),
                b.isSynced()
        );
    }

    private OccurrenceResponseDTO toOccurrenceResponse(RecurringBillOccurrence o, LocalDate today) {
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

    private BigDecimal yearlyEquivalent(RecurringBill b) {
        if (b.getAmount() == null || b.getFrequency() == null || b.getIntervalCount() <= 0) {
            return null;
        }

        BigDecimal amount = b.getAmount();
        int interval = b.getIntervalCount();

        BigDecimal yearly = switch (b.getFrequency()) {
            case DAILY -> amount.multiply(BigDecimal.valueOf(365))
                    .divide(BigDecimal.valueOf(interval), 4, RoundingMode.HALF_UP);
            case WEEKLY -> amount.multiply(BigDecimal.valueOf(52))
                    .divide(BigDecimal.valueOf(interval), 4, RoundingMode.HALF_UP);
            case MONTHLY -> amount.multiply(BigDecimal.valueOf(12))
                    .divide(BigDecimal.valueOf(interval), 4, RoundingMode.HALF_UP);
            case YEARLY -> amount
                    .divide(BigDecimal.valueOf(interval), 4, RoundingMode.HALF_UP);
        };

        return yearly.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal monthlyEquivalent(RecurringBill b) {
        BigDecimal yearly = yearlyEquivalent(b);
        if (yearly == null) {
            return null;
        }
        return yearly.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private RecurringBill loadBill(Long userId, Long id) {
        return billRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Recurring bill not found"));
    }

    private Map<Long, LocalDate> nextDueDateMap(List<Long> billIds) {
        if (billIds.isEmpty()) {
            return Map.of();
        }
        List<BillNextDueProjection> projections =
                occurrenceRepository.findNextDueDatesByBillIds(billIds, OPEN_STATUSES);
        return projections.stream().collect(Collectors.toMap(
                BillNextDueProjection::getBillId,
                BillNextDueProjection::getNextDueDate
        ));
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

    private record Validated(
            String name,
            String description,
            BillKind kind,
            AmountType amountType,
            BigDecimal amount,
            String currency,
            ExpenseCategory category,
            List<String> paymentMethods,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate startDate,
            LocalDate endDate,
            boolean autoPost,
            int reminderDaysBefore,
            String note
    ) {
    }

    private static final class CategoryAccumulator {
        final Long categoryId;
        final String categoryName;
        BigDecimal amount = BigDecimal.ZERO;

        CategoryAccumulator(Long categoryId, String categoryName) {
            this.categoryId = categoryId;
            this.categoryName = categoryName;
        }
    }

    private void evictUserCaches(Long userId) {
        try {
            cacheEvictionService.evictByUser(userId, RECURRING_USER_CACHES);
        } catch (Exception ex) {
            log.warn("Recurring bill cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
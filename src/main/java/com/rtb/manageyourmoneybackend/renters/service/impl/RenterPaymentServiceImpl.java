package com.rtb.manageyourmoneybackend.renters.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.exception.DuplicateResourceException;
import com.rtb.manageyourmoneybackend.common.service.HelperServiceImpl;
import com.rtb.manageyourmoneybackend.common.util.CommonAppUtil;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.renters.adapters.RenterAdapters;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentPrefillResponse;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentResponse;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
import com.rtb.manageyourmoneybackend.renters.mapper.RenterPaymentMapper;
import com.rtb.manageyourmoneybackend.renters.models.CalculationResult;
import com.rtb.manageyourmoneybackend.renters.repository.RenterPaymentRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterRepository;
import com.rtb.manageyourmoneybackend.renters.service.RenterPaymentService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RenterPaymentServiceImpl implements RenterPaymentService {

    private final RenterPaymentRepository paymentRepository;
    private final RenterRepository renterRepository;
    private final RenterPaymentMapper paymentMapper;
    private final FirestoreService firestoreService;
    private final HelperServiceImpl helperService;
    private final CacheEvictionService cacheEvictionService;

    @Override
    @Transactional
    public RenterPaymentResponse createPayment(Long userId, RenterPaymentRequest req) {

        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(req.getRenterId(), "renterId");

        Renter renter = getOrThrowRenter(userId, req.getRenterId());
        RenterPaymentPrefillResponse prefillData = getPrefillData(userId, req.getRenterId());
        BigDecimal previousDue = prefillData.getPreviousDueOrAdvance();

        // 1. Check for duplicates (prevent double-billing the same period)
        validateNoDuplicates(req.getRenterId(), req, null);

        // 2. Calculate all the math (Elec, Extras, Net Demand)
        CalculationResult math = calculateTotals(req, previousDue);

        // 3. Build and save entity
        RenterPayment payment = buildPaymentEntity(req, renter, math, previousDue);

        payment.setFirestoreKey(UUID.randomUUID().toString());

        renter.setModified(Instant.now());

        payment = paymentRepository.save(payment);
        renterRepository.save(renter);

        uploadToFirestore(payment, renter, userId, false);

        log.info("Payment created for renter {} by user {}", renter.getId(), userId);
        evictUserCaches(userId);
        return mapToResponseWithDue(payment);
    }

    @Override
    public RenterPaymentResponse generateBill(Long userId, RenterPaymentRequest req, String mode) {

        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(req.getRenterId(), "renterId");

        RenterPaymentPrefillResponse prefillData = getPrefillData(userId, req.getRenterId());

        // 1. Check for duplicates (prevent double-billing the same period)
        //validateNoDuplicates(req.getRenterId(), req, null);

        // 2. Calculate all the math (Elec, Extras, Net Demand)
        CalculationResult math = calculateTotals(req, prefillData.getPreviousDueOrAdvance());

        RenterPayment payment = buildPaymentEntity(req, getOrThrowRenter(userId, req.getRenterId()), math, prefillData.getPreviousDueOrAdvance());

        return mapToResponseWithDue(payment);
    }

    @Override
    @Transactional
    public RenterPaymentResponse updatePayment(Long userId, Long paymentId, RenterPaymentRequest req) {
        RenterPayment payment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found"));

        //Renter renter = getOrThrowRenter(userId, req.getRenterId());

        // 1. LIFO Check: Only allow editing the latest payment
        validateIsLatest(payment.getRenter().getId(), paymentId);

        // 2. Check for duplicates (excluding this payment ID)
        validateNoDuplicates(payment.getRenter().getId(), req, paymentId);

        // To update, we need the previous due. Since we can only edit the latest payment,
        // we calculate the due based on the payment right before it.
        BigDecimal previousDue = getPreviousDueBeforePayment(userId, paymentId);

        // 3. Recalculate math
        CalculationResult math = calculateTotals(req, previousDue);

        // 4. Update entity fields safely via MapStruct
        paymentMapper.updateEntityFromRequest(req, payment);

        // 5. Apply the recalculated fields
        payment.setPreviousDueOrAdvance(previousDue);
        payment.setNetDemand(math.netDemand());
        payment.setElecDiffReading(math.elecDiffReading());
        payment.setElecTotalBill(math.elecTotalBill());
        payment.setModified(Instant.now());

        payment.getRenter().setModified(Instant.now());

        payment = paymentRepository.save(payment);
        uploadToFirestore(payment, payment.getRenter(), userId, true);

        evictUserCaches(userId);
        return mapToResponseWithDue(payment);
    }

    @Override
    @Transactional
    public void deletePayment(Long userId, Long paymentId) {
        RenterPayment payment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found"));

        // LIFO Check: Only allow deleting the latest payment
        validateIsLatest(payment.getRenter().getId(), paymentId);

        deleteFromFirestore(payment.getFirestoreKey(), userId);
        paymentRepository.delete(payment);
        evictUserCaches(userId);
        log.info("Payment {} deleted by user {}", paymentId, userId);
    }

    @Override
    @Cacheable(cacheNames = CacheNameConstants.RENTER_PAYMENT_LIST, key = "#userId + ':' + #renterId")
    public List<RenterPaymentResponse> getPaymentsForRenter(Long userId, Long renterId) {
        return paymentRepository.findByRenterIdOrderByCreatedDesc(renterId).stream()
                .map(this::mapToResponseWithDue)
                .collect(Collectors.toList());
    }

    @Override
    @Cacheable(cacheNames = CacheNameConstants.RENTER_PAYMENT_ID, key = "#userId + ':' + #paymentId")
    public RenterPaymentResponse getPaymentById(Long userId, Long paymentId) {

        RenterPayment payment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found"));

        return mapToResponseWithDue(payment);
    }


    @Override
    public RenterPaymentPrefillResponse getPrefillData(Long userId, Long renterId) {

        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(renterId, "renterId");

        Optional<RenterPayment> lastPaymentOpt = paymentRepository.findTopByRenterIdOrderByCreatedDesc(renterId);

        if (lastPaymentOpt.isEmpty()) {
            return RenterPaymentPrefillResponse.builder()
                    .houseRent(BigDecimal.ZERO)
                    .electricityBillIncluded(false)
                    .previousDueOrAdvance(BigDecimal.ZERO)
                    .build();
        }

        RenterPayment last = lastPaymentOpt.get();
        BigDecimal previousDueOrAdvance = getDueOrAdvanceAmount(last);

        Integer nextForMonth = null, nextForYear = null, nextToMonth = null, nextToYear = null;
        Instant nextFromDate = null, nextToDate = null;

        if (last.getBillPeriodType() == BillPeriodType.BY_MONTH) {
            int tm = last.getToMonth() != null ? last.getToMonth() : 1;
            int ty = last.getToYear() != null ? last.getToYear() : LocalDate.now().getYear();

            if (tm == 12) {
                tm = 1;
                ty++;
            } else {
                tm++;
            }
            nextForMonth = tm;
            nextForYear = ty;
            nextToMonth = tm;
            nextToYear = ty;
        } else {
            // Determine the base date (the end date of the last bill, or today)
            LocalDate baseDate = last.getToDate() != null
                    ? LocalDate.ofInstant(last.getToDate(), ZoneId.systemDefault())
                    : LocalDate.now();

            // Move to the 1st day of the next month
            LocalDate nextStart = baseDate.withDayOfMonth(1).plusMonths(1);

            // Move to the last day of that next month
            LocalDate nextEnd = nextStart.withDayOfMonth(nextStart.lengthOfMonth());

            nextFromDate = nextStart.atStartOfDay(ZoneId.systemDefault()).toInstant();
            nextToDate = nextEnd.atStartOfDay(ZoneId.systemDefault()).toInstant();
        }

        return RenterPaymentPrefillResponse.builder()
                .previousDueOrAdvance(previousDueOrAdvance)
                .houseRent(last.getHouseRent())
                .parkingRent(last.getParkingRent())
                .electricityBillIncluded(last.isElectricityBillIncluded())
                .elecPreviousReading(last.getElecCurrentReading()) // carry forward current to previous
                .elecRate(last.getElecRate())
                .nextFromMonth(nextForMonth)
                .nextFromYear(nextForYear)
                .nextToMonth(nextToMonth)
                .nextToYear(nextToYear)
                .nextFromDate(nextFromDate)
                .nextToDate(nextToDate)
                .extras(last.getExtras())
                .build();
    }

    // ==================================================================================
    // HELPER METHODS (DRY Principle)
    // ==================================================================================

    private Renter getOrThrowRenter(Long userId, Long renterId) {

        return renterRepository.findByIdAndUserId(renterId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Renter not found"));
    }

    /**
     * Checks if a payment already exists for the requested billing period.
     */
    private void validateNoDuplicates(Long renterId, RenterPaymentRequest req, Long excludePaymentId) {
        Optional<RenterPayment> existing;

        if (req.getBillPeriodType() == BillPeriodType.BY_MONTH) {
            existing = paymentRepository.findDuplicateMonthPayment(
                    renterId, BillPeriodType.BY_MONTH,
                    req.getFromMonth(), req.getFromYear(),
                    req.getToMonth(), req.getToYear()
            );
        } else {
            existing = paymentRepository.findDuplicateDatePayment(
                    renterId, BillPeriodType.BY_DATE,
                    req.getFromDate(), req.getToDate()
            );
        }

        if (existing.isPresent() && !existing.get().getId().equals(excludePaymentId)) {
            throw new DuplicateResourceException("A payment for this billing period already exists. Please edit or delete the existing payment.");
        }
    }

    /**
     * Enforces LIFO: You can only modify/delete the most recent record.
     */
    private void validateIsLatest(Long renterId, Long paymentId) {
        Optional<RenterPayment> latestPayment = paymentRepository.findTopByRenterIdOrderByCreatedDesc(renterId);
        if (latestPayment.isPresent() && !latestPayment.get().getId().equals(paymentId)) {
            throw new IllegalArgumentException("You can only modify or delete the most recent payment. Please delete newer payments first.");
        }
    }

    /**
     * Extracted the math so both create and update can use it.
     */
    private CalculationResult calculateTotals(RenterPaymentRequest req, BigDecimal previousDueOrAdvance) {
        BigDecimal diffReading = BigDecimal.ZERO;
        BigDecimal totalElecBill = BigDecimal.ZERO;

        if (req.isElectricityBillIncluded() && req.getElecCurrentReading() != null && req.getElecPreviousReading() != null) {
            diffReading = req.getElecCurrentReading().subtract(req.getElecPreviousReading());
            if (req.getElecRate() != null) {
                totalElecBill = diffReading.multiply(req.getElecRate());
            }
        }

        BigDecimal extrasTotal = BigDecimal.ZERO;
        if (req.getExtras() != null) {
            extrasTotal = req.getExtras().stream()
                    .map(e -> BigDecimal.valueOf(e.getFieldAmount() != null ? e.getFieldAmount() : 0.0))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        // Pass the BigDecimal directly here
        BigDecimal netDemand = getNetDemand(req, extrasTotal, totalElecBill, previousDueOrAdvance);

        return new CalculationResult(diffReading, totalElecBill, netDemand);
    }

    private static BigDecimal getNetDemand(RenterPaymentRequest req, BigDecimal extrasTotal, BigDecimal totalElecBill, BigDecimal dueOrAdvanceAmount) {
        BigDecimal baseRent = req.getHouseRent() != null ? req.getHouseRent() : BigDecimal.ZERO;
        BigDecimal parking = req.getParkingRent() != null ? req.getParkingRent() : BigDecimal.ZERO;

        // 1. Calculate the current period's demand
        BigDecimal currentPeriodTotal = baseRent.add(parking).add(extrasTotal);

        if (req.getBillPeriodType() == BillPeriodType.BY_MONTH) {
            int months = CommonAppUtil.calculateMonthsBetween(
                    req.getFromMonth(), req.getFromYear(), req.getToMonth(), req.getToYear()
            );
            currentPeriodTotal = currentPeriodTotal.multiply(BigDecimal.valueOf(months));
        }

        // 2. Add electricity and apply the previous due/advance ONLY ONCE
        // Note: dueOrAdvanceAmount is positive for advance (subtract it), negative for due (subtracting a negative adds it)
        return currentPeriodTotal.add(totalElecBill).subtract(dueOrAdvanceAmount);
    }

    private BigDecimal getPreviousDueBeforePayment(Long userId, Long paymentId) {
        // 1. Fetch the payment being edited
        RenterPayment currentPayment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found"));

        // 2. Query the database for the single most recent payment before this one
        List<RenterPayment> previousList = paymentRepository.findPaymentsBeforeDate(
                currentPayment.getRenter().getId(),
                currentPayment.getCreated(),
                PageRequest.of(0, 1) // Page 0, size 1
        );

        // 3. If a previous payment exists, return its closing balance. Otherwise, return 0.
        if (!previousList.isEmpty()) {
            return getDueOrAdvanceAmount(previousList.getFirst());
        }

        return BigDecimal.ZERO;
    }

    private void uploadToFirestore(RenterPayment payment, Renter renter, Long userId, boolean update) {

        try {
            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }
            firestoreService.save(
                    RenterAdapters.renterPaymentToRenterPaymentItem(
                            renter.getFirestoreKey(), payment, uid
                    ),
                    update
            );

            // update due or advance for renter
            firestoreService.save(
                    RenterAdapters.renterToRenterItem(renter,
                            renter.getProperty(),
                            getDueOrAdvanceAmount(payment).doubleValue(),
                            uid
                    ),
                    true
            );

        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to upload to firestore", e);
            payment.setSynced(false);
            paymentRepository.save(payment);
        }
    }

    private void deleteFromFirestore(String key, Long userId) {

        // save to firestore
        try {
            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }

            firestoreService.delete(RenterPaymentItem.class, key);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete item from firestore", e);
        }
    }

    /**
     * Builds the entity from the request and calculated math (used in createPayment).
     */
    private RenterPayment buildPaymentEntity(RenterPaymentRequest req, Renter renter, CalculationResult math, BigDecimal previousDue) {

        Integer billYear = CommonAppUtil.getYearUtc(Instant.now());

        if (req.getBillYear() != null) {
            billYear = req.getBillYear();
        }

        if (req.getBillPeriodType().equals(BillPeriodType.BY_MONTH)) {
            billYear = req.getFromYear();
        } else if (req.getBillPeriodType().equals(BillPeriodType.BY_DATE)) {
            billYear = CommonAppUtil.getYearUtc(req.getFromDate());
        }

        return RenterPayment.builder()
                .user(renter.getUser())
                .renter(renter)
                .firestoreKey(UUID.randomUUID().toString())
                .amountPaid(req.getAmountPaid())
                .netDemand(math.netDemand())
                .houseRent(req.getHouseRent() != null ? req.getHouseRent() : BigDecimal.ZERO)
                .parkingRent(req.getParkingRent() != null ? req.getParkingRent() : BigDecimal.ZERO)
                .currencySymbol(req.getCurrencySymbol())
                .note(req.getNote())
                .previousDueOrAdvance(previousDue)
                .extras(req.getExtras())
                .electricityBillIncluded(req.isElectricityBillIncluded())
                .elecPreviousReading(req.getElecPreviousReading())
                .elecCurrentReading(req.getElecCurrentReading())
                .elecDiffReading(math.elecDiffReading())
                .elecRate(req.getElecRate())
                .elecTotalBill(math.elecTotalBill())
                .billPeriodType(req.getBillPeriodType())
                .fromMonth(req.getFromMonth())
                .fromYear(req.getFromYear())
                .toMonth(req.getToMonth())
                .toYear(req.getToYear())
                .numberOfMonths(CommonAppUtil.calculateMonthsBetween(req.getFromMonth(), req.getFromYear(), req.getToMonth(), req.getToYear()))
                .fromDate(req.getFromDate())
                .toDate(req.getToDate())
                .numberOfDays(CommonAppUtil.calculateDays(req.getFromDate(), req.getToDate()))
                .billYear(billYear)
                .created(Instant.now())
                .modified(Instant.now())
                .build();
    }

    /**
     * Helper to map and append the Due/Advance calculation
     */
    private RenterPaymentResponse mapToResponseWithDue(RenterPayment payment) {
        RenterPaymentResponse res = paymentMapper.toResponse(payment);
        res.setCurrentDueOrAdvance(getDueOrAdvanceAmount(payment));
        res.setExtras(payment.getExtras());
        return res;
    }

    private BigDecimal getDueOrAdvanceAmount(RenterPayment payment) {
        return payment.getAmountPaid().subtract(payment.getNetDemand());
    }

    private void evictUserCaches(Long userId) {
        try {
            cacheEvictionService.evictByUser(userId,
                    CacheNameConstants.RENTERS_LIST,
                    CacheNameConstants.RENTERS_BY_ID,
                    CacheNameConstants.PROPERTIES_LIST,
                    CacheNameConstants.PROPERTIES_BY_ID,
                    CacheNameConstants.RENTER_PAYMENT_LIST,
                    CacheNameConstants.RENTER_PAYMENT_ID
            );
        } catch (Exception ex) {
            log.warn("Cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
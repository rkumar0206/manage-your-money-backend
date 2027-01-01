package com.rtb.manageyourmoneybackend.recurring.service;

import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBill;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.entity.Reminder;
import com.rtb.manageyourmoneybackend.recurring.enums.AmountType;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderChannel;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderRefType;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderType;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillOccurrenceRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.ReminderRepository;
import com.rtb.manageyourmoneybackend.recurring.util.RecurrenceCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Pure generation logic shared by the bill service (create/update/resume),
 * occurrence service (reopen/adjust reminder recreation) and the daily scheduler.
 * Idempotent: existing due dates for the bill are skipped via unique lookup.
 *
 * <p>No {@code @Transactional} here — the caller owns the transaction.</p>
 */
@Component
@RequiredArgsConstructor
public class RecurringOccurrenceGenerator {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");

    private final RecurringBillOccurrenceRepository occurrenceRepository;
    private final ReminderRepository reminderRepository;

    /**
     * Materializes upcoming PENDING occurrences + reminders for an ACTIVE bill
     * using the horizon policy from {@link RecurrenceCalculator#generateUpcoming}.
     * Existing (bill_id, due_date) rows are skipped; no backfill of past cycles.
     */
    public void generateForBill(RecurringBill bill, LocalDate today, Instant now) {
        if (bill.getStatus() != BillStatus.ACTIVE) {
            return;
        }

        List<LocalDate> dates = RecurrenceCalculator.generateUpcoming(
                bill.getStartDate(),
                bill.getEndDate(),
                bill.getFrequency(),
                bill.getIntervalCount(),
                today
        );
        if (dates.isEmpty()) {
            return;
        }

        LocalDate min = dates.getFirst();
        LocalDate max = dates.getLast();
        Set<LocalDate> existing = new HashSet<>(
                occurrenceRepository.findExistingDueDates(bill.getId(), min, max));

        List<LocalDate> toCreate = dates.stream()
                .filter(d -> !existing.contains(d))
                .toList();
        if (toCreate.isEmpty()) {
            return;
        }

        List<RecurringBillOccurrence> occurrences = new ArrayList<>(toCreate.size());
        for (LocalDate dueDate : toCreate) {
            RecurringBillOccurrence occ = new RecurringBillOccurrence();
            occ.setBill(bill);
            occ.setUser(bill.getUser());
            occ.setDueDate(dueDate);
            occ.setExpectedAmount(
                    bill.getAmountType() == AmountType.FIXED ? bill.getAmount() : null);
            occ.setStatus(OccurrenceStatus.PENDING);
            occ.setKey(UUID.randomUUID().toString());
            occ.setCreated(now);
            occ.setModified(now);
            occurrences.add(occ);
        }
        occurrenceRepository.saveAll(occurrences);

        List<Reminder> reminders = new ArrayList<>(occurrences.size());
        for (RecurringBillOccurrence occ : occurrences) {
            reminders.add(buildReminder(bill, occ, now));
        }
        reminderRepository.saveAll(reminders);
    }

    /**
     * Builds a PENDING IN_APP reminder for the occurrence. If the computed
     * {@code remindAt} is already in the past, it is clamped to {@code now}
     * (immediately active).
     */
    public Reminder buildReminder(RecurringBill bill, RecurringBillOccurrence occ, Instant now) {
        Instant remindAt = occ.getDueDate()
                .minusDays(bill.getReminderDaysBefore())
                .atStartOfDay(APP_ZONE)
                .toInstant();
        if (remindAt.isBefore(now)) {
            remindAt = now;
        }

        String message;
        if (occ.getExpectedAmount() != null) {
            message = bill.getCurrency()
                    + occ.getExpectedAmount().stripTrailingZeros().toPlainString()
                    + " due on " + occ.getDueDate();
        } else {
            message = "Payment due on " + occ.getDueDate();
        }

        Reminder reminder = new Reminder();
        reminder.setUser(bill.getUser());
        reminder.setType(ReminderType.BILL_DUE);
        reminder.setRefType(ReminderRefType.RECURRING_OCCURRENCE);
        reminder.setRefId(occ.getId());
        reminder.setTitle(bill.getName());
        reminder.setMessage(message);
        reminder.setRemindAt(remindAt);
        reminder.setStatus(ReminderStatus.PENDING);
        reminder.setChannel(ReminderChannel.IN_APP);
        reminder.setKey(UUID.randomUUID().toString());
        reminder.setCreated(now);
        reminder.setModified(now);
        return reminder;
    }
}
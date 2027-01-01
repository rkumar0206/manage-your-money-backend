package com.rtb.manageyourmoneybackend.recurring.service;

import com.rtb.manageyourmoneybackend.recurring.dto.ActiveRemindersResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCountResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCreateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderSnoozeRequest;

/**
 * In-app reminders. For recurring bills, reminders are created and completed by
 * the recurring-bill / occurrence flows; this service exposes the active feed,
 * badge count, and user actions (dismiss, snooze). Custom reminders are also
 * supported (type CUSTOM, refType NONE).
 */
public interface ReminderService {

    /**
     * Active reminders for the badge/feed: PENDING reminders whose remindAt has
     * passed and whose referenced occurrence is still open (PENDING/OVERDUE).
     * Stale reminders (occurrence paid/skipped/deleted) are lazily marked DONE
     * and excluded. Custom reminders are always included when due.
     */
    ActiveRemindersResponseDTO getActive(Long userId);

    /** Fast badge count: PENDING reminders with remindAt <= now. */
    ReminderCountResponseDTO getActiveCount(Long userId);

    /**
     * Marks a PENDING/DISMISSED reminder as DISMISSED (no more nag for that cycle).
     * Idempotent when already dismissed; conflict when DONE/CANCELLED.
     */
    ReminderResponseDTO dismiss(Long userId, Long id);

    /**
     * Snoozes a PENDING/DISMISSED reminder: sets it back to PENDING and moves
     * remindAt to now + days.
     */
    ReminderResponseDTO snooze(Long userId, Long id, ReminderSnoozeRequest req);

    /** Creates a custom (non-bill) reminder. */
    ReminderResponseDTO createCustom(Long userId, ReminderCreateRequest req);

    /** Deletes a custom reminder; rejects non-custom reminders. */
    void deleteCustom(Long userId, Long id);

    /** Future PENDING custom reminders (remindAt > now), ordered by remindAt asc. */
    ActiveRemindersResponseDTO getScheduled(Long userId);
}
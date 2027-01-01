package com.rtb.manageyourmoneybackend.recurring.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.exception.BadRequestException;
import com.rtb.manageyourmoneybackend.common.exception.DuplicateResourceException;
import com.rtb.manageyourmoneybackend.common.exception.ResourceNotFoundException;
import com.rtb.manageyourmoneybackend.recurring.dto.ActiveRemindersResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCountResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCreateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderOccurrenceDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderSnoozeRequest;
import com.rtb.manageyourmoneybackend.recurring.entity.RecurringBillOccurrence;
import com.rtb.manageyourmoneybackend.recurring.entity.Reminder;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderChannel;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderRefType;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.ReminderType;
import com.rtb.manageyourmoneybackend.recurring.repository.RecurringBillOccurrenceRepository;
import com.rtb.manageyourmoneybackend.recurring.repository.ReminderRepository;
import com.rtb.manageyourmoneybackend.recurring.service.ReminderService;
import com.rtb.manageyourmoneybackend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.rtb.manageyourmoneybackend.common.util.CommonAppUtil.validateIdField;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReminderServiceImpl implements ReminderService {

    private static final List<ReminderStatus> ACTIVE_STATUSES =
            List.of(ReminderStatus.PENDING, ReminderStatus.DISMISSED);

    private final ReminderRepository reminderRepository;
    private final RecurringBillOccurrenceRepository occurrenceRepository;
    private final UserRepository userRepository;
    private final CacheEvictionService cacheEvictionService;

    private static final String[] REMINDER_USER_CACHES = {
            CacheNameConstants.REMINDER_ACTIVE,
            CacheNameConstants.REMINDER_COUNT,
            CacheNameConstants.REMINDER_SCHEDULED
    };

    // =========================================================================
    // Active feed / count
    // =========================================================================

    @Override
    @Transactional
    @Cacheable(cacheNames = CacheNameConstants.REMINDER_ACTIVE, key = "#userId + ':active'")
    public ActiveRemindersResponseDTO getActive(Long userId) {
        validateIdField(userId, "userId");
        Instant now = Instant.now();

        List<Reminder> active = reminderRepository.findActive(userId, ReminderStatus.PENDING, now);

        Set<Long> occIds = active.stream()
                .filter(r -> r.getRefType() == ReminderRefType.RECURRING_OCCURRENCE
                        && r.getRefId() != null)
                .map(Reminder::getRefId)
                .collect(Collectors.toSet());

        Map<Long, RecurringBillOccurrence> occById = occIds.isEmpty()
                ? Map.of()
                : occurrenceRepository.findAllByIdInWithBill(occIds).stream()
                .collect(Collectors.toMap(RecurringBillOccurrence::getId, Function.identity()));

        List<Reminder> visible = new ArrayList<>();
        Set<Long> staleRefIds = new HashSet<>();

        for (Reminder r : active) {
            if (r.getRefType() != ReminderRefType.RECURRING_OCCURRENCE || r.getRefId() == null) {
                // Custom (or future non-occurrence) reminders are always visible.
                visible.add(r);
                continue;
            }
            RecurringBillOccurrence occ = occById.get(r.getRefId());
            if (occ == null
                    || (occ.getStatus() != OccurrenceStatus.PENDING
                    && occ.getStatus() != OccurrenceStatus.OVERDUE)) {
                staleRefIds.add(r.getRefId());
                continue;
            }
            visible.add(r);
        }

        if (!staleRefIds.isEmpty()) {
            reminderRepository.updateStatusByRefIds(
                    ReminderRefType.RECURRING_OCCURRENCE,
                    staleRefIds,
                    ACTIVE_STATUSES,
                    ReminderStatus.DONE,
                    now
            );
        }

        List<ReminderResponseDTO> dtos = visible.stream()
                .map(r -> toResponse(r, r.getRefId() == null ? null : occById.get(r.getRefId())))
                .toList();

        return new ActiveRemindersResponseDTO(dtos);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.REMINDER_COUNT, key = "#userId + ':count'")
    public ReminderCountResponseDTO getActiveCount(Long userId) {
        validateIdField(userId, "userId");

        long count = reminderRepository.countByUser_IdAndStatusAndRemindAtLessThanEqual(
                userId, ReminderStatus.PENDING, Instant.now());

        return new ReminderCountResponseDTO(count);
    }

    // =========================================================================
    // Dismiss / snooze
    // =========================================================================

    @Override
    @Transactional
    public ReminderResponseDTO dismiss(Long userId, Long id) {
        validateIdField(userId, "userId");
        validateIdField(id, "id");

        Reminder reminder = loadOwned(userId, id);

        if (reminder.getStatus() == ReminderStatus.DONE
                || reminder.getStatus() == ReminderStatus.CANCELLED) {
            throw new DuplicateResourceException(
                    "Reminder is already " + reminder.getStatus().name().toLowerCase());
        }

        if (reminder.getStatus() != ReminderStatus.DISMISSED) {
            reminder.setStatus(ReminderStatus.DISMISSED);
            reminder.setModified(Instant.now());
            reminderRepository.save(reminder);
        }

        evictUserCaches(userId);
        return toResponse(reminder, loadOccurrenceIfAny(reminder));
    }

    @Override
    @Transactional
    public ReminderResponseDTO snooze(Long userId, Long id, ReminderSnoozeRequest req) {
        validateIdField(userId, "userId");
        validateIdField(id, "id");

        Reminder reminder = loadOwned(userId, id);

        if (reminder.getStatus() == ReminderStatus.DONE
                || reminder.getStatus() == ReminderStatus.CANCELLED) {
            throw new DuplicateResourceException(
                    "Reminder is already " + reminder.getStatus().name().toLowerCase());
        }

        Instant now = Instant.now();
        reminder.setStatus(ReminderStatus.PENDING);
        reminder.setRemindAt(now.plus(req.getDays(), ChronoUnit.DAYS));
        reminder.setModified(now);
        reminderRepository.save(reminder);

        evictUserCaches(userId);
        return toResponse(reminder, loadOccurrenceIfAny(reminder));
    }

    // =========================================================================
    // Custom reminders
    // =========================================================================

    @Override
    @Transactional
    public ReminderResponseDTO createCustom(Long userId, ReminderCreateRequest req) {
        validateIdField(userId, "userId");

        Instant now = Instant.now();

        Reminder reminder = new Reminder();
        reminder.setUser(userRepository.getReferenceById(userId));
        reminder.setType(ReminderType.CUSTOM);
        reminder.setRefType(ReminderRefType.NONE);
        reminder.setRefId(null);
        reminder.setTitle(req.getTitle().trim());
        reminder.setMessage(trimToNull(req.getMessage()));
        reminder.setRemindAt(req.getRemindAt());
        reminder.setStatus(ReminderStatus.PENDING);
        reminder.setChannel(ReminderChannel.IN_APP);
        reminder.setKey(UUID.randomUUID().toString());
        reminder.setCreated(now);
        reminder.setModified(now);

        Reminder saved = reminderRepository.save(reminder);
        evictUserCaches(userId);
        return toResponse(saved, null);
    }

    @Override
    @Transactional
    public void deleteCustom(Long userId, Long id) {
        validateIdField(userId, "userId");
        validateIdField(id, "id");

        Reminder reminder = loadOwned(userId, id);

        if (reminder.getType() != ReminderType.CUSTOM) {
            throw new BadRequestException("Only custom reminders can be deleted");
        }

        reminderRepository.delete(reminder);
        evictUserCaches(userId);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.REMINDER_SCHEDULED, key = "#userId + ':scheduled'")
    public ActiveRemindersResponseDTO getScheduled(Long userId) {
        validateIdField(userId, "userId");

        List<Reminder> scheduled = reminderRepository.findScheduledByType(
                userId, ReminderType.CUSTOM, ReminderStatus.PENDING, Instant.now());

        List<ReminderResponseDTO> dtos = scheduled.stream()
                .map(r -> toResponse(r, null))
                .toList();

        return new ActiveRemindersResponseDTO(dtos);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private Reminder loadOwned(Long userId, Long id) {
        return reminderRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));
    }

    private RecurringBillOccurrence loadOccurrenceIfAny(Reminder reminder) {
        if (reminder.getRefType() != ReminderRefType.RECURRING_OCCURRENCE
                || reminder.getRefId() == null) {
            return null;
        }
        return occurrenceRepository
                .findByIdAndUser_Id(reminder.getRefId(), reminder.getUser().getId())
                .orElse(null);
    }

    private ReminderResponseDTO toResponse(Reminder r, RecurringBillOccurrence occ) {
        ReminderOccurrenceDTO occurrenceDto = null;
        if (occ != null) {
            occurrenceDto = ReminderOccurrenceDTO.builder()
                    .id(occ.getId())
                    .billId(occ.getBill().getId())
                    .billName(occ.getBill().getName())
                    .dueDate(occ.getDueDate())
                    .expectedAmount(occ.getExpectedAmount())
                    .status(occ.getStatus())
                    .build();
        }

        return ReminderResponseDTO.builder()
                .id(r.getId())
                .type(r.getType())
                .refType(r.getRefType())
                .refId(r.getRefId())
                .title(r.getTitle())
                .message(r.getMessage())
                .remindAt(r.getRemindAt())
                .status(r.getStatus())
                .channel(r.getChannel())
                .occurrence(occurrenceDto)
                .created(r.getCreated())
                .modified(r.getModified())
                .build();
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
            cacheEvictionService.evictByUser(userId, REMINDER_USER_CACHES);
        } catch (Exception ex) {
            log.warn("Reminder cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
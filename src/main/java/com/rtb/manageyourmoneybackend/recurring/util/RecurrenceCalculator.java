package com.rtb.manageyourmoneybackend.recurring.util;

import com.rtb.manageyourmoneybackend.recurring.enums.RecurrenceFrequency;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure, stateless recurrence math. Every occurrence date is derived from the
 * schedule anchor ({@code startDate}) — never by adding to the previous
 * occurrence — so month-end clamping does not drift:
 *
 * <pre>
 * start = 31 Jan, MONTHLY, interval = 1
 * n = 0 -> 31 Jan
 * n = 1 -> 28 Feb (clamped, non-leap year)
 * n = 2 -> 31 Mar (anchor day restored)
 * n = 3 -> 30 Apr
 * </pre>
 *
 * Handles leap-day anchors for YEARLY (29 Feb -> 28 Feb in non-leap years,
 * back to 29 Feb in the next leap year).
 */
public final class RecurrenceCalculator {

    /** Default generation horizon (days ahead of "today") used by the scheduler. */
    public static final int DEFAULT_HORIZON_DAYS = 90;

    private RecurrenceCalculator() {
        // static utility
    }

    /**
     * Date of the n-th occurrence (0-based) for a schedule anchored at {@code start}.
     *
     * @param n occurrence index, {@code >= 0}; {@code n = 0} is the first occurrence
     */
    public static LocalDate nth(LocalDate start, RecurrenceFrequency frequency, int interval, long n) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(frequency, "frequency");
        if (interval <= 0) {
            throw new IllegalArgumentException("interval must be > 0");
        }
        if (n < 0) {
            throw new IllegalArgumentException("n must be >= 0");
        }

        long amount = n * interval;
        return switch (frequency) {
            case DAILY -> start.plusDays(amount);
            case WEEKLY -> start.plusWeeks(amount);
            case MONTHLY -> start.plusMonths(amount);
            case YEARLY -> start.plusYears(amount);
        };
    }

    /**
     * Smallest index {@code n >= 0} whose occurrence date is on or after {@code target}.
     * Returns {@code 0} when {@code target} is on or before {@code start}.
     */
    public static long firstIndexOnOrAfter(
            LocalDate start,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate target
    ) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(frequency, "frequency");
        Objects.requireNonNull(target, "target");
        if (interval <= 0) {
            throw new IllegalArgumentException("interval must be > 0");
        }
        if (!target.isAfter(start)) {
            return 0L;
        }

        // Estimate from the whole units between start and target, then correct.
        // Clamping (e.g. 31 Jan + 1 month = 28 Feb) can make the estimate off by one
        // or a little more, which the small adjustment loops below fix.
        long estimate = switch (frequency) {
            case DAILY -> ceilDiv(ChronoUnit.DAYS.between(start, target), interval);
            case WEEKLY -> ceilDiv(ChronoUnit.DAYS.between(start, target), 7L * interval);
            case MONTHLY -> ceilDiv(ChronoUnit.MONTHS.between(start, target), interval);
            case YEARLY -> ceilDiv(ChronoUnit.YEARS.between(start, target), interval);
        };

        long n = Math.max(0L, estimate);

        // Walk down while the previous occurrence is still on/after the target.
        while (n > 0 && !nth(start, frequency, interval, n - 1).isBefore(target)) {
            n--;
        }
        // Walk up while the current occurrence is still before the target.
        while (nth(start, frequency, interval, n).isBefore(target)) {
            n++;
        }
        return n;
    }

    /**
     * First scheduled date on or after {@code target} (never before {@code start}).
     * Ignores {@code endDate}; callers that care about the end boundary should use
     * {@link #nextDate(LocalDate, LocalDate, RecurrenceFrequency, int, LocalDate)}.
     */
    public static LocalDate firstOnOrAfter(
            LocalDate start,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate target
    ) {
        return nth(start, frequency, interval, firstIndexOnOrAfter(start, frequency, interval, target));
    }

    /**
     * All scheduled dates in the inclusive window [{@code from}, {@code to}],
     * respecting {@code start} and the nullable {@code endDate}.
     * Returned list is immutable and in ascending order.
     */
    public static List<LocalDate> generateDates(
            LocalDate start,
            LocalDate endDate,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate from,
            LocalDate to
    ) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(frequency, "frequency");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (interval <= 0) {
            throw new IllegalArgumentException("interval must be > 0");
        }
        if (to.isBefore(from)) {
            return List.of();
        }

        // Cap the upper bound by endDate (if any).
        LocalDate effectiveTo = (endDate != null && to.isAfter(endDate)) ? endDate : to;
        if (effectiveTo.isBefore(from)) {
            return List.of();
        }

        // Never generate before the anchor.
        LocalDate effectiveFrom = from.isBefore(start) ? start : from;
        if (effectiveFrom.isAfter(effectiveTo)) {
            return List.of();
        }

        long n = firstIndexOnOrAfter(start, frequency, interval, effectiveFrom);
        List<LocalDate> dates = new ArrayList<>();
        while (true) {
            LocalDate date = nth(start, frequency, interval, n);
            if (date.isAfter(effectiveTo)) {
                break;
            }
            dates.add(date);
            n++;
        }
        return Collections.unmodifiableList(dates);
    }

    /**
     * Scheduler-facing generation for one bill:
     * <ul>
     *   <li>occurrences with {@code dueDate >= today} up to {@code today + horizonDays}</li>
     *   <li>if that window is empty, the next scheduled occurrence on/after today is
     *       returned anyway (so long cycles like YEARLY always have the upcoming
     *       occurrence materialized even when it falls beyond the horizon)</li>
     *   <li>never anything before {@code start} or after {@code endDate}</li>
     * </ul>
     */
    public static List<LocalDate> generateUpcoming(
            LocalDate start,
            LocalDate endDate,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate today,
            int horizonDays
    ) {
        Objects.requireNonNull(today, "today");
        if (horizonDays < 0) {
            throw new IllegalArgumentException("horizonDays must be >= 0");
        }
        if (endDate != null && endDate.isBefore(today)) {
            return List.of();
        }

        LocalDate horizonEnd = today.plusDays(horizonDays);
        List<LocalDate> dates = generateDates(start, endDate, frequency, interval, today, horizonEnd);
        if (!dates.isEmpty()) {
            return dates;
        }

        // Fallback: next occurrence even if beyond the horizon.
        LocalDate next = firstOnOrAfter(start, frequency, interval, today);
        if (endDate != null && next.isAfter(endDate)) {
            return List.of();
        }
        return List.of(next);
    }

    /** Overload using {@link #DEFAULT_HORIZON_DAYS}. */
    public static List<LocalDate> generateUpcoming(
            LocalDate start,
            LocalDate endDate,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate today
    ) {
        return generateUpcoming(start, endDate, frequency, interval, today, DEFAULT_HORIZON_DAYS);
    }

    /**
     * Next scheduled date on or after {@code from}, or empty if the schedule has
     * already ended by then.
     */
    public static Optional<LocalDate> nextDate(
            LocalDate start,
            LocalDate endDate,
            RecurrenceFrequency frequency,
            int interval,
            LocalDate from
    ) {
        LocalDate next = firstOnOrAfter(start, frequency, interval, from);
        if (endDate != null && next.isAfter(endDate)) {
            return Optional.empty();
        }
        return Optional.of(next);
    }

    private static long ceilDiv(long numerator, long denominator) {
        if (numerator <= 0) {
            return 0L;
        }
        return (numerator + denominator - 1) / denominator;
    }
}
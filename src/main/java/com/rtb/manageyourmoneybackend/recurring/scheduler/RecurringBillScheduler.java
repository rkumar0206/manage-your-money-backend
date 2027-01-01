package com.rtb.manageyourmoneybackend.recurring.scheduler;

import com.rtb.manageyourmoneybackend.recurring.service.RecurringDailyJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily trigger for the recurring-bills job. Thin wrapper — all logic lives
 * in {@link RecurringDailyJobService}.
 *
 * <p>Configurable via:</p>
 * <pre>
 * app:
 *   recurring-bills:
 *     scheduler:
 *       enabled: true            # set false to disable
 *       cron: "0 5 0 * * *"      # 00:05 daily
 *       zone: "Asia/Kolkata"
 * </pre>
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(
        name = "app.recurring-bills.scheduler.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class RecurringBillScheduler {

    private final RecurringDailyJobService dailyJobService;

    @Scheduled(
            cron = "${app.recurring-bills.scheduler.cron:0 5 0 * * *}",
            zone = "${app.recurring-bills.scheduler.zone:Asia/Kolkata}"
    )
    public void runDaily() {
        log.info("Recurring bills daily job starting");
        try {
            dailyJobService.runDaily();
        } catch (Exception e) {
            log.error("Recurring bills daily job failed", e);
        }
    }
}
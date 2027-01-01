package com.rtb.manageyourmoneybackend.recurring.controller;

import com.rtb.manageyourmoneybackend.recurring.service.RecurringDailyJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dev/recurring-bills")
@RequiredArgsConstructor
@Profile("!prod")
public class DevRecurringController {

    private final RecurringDailyJobService dailyJobService;

    @PostMapping("/run-daily")
    public ResponseEntity<Map<String, String>> runDaily() {
        dailyJobService.runDaily();
        return ResponseEntity.ok(Map.of("result", "ok"));
    }
}
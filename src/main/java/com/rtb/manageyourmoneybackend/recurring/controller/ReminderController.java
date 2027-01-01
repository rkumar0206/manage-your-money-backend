package com.rtb.manageyourmoneybackend.recurring.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.recurring.dto.ActiveRemindersResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCountResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderCreateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.ReminderSnoozeRequest;
import com.rtb.manageyourmoneybackend.recurring.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reminders")
@RequiredArgsConstructor
@Tag(name = "Reminders", description = "In-app reminders (bill due alerts + custom reminders)")
public class ReminderController {

    private final ReminderService reminderService;

    @GetMapping("/active")
    @Operation(summary = "List active reminders for the current user",
            description = "PENDING reminders whose remindAt has passed and whose referenced "
                    + "occurrence is still open (PENDING/OVERDUE). Stale reminders are lazily "
                    + "marked DONE and excluded. Custom reminders are always included when due.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active reminders retrieved successfully",
                    content = @Content(schema = @Schema(implementation = ActiveRemindersResponseDTO.class)))
    })
    public ResponseEntity<ActiveRemindersResponseDTO> getActive(@CurrentUserId Long userId) {
        return ResponseEntity.ok(reminderService.getActive(userId));
    }

    @GetMapping("/active/count")
    @Operation(summary = "Badge count of active reminders for the current user",
            description = "Fast count: PENDING reminders with remindAt <= now. Intended for a "
                    + "navigation badge; the full list from /active does the stale filtering.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Count retrieved successfully",
                    content = @Content(schema = @Schema(implementation = ReminderCountResponseDTO.class)))
    })
    public ResponseEntity<ReminderCountResponseDTO> getActiveCount(@CurrentUserId Long userId) {
        return ResponseEntity.ok(reminderService.getActiveCount(userId));
    }

    @PostMapping("/{id}/dismiss")
    @Operation(summary = "Dismiss a reminder",
            description = "Marks a PENDING or DISMISSED reminder as DISMISSED (no more nag for "
                    + "that cycle). Idempotent when already dismissed. DONE/CANCELLED reminders "
                    + "return 409.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reminder dismissed",
                    content = @Content(schema = @Schema(implementation = ReminderResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Reminder not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Reminder is already DONE or CANCELLED", content = @Content)
    })
    public ResponseEntity<ReminderResponseDTO> dismiss(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the reminder", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(reminderService.dismiss(userId, id));
    }

    @PostMapping("/{id}/snooze")
    @Operation(summary = "Snooze a reminder",
            description = "Reactivates a PENDING/DISMISSED reminder and moves remindAt to "
                    + "now + `days`. DONE/CANCELLED reminders return 409.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reminder snoozed",
                    content = @Content(schema = @Schema(implementation = ReminderResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content),
            @ApiResponse(responseCode = "404", description = "Reminder not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Reminder is already DONE or CANCELLED", content = @Content)
    })
    public ResponseEntity<ReminderResponseDTO> snooze(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the reminder", required = true) @PathVariable Long id,
            @Valid @RequestBody ReminderSnoozeRequest request) {
        return ResponseEntity.ok(reminderService.snooze(userId, id, request));
    }

    @GetMapping("/scheduled")
    @Operation(summary = "List scheduled (future) custom reminders",
            description = "PENDING CUSTOM reminders with remindAt in the future, ordered by remindAt asc.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Scheduled reminders retrieved successfully",
                    content = @Content(schema = @Schema(implementation = ActiveRemindersResponseDTO.class)))
    })
    public ResponseEntity<ActiveRemindersResponseDTO> getScheduled(@CurrentUserId Long userId) {
        return ResponseEntity.ok(reminderService.getScheduled(userId));
    }

    @PostMapping
    @Operation(summary = "Create a custom reminder",
            description = "Creates a standalone reminder not tied to a recurring bill "
                    + "(type CUSTOM, refType NONE). An already-due remindAt appears in /active immediately.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Custom reminder created",
                    content = @Content(schema = @Schema(implementation = ReminderResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content)
    })
    public ResponseEntity<ReminderResponseDTO> createCustom(
            @CurrentUserId Long userId,
            @Valid @RequestBody ReminderCreateRequest request) {
        ReminderResponseDTO response = reminderService.createCustom(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a custom reminder",
            description = "Deletes a CUSTOM reminder. Non-custom reminders (bill-due) cannot be "
                    + "deleted here; they are completed by the pay/skip/archive flows.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Custom reminder deleted successfully", content = @Content),
            @ApiResponse(responseCode = "400", description = "Reminder is not a custom reminder", content = @Content),
            @ApiResponse(responseCode = "404", description = "Reminder not found", content = @Content)
    })
    public ResponseEntity<Void> deleteCustom(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the reminder", required = true) @PathVariable Long id) {
        reminderService.deleteCustom(userId, id);
        return ResponseEntity.noContent().build();
    }
}
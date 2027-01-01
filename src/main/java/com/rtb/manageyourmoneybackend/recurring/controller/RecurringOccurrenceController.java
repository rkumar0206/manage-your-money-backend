package com.rtb.manageyourmoneybackend.recurring.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceAdjustRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.OccurrenceResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.PayOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.SkipOccurrenceRequest;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringOccurrenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/recurring-bills/occurrences")
@RequiredArgsConstructor
@Tag(name = "Recurring Bill Occurrences",
        description = "Concrete due instances of recurring bills: pay, skip, reopen, adjust")
public class RecurringOccurrenceController {

    private final RecurringOccurrenceService recurringOccurrenceService;

    // =========================================================================
    // Search / get
    // =========================================================================

    @GetMapping
    @Operation(summary = "Search occurrences, paginated",
            description = "Paginated occurrences for the current user with optional filters. "
                    + "Null parameters mean no filter. `from`/`to` are inclusive and use ISO dates "
                    + "(yyyy-MM-dd), matched against the occurrence's dueDate.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of occurrences retrieved successfully")
    })
    public ResponseEntity<Page<OccurrenceResponseDTO>> search(
            @CurrentUserId Long userId,
            @Parameter(description = "Filter by bill id")
            @RequestParam(required = false) Long billId,
            @Parameter(description = "Filter by occurrence status (PENDING, OVERDUE, PAID, SKIPPED)")
            @RequestParam(required = false) OccurrenceStatus status,
            @Parameter(description = "Inclusive lower bound on dueDate (ISO yyyy-MM-dd)")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Inclusive upper bound on dueDate (ISO yyyy-MM-dd)")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Pageable pageable) {
        return ResponseEntity.ok(
                recurringOccurrenceService
                        .search(userId, billId, status, from, to, pageable)
                        .toPage());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an occurrence by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Occurrence found",
                    content = @Content(schema = @Schema(implementation = OccurrenceResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Occurrence not found", content = @Content)
    })
    public ResponseEntity<OccurrenceResponseDTO> getById(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the occurrence", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(recurringOccurrenceService.getById(userId, id));
    }

    // =========================================================================
    // Actions
    // =========================================================================

    @PostMapping("/{id}/pay")
    @Operation(summary = "Mark an occurrence as paid",
            description = "Creates a regular expense in the bill's category (picked up by "
                    + "ExpenseService.create, so Firestore upload + cache eviction apply), links "
                    + "it on the occurrence, marks the occurrence PAID and its reminders DONE. "
                    + "Request body is optional; when present it may override amount, paidAt, "
                    + "paymentMethods, spentOn, or add a note. `amount` is required when the "
                    + "occurrence has no expected amount (variable-amount bills).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Occurrence paid",
                    content = @Content(schema = @Schema(implementation = OccurrenceResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Amount missing or invalid", content = @Content),
            @ApiResponse(responseCode = "404", description = "Occurrence not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Occurrence already paid or skipped, or bill archived", content = @Content)
    })
    public ResponseEntity<OccurrenceResponseDTO> pay(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the occurrence", required = true) @PathVariable Long id,
            @Valid @RequestBody(required = false) PayOccurrenceRequest request) {
        return ResponseEntity.ok(recurringOccurrenceService.pay(userId, id, request));
    }

    @PostMapping("/{id}/skip")
    @Operation(summary = "Skip an occurrence",
            description = "Marks the occurrence SKIPPED without creating an expense and marks its "
                    + "active reminders DONE. Idempotent when already skipped.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Occurrence skipped",
                    content = @Content(schema = @Schema(implementation = OccurrenceResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Occurrence not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Occurrence already paid, or bill archived", content = @Content)
    })
    public ResponseEntity<OccurrenceResponseDTO> skip(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the occurrence", required = true) @PathVariable Long id,
            @Valid @RequestBody(required = false) SkipOccurrenceRequest request) {
        return ResponseEntity.ok(recurringOccurrenceService.skip(userId, id, request));
    }

    @PostMapping("/{id}/reopen")
    @Operation(summary = "Reopen a paid or skipped occurrence",
            description = "Reverts the occurrence to open (PENDING, or OVERDUE when the due date "
                    + "has passed). If it was paid, the linked expense is deleted via "
                    + "ExpenseService.delete (Firestore + cache side effects apply). A fresh "
                    + "reminder is created when none is active. Idempotent when already open.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Occurrence reopened",
                    content = @Content(schema = @Schema(implementation = OccurrenceResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Occurrence not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Bill archived or completed", content = @Content)
    })
    public ResponseEntity<OccurrenceResponseDTO> reopen(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the occurrence", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(recurringOccurrenceService.reopen(userId, id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Adjust an open occurrence",
            description = "Partially updates a PENDING/OVERDUE occurrence: dueDate, expectedAmount, "
                    + "and/or note. Changing dueDate moves the occurrence; a collision with another "
                    + "occurrence of the same bill on the target date returns 409. Active reminders "
                    + "are cancelled and recreated when the due date changes.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Occurrence adjusted",
                    content = @Content(schema = @Schema(implementation = OccurrenceResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content),
            @ApiResponse(responseCode = "404", description = "Occurrence not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Occurrence not open, bill archived, or due-date collision", content = @Content)
    })
    public ResponseEntity<OccurrenceResponseDTO> adjust(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the occurrence", required = true) @PathVariable Long id,
            @Valid @RequestBody OccurrenceAdjustRequest request) {
        return ResponseEntity.ok(recurringOccurrenceService.adjust(userId, id, request));
    }
}
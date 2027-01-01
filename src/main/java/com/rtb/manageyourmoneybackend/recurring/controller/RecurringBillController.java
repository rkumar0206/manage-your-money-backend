package com.rtb.manageyourmoneybackend.recurring.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillCreateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillSummaryResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.dto.RecurringBillUpdateRequest;
import com.rtb.manageyourmoneybackend.recurring.dto.UpcomingOccurrencesResponseDTO;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import com.rtb.manageyourmoneybackend.recurring.service.RecurringBillService;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recurring-bills")
@RequiredArgsConstructor
@Tag(name = "Recurring Bills",
        description = "Templates for repeating bills/subscriptions and their schedule")
public class RecurringBillController {

    private final RecurringBillService recurringBillService;

    // =========================================================================
    // CRUD
    // =========================================================================

    @PostMapping
    @Operation(summary = "Create a recurring bill",
            description = "Creates an ACTIVE recurring bill, materializes upcoming occurrences "
                    + "and reminders, and returns the bill with its next due date.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recurring bill created successfully",
                    content = @Content(schema = @Schema(implementation = RecurringBillResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content),
            @ApiResponse(responseCode = "404", description = "Category not found", content = @Content)
    })
    public ResponseEntity<RecurringBillResponseDTO> create(
            @CurrentUserId Long userId,
            @Valid @RequestBody RecurringBillCreateRequest request) {
        RecurringBillResponseDTO response = recurringBillService.create(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a recurring bill by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurring bill found",
                    content = @Content(schema = @Schema(implementation = RecurringBillResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Recurring bill not found", content = @Content)
    })
    public ResponseEntity<RecurringBillResponseDTO> getById(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the recurring bill", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(recurringBillService.getById(userId, id));
    }

    @GetMapping
    @Operation(summary = "List recurring bills, paginated",
            description = "Returns the current user's recurring bills. When `status` is provided it "
                    + "filters by that status; otherwise `includeArchived` controls whether ARCHIVED "
                    + "bills are included (default false).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of recurring bills retrieved successfully")
    })
    public ResponseEntity<Page<RecurringBillResponseDTO>> list(
            @CurrentUserId Long userId,
            @Parameter(description = "Optional exact status filter (ACTIVE, PAUSED, COMPLETED, ARCHIVED)")
            @RequestParam(required = false) BillStatus status,
            @Parameter(description = "When `status` is omitted: include ARCHIVED bills in the response")
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Pageable pageable) {
        return ResponseEntity.ok(
                recurringBillService.list(userId, status, includeArchived, pageable).toPage());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a recurring bill",
            description = "Updates the bill's details. Future PENDING occurrences and their reminders "
                    + "are replaced from the new schedule; overdue and paid/skipped history is preserved. "
                    + "Archived bills cannot be updated.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurring bill updated successfully",
                    content = @Content(schema = @Schema(implementation = RecurringBillResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content),
            @ApiResponse(responseCode = "404", description = "Recurring bill or category not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Recurring bill is archived", content = @Content)
    })
    public ResponseEntity<RecurringBillResponseDTO> update(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the recurring bill", required = true) @PathVariable Long id,
            @Valid @RequestBody RecurringBillUpdateRequest request) {
        return ResponseEntity.ok(recurringBillService.update(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Archive a recurring bill",
            description = "Soft-archives the bill: sets status ARCHIVED, removes all open "
                    + "(PENDING / OVERDUE) occurrences and cancels their reminders. Paid/skipped "
                    + "history is retained.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurring bill archived successfully", content = @Content),
            @ApiResponse(responseCode = "404", description = "Recurring bill not found", content = @Content)
    })
    public ResponseEntity<Void> archive(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the recurring bill", required = true) @PathVariable Long id) {
        recurringBillService.archive(userId, id);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // Pause / resume
    // =========================================================================

    @PostMapping("/{id}/pause")
    @Operation(summary = "Pause a recurring bill",
            description = "Sets status PAUSED and clears future PENDING occurrences/reminders. "
                    + "Idempotent when already paused.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurring bill paused",
                    content = @Content(schema = @Schema(implementation = RecurringBillResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bill is not ACTIVE", content = @Content),
            @ApiResponse(responseCode = "404", description = "Recurring bill not found", content = @Content)
    })
    public ResponseEntity<RecurringBillResponseDTO> pause(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the recurring bill", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(recurringBillService.pause(userId, id));
    }

    @PostMapping("/{id}/resume")
    @Operation(summary = "Resume a paused recurring bill",
            description = "Sets status ACTIVE and regenerates upcoming occurrences from today "
                    + "onward (the paused period is not backfilled). Idempotent when already active.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurring bill resumed",
                    content = @Content(schema = @Schema(implementation = RecurringBillResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bill is not PAUSED", content = @Content),
            @ApiResponse(responseCode = "404", description = "Recurring bill not found", content = @Content)
    })
    public ResponseEntity<RecurringBillResponseDTO> resume(
            @CurrentUserId Long userId,
            @Parameter(description = "Id of the recurring bill", required = true) @PathVariable Long id) {
        return ResponseEntity.ok(recurringBillService.resume(userId, id));
    }

    // =========================================================================
    // Summary / upcoming
    // =========================================================================

    @GetMapping("/summary")
    @Operation(summary = "Get a summary of the current user's recurring bills",
            description = "Active/paused counts, overdue and due-this-week counts, normalized "
                    + "monthly/yearly totals (fixed-amount active bills only), subscription monthly "
                    + "total, per-category monthly breakdown, and the earliest open occurrence as `nextDue`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Summary retrieved successfully",
                    content = @Content(schema = @Schema(implementation = RecurringBillSummaryResponseDTO.class)))
    })
    public ResponseEntity<RecurringBillSummaryResponseDTO> summary(@CurrentUserId Long userId) {
        return ResponseEntity.ok(recurringBillService.getSummary(userId));
    }

    @GetMapping("/upcoming")
    @Operation(summary = "List open occurrences due within the next N days",
            description = "Returns PENDING/OVERDUE occurrences due on or before today + `days`, "
                    + "ordered by due date. Includes already-overdue occurrences.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Upcoming occurrences retrieved successfully",
                    content = @Content(schema = @Schema(implementation = UpcomingOccurrencesResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "days is outside 0..365", content = @Content)
    })
    public ResponseEntity<UpcomingOccurrencesResponseDTO> upcoming(
            @CurrentUserId Long userId,
            @Parameter(description = "Look-ahead window in days (0..365)")
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(recurringBillService.getUpcoming(userId, days));
    }
}
package com.rtb.manageyourmoneybackend.exportimport.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.common.model.SimpleMessageResponse;
import com.rtb.manageyourmoneybackend.exportimport.service.DataExportService;
import com.rtb.manageyourmoneybackend.exportimport.service.DataImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ExportImportController {

    private final DataExportService dataExportService;
    private final DataImportService dataImportService;

    @PostMapping("/expense/export")
    public ResponseEntity<Void> requestExpenseDataExport(@CurrentUserId Long userId, @RequestParam String email) {
        dataExportService.triggerExpenseExportAsync(userId, email);
        return ResponseEntity.accepted().build(); // HTTP 202
    }

    @PostMapping(value = "/expense/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> importData(@CurrentUserId Long userId, @RequestParam("file") MultipartFile file) throws IOException {

        if (file.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        dataImportService.importExpenseData(userId, file);
        return ResponseEntity.ok().build();
    }

    @PostMapping(value = "renter/import")
    public ResponseEntity<SimpleMessageResponse> importRenter(
            @CurrentUserId Long userId,
            @RequestParam(value = "fromFirestore", required = false, defaultValue = "false") boolean fromFirestore,
            @RequestParam(value = "file", required = false) MultipartFile file
    ) throws IOException {

        if (!fromFirestore && (file == null || file.isEmpty())) {
            return ResponseEntity.badRequest().body(new SimpleMessageResponse("File cannot be empty."));
        }

        dataImportService.importRenterData(userId, fromFirestore, file);
        return ResponseEntity.ok().body(new SimpleMessageResponse("Import success"));
    }

    @PostMapping("/renter/export")
    public ResponseEntity<Void> requestRenterDataExport(@CurrentUserId Long userId, @RequestParam String recipientEmail) {
        dataExportService.triggerRenterExportAsync(userId, recipientEmail);
        return ResponseEntity.accepted().build(); // HTTP 202
    }
}

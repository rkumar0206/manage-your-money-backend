package com.rtb.manageyourmoneybackend.exportimport.service;

import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.manageyourmoneybackend.expense.entity.Expense;
import com.rtb.manageyourmoneybackend.expense.repository.ExpenseRepository;
import com.rtb.manageyourmoneybackend.expensecategory.entity.ExpenseCategory;
import com.rtb.manageyourmoneybackend.expensecategory.repository.ExpenseCategoryRepository;
import com.rtb.manageyourmoneybackend.exportimport.dto.CategoryExportDto;
import com.rtb.manageyourmoneybackend.exportimport.dto.ExpenseExportDto;
import com.rtb.manageyourmoneybackend.renters.adapters.RenterAdapters;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.repository.PropertyRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterPaymentRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterRepository;
import com.rtb.manageyourmoneybackend.user.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataExportService {

    private final ExpenseCategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final PropertyRepository propertyRepository;
    private final RenterRepository renterRepository;
    private final RenterPaymentRepository renterPaymentRepository;
    private final EmailService emailService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    private final ExecutorService virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public void triggerExpenseExportAsync(Long userId, String recipientEmail) {
        virtualThreadExecutor.submit(() -> executeExpenseExport(userId, recipientEmail));
    }

    public void triggerRenterExportAsync(Long userId, String recipientEmail) {
        virtualThreadExecutor.submit(() -> executeRenterData(userId, recipientEmail));
    }

    private void executeExpenseExport(Long userId, String recipientEmail) {
        File tempFile = null;
        try {
            tempFile = File.createTempFile("user_export_" + userId + "_", ".json.gz");
            File finalTempFile = tempFile;

            transactionTemplate.executeWithoutResult(status -> {
                try (FileOutputStream fos = new FileOutputStream(finalTempFile);
                     GZIPOutputStream gzos = new GZIPOutputStream(fos);
                     JsonGenerator jsonGenerator = objectMapper.getFactory().createGenerator(gzos, JsonEncoding.UTF8)) {

                    jsonGenerator.writeStartObject();
                    jsonGenerator.writeStringField("version", "1.0");

                    // 1. Stream Categories
                    jsonGenerator.writeArrayFieldStart("categories");
                    try (Stream<ExpenseCategory> categoryStream = categoryRepository.streamByUserId(userId)) {
                        categoryStream.forEach(category -> writeExpenseCategory(jsonGenerator, category));
                    }
                    jsonGenerator.writeEndArray();

                    // 2. Stream Expenses
                    jsonGenerator.writeArrayFieldStart("expenses");
                    try (Stream<Expense> expenseStream = expenseRepository.streamByUserId(userId)) {
                        expenseStream.forEach(expense -> writeExpense(jsonGenerator, expense));
                    }
                    jsonGenerator.writeEndArray();

                    jsonGenerator.writeEndObject();
                } catch (IOException e) {
                    throw new RuntimeException("Failed writing export JSON stream", e);
                }
            });

            emailService.sendExportEmail(recipientEmail, "categories and expenses", tempFile);

        } catch (Exception e) {
            log.error("Export process failed for user ID {}", userId, e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void writeExpenseCategory(JsonGenerator generator, ExpenseCategory category) {
        try {
            generator.writeObject(new CategoryExportDto(
                    category.getKey(),
                    category.getName(),
                    category.getDescription(),
                    category.getImageUrl(),
                    category.isSynced(),
                    category.getCreated(),
                    category.getModified()
            ));
        } catch (IOException e) {
            throw new RuntimeException("Error writing category record", e);
        }
    }

    private void writeExpense(JsonGenerator generator, Expense expense) {
        try {
            generator.writeObject(new ExpenseExportDto(
                    expense.getKey(),
                    expense.getCurrency(),
                    expense.getCategoryKey(),
                    expense.getSpentOn(),
                    expense.getAmount(),
                    expense.getCategory().getName(), // Mapped via Category Name
                    expense.getPaymentMethods(),
                    expense.isSynced(),
                    expense.getCreated(),
                    expense.getModified()
            ));
        } catch (IOException e) {
            throw new RuntimeException("Error writing expense record", e);
        }
    }

    public void executeRenterData(Long userId, String recipientEmail) {

        File tempFile = null;
        try {
            tempFile = File.createTempFile("user_export_renter_" + userId + "_", ".json.gz");
            File finalTempFile = tempFile;

            transactionTemplate.executeWithoutResult(_ -> {
                try (FileOutputStream fos = new FileOutputStream(finalTempFile);
                     GZIPOutputStream gzos = new GZIPOutputStream(fos);
                     JsonGenerator jsonGenerator = objectMapper.getFactory().createGenerator(gzos, JsonEncoding.UTF8)) {

                    jsonGenerator.writeStartObject();
                    jsonGenerator.writeStringField("version", "1.0");

                    // 1. Stream Properties
                    jsonGenerator.writeArrayFieldStart("properties");
                    try (Stream<Property> propertyStream = propertyRepository.streamByUserId(userId)) {
                        propertyStream.forEach(property -> writeProperty(jsonGenerator, property));
                    }
                    jsonGenerator.writeEndArray();

                    // 2. Stream Renters
                    Map<Long, String> renterIdAndFirestoreKey = new HashMap<>();
                    jsonGenerator.writeArrayFieldStart("renters");
                    try (Stream<Renter> expenseStream = renterRepository.streamByUserId(userId)) {
                        expenseStream.forEach(renter -> {
                            renterIdAndFirestoreKey.put(renter.getId(), renter.getFirestoreKey());
                            writeRenter(jsonGenerator, renter);
                        });
                    }
                    jsonGenerator.writeEndArray();

                    // 2. Stream Renter Payments
                    jsonGenerator.writeArrayFieldStart("payments");
                    try (Stream<RenterPayment> expenseStream = renterPaymentRepository.streamByUserId(userId)) {
                        expenseStream.forEach(renterPayment -> writeRenterPayment(jsonGenerator, renterIdAndFirestoreKey, renterPayment));
                    }
                    jsonGenerator.writeEndArray();

                    jsonGenerator.writeEndObject();
                } catch (IOException e) {
                    throw new RuntimeException("Failed writing export JSON stream", e);
                }
            });

            emailService.sendExportEmail(recipientEmail,
                    "Properties, Renters and Payments", tempFile);

        } catch (Exception e) {
            log.error("Export process failed for user ID {}", userId, e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void deleteTempFile(File tempFile) {

        if (tempFile != null && tempFile.exists()) {
            if (tempFile.delete()) {
                log.info("Temporary export file deleted successfully: {}", tempFile.getName());
            } else {
                log.warn("Failed to delete temp file: {}", tempFile.getAbsolutePath());
            }
        }
    }

    private void writeRenterPayment(JsonGenerator generator, Map<Long, String> renterIdAndFirestoreKey, RenterPayment renterPayment) {

        try {
            generator.writeObject(RenterAdapters.renterPaymentToRenterPaymentItem(
                    renterIdAndFirestoreKey.get(renterPayment.getRenter().getId()), renterPayment,
                    null
            ));
        } catch (IOException e) {
            throw new RuntimeException("Error writing renter record", e);
        }
    }

    private void writeRenter(JsonGenerator generator, Renter renter) {
        try {
            List<BigDecimal> latestPaymentBalance = renterPaymentRepository.getLatestPaymentBalance(renter.getId(), PageRequest.of(0, 1));
            generator.writeObject(RenterAdapters.renterToRenterItem(
                    renter, renter.getProperty(),
                    (latestPaymentBalance != null && !latestPaymentBalance.isEmpty()) ? latestPaymentBalance.getFirst().doubleValue() : 0.0,
                    null
            ));
        } catch (IOException e) {
            throw new RuntimeException("Error writing renter record", e);
        }
    }

    private void writeProperty(JsonGenerator generator, Property property) {

        try {
            generator.writeObject(RenterAdapters.propertyToPropertyItem(property, null));
        } catch (IOException e) {
            throw new RuntimeException("Error writing property record", e);
        }
    }
}
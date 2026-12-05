package com.rtb.manageyourmoneybackend.exportimport.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.service.HelperServiceImpl;
import com.rtb.manageyourmoneybackend.expense.entity.Expense;
import com.rtb.manageyourmoneybackend.expense.repository.ExpenseRepository;
import com.rtb.manageyourmoneybackend.expensecategory.entity.ExpenseCategory;
import com.rtb.manageyourmoneybackend.expensecategory.repository.ExpenseCategoryRepository;
import com.rtb.manageyourmoneybackend.exportimport.dto.CategoryExportDto;
import com.rtb.manageyourmoneybackend.exportimport.dto.ExpenseExportDto;
import com.rtb.manageyourmoneybackend.firebase.models.renter.PropertyItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.renters.adapters.RenterAdapters;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.repository.PropertyRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterPaymentRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterRepository;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import com.rtb.manageyourmoneybackend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataImportService {

    private static final int BATCH_SIZE = 500;

    private final ExpenseCategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final CacheEvictionService cacheEvictionService;
    private final HelperServiceImpl helperService;
    private final FirestoreService firestoreService;
    private final PropertyRepository propertyRepository;
    private final RenterRepository renterRepository;
    private final RenterPaymentRepository renterPaymentRepository;

    public void importExpenseData(Long userId, MultipartFile file) throws IOException {
        UserEntity userRef = userRepository.getReferenceById(userId);

        try (InputStream is = getDecompressedInputStream(file.getInputStream());
             JsonParser parser = objectMapper.getFactory().createParser(is)) {

            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IllegalArgumentException("Invalid JSON format: Expected root object");
            }

            Map<String, ExpenseCategory> categoryCache = new HashMap<>();

            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = parser.currentName();
                parser.nextToken(); // Move to field value

                if ("categories".equals(fieldName)) {
                    processCategories(parser, userId, userRef, categoryCache);
                } else if ("expenses".equals(fieldName)) {
                    processExpenses(parser, userId, userRef, categoryCache);
                } else {
                    parser.skipChildren();
                }
            }

            cacheEvictionService.evictAll(userId);
        }
    }

    public void importRenterData(Long userId, boolean fromFirestore, MultipartFile file) throws IOException {

        UserEntity userRef = userRepository.getReferenceById(userId);

        if (fromFirestore && file == null) {

            String uid = helperService.getUid(userId);

            if (!StringUtils.hasText(uid)) {
                throw new IllegalArgumentException("No Account found for this user firestore");
            }

            try {
                // properties
                List<PropertyItem> propertyItems = firestoreService.findAllByUid(PropertyItem.class, uid);
                Map<String, Property> propertiesMap = processProperties(propertyItems, userRef);

                // renters
                List<RenterItem> renterItems = firestoreService.findAllByUid(RenterItem.class, uid);
                Map<String, Renter> renterMap = processRenters(renterItems, propertiesMap, userRef);

                // payments
                List<RenterPaymentItem>  renterPaymentItems = firestoreService.findAllByUid(RenterPaymentItem.class, uid);
                processPayments(renterPaymentItems, renterMap, userRef);

            } catch (ExecutionException | InterruptedException e) {
                throw new RuntimeException(e);
            }
        }else if (file != null && !file.isEmpty()) {

            try (InputStream is = getDecompressedInputStream(file.getInputStream());
                 JsonParser parser = objectMapper.getFactory().createParser(is)) {

                if (parser.nextToken() != JsonToken.START_OBJECT) {
                    throw new IllegalArgumentException("Invalid JSON format: Expected root object");
                }

                // Caches linking Firestore keys from JSON to persisted JPA entities
                Map<String, Property> propertyCache = new HashMap<>();
                Map<String, Renter> renterCache = new HashMap<>();

                while (parser.nextToken() != JsonToken.END_OBJECT) {
                    String fieldName = parser.currentName();
                    parser.nextToken(); // Move to field value

                    switch (fieldName) {
                        case "properties" -> processProperties(parser, userRef, propertyCache);
                        case "renters" -> processRenters(parser, userId, userRef, propertyCache, renterCache);
                        case "payments" -> processPayments(parser, userId, userRef, renterCache);
                        case null, default -> parser.skipChildren();
                    }
                }

                cacheEvictionService.evictAll(userId);
            }
        }
    }

    /* ==========================================
   - PROPERTY PROCESSING
   ========================================== */
    private Map<String, Property> processProperties(List<PropertyItem> propertyItems, UserEntity userRef) {

        Map<String, Property> propertiesMap = propertyItems.stream()
                .collect(Collectors.toMap(PropertyItem::getKey, propertyItem -> RenterAdapters.propertyItemToProperty(propertyItem, userRef)));

        propertyRepository.saveAllAndFlush(propertiesMap.values());

        return propertiesMap;
    }

    private void processProperties(JsonParser parser, UserEntity userRef, Map<String, Property> propertyCache) throws IOException {
        if (parser.currentToken() != JsonToken.START_ARRAY) return;

        List<PropertyItem> batch = new ArrayList<>();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            PropertyItem item = parser.readValueAs(PropertyItem.class);
            batch.add(item);

            if (batch.size() >= BATCH_SIZE) {
                persistPropertyBatch(batch, userRef, propertyCache);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            persistPropertyBatch(batch, userRef, propertyCache);
        }
    }

    private void persistPropertyBatch(List<PropertyItem> items, UserEntity userRef, Map<String, Property> propertyCache) {
        transactionTemplate.executeWithoutResult(status -> {
            List<Property> toSave = new ArrayList<>(items.size());

            for (PropertyItem item : items) {
                Property property = RenterAdapters.propertyItemToProperty(item, userRef);
                toSave.add(property);
            }

            List<Property> savedList = propertyRepository.saveAll(toSave);
            for (Property saved : savedList) {
                if (saved.getFirestoreKey() != null) {
                    propertyCache.put(saved.getFirestoreKey(), saved);
                }
            }
        });
    }

    /* ==========================================
       - RENTER PROCESSING
       ========================================== */

    private Map<String, Renter> processRenters(List<RenterItem> renterItems, Map<String, Property> propertiesMap, UserEntity userRef) {

        Map<String, Renter> renterMap = renterItems.stream()
                .map(renterItem -> {
                    Renter renter = RenterAdapters.renterItemToRenter(renterItem, userRef);
                    Property p = propertiesMap.get(StringUtils.hasText(renterItem.getPropertyKey()) ? renterItem.getPropertyKey() : "436ccd5d-97c2-4c61-b0af-8256172d1869");
                    renter.setProperty(p);
                    return renter;
                })
                .collect(Collectors.toMap(Renter::getFirestoreKey, Function.identity()));

        renterRepository.saveAllAndFlush(renterMap.values());

        return renterMap;
    }

    private void processRenters(
            JsonParser parser,
            Long userId,
            UserEntity userRef,
            Map<String, Property> propertyCache,
            Map<String, Renter> renterCache
    ) throws IOException {
        if (parser.currentToken() != JsonToken.START_ARRAY) return;

        List<RenterItem> batch = new ArrayList<>();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            RenterItem item = parser.readValueAs(RenterItem.class);
            batch.add(item);

            if (batch.size() >= BATCH_SIZE) {
                persistRenterBatch(batch, userId, userRef, propertyCache, renterCache);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            persistRenterBatch(batch, userId, userRef, propertyCache, renterCache);
        }
    }

    private void persistRenterBatch(
            List<RenterItem> items,
            Long userId,
            UserEntity userRef,
            Map<String, Property> propertyCache,
            Map<String, Renter> renterCache
    ) {
        transactionTemplate.executeWithoutResult(status -> {
            List<Renter> toSave = new ArrayList<>(items.size());

            for (RenterItem item : items) {
                Property property = null;
                if (item.getPropertyKey() != null) {
                    property = propertyCache.computeIfAbsent(item.getPropertyKey(),
                            key -> propertyRepository.findByUserIdAndFirestoreKey(userId, key).orElse(null));
                }

                Renter renter = RenterAdapters.renterItemToRenter(item, userRef);
                renter.setProperty(property);
                toSave.add(renter);
            }

            List<Renter> savedList = renterRepository.saveAll(toSave);
            for (Renter saved : savedList) {
                if (saved.getFirestoreKey() != null) {
                    renterCache.put(saved.getFirestoreKey(), saved);
                }
            }
        });
    }

    /* ==========================================
       - PAYMENT PROCESSING
       ========================================== */

    private void processPayments(List<RenterPaymentItem> renterPaymentItems, Map<String, Renter> renterMap, UserEntity userRef) {

        List<RenterPayment> renterPayments = renterPaymentItems.stream()
                .map(renterPaymentItem -> {
                    Renter renter = renterMap.get(renterPaymentItem.getRenterKey());

                    RenterPayment renterPayment = RenterAdapters.renterPaymentItemToRenterPayment(renterPaymentItem, userRef);

                    if (renter != null) {
                        renterPayment.setRenter(renter);
                        return renterPayment;
                    }
                    return null;
                })
                .filter(Objects::nonNull)
                .toList();
        renterPaymentRepository.saveAllAndFlush(renterPayments);
    }

    private void processPayments(
            JsonParser parser,
            Long userId,
            UserEntity userRef,
            Map<String, Renter> renterCache
    ) throws IOException {
        if (parser.currentToken() != JsonToken.START_ARRAY) return;

        List<RenterPaymentItem> batch = new ArrayList<>();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            RenterPaymentItem item = parser.readValueAs(RenterPaymentItem.class);
            batch.add(item);

            if (batch.size() >= BATCH_SIZE) {
                persistPaymentBatch(batch, userId, userRef, renterCache);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            persistPaymentBatch(batch, userId, userRef, renterCache);
        }
    }

    private void persistPaymentBatch(
            List<RenterPaymentItem> items,
            Long userId,
            UserEntity userRef,
            Map<String, Renter> renterCache
    ) {
        transactionTemplate.executeWithoutResult(status -> {
            List<RenterPayment> toSave = new ArrayList<>(items.size());

            for (RenterPaymentItem item : items) {
                Renter renter = null;
                if (item.getRenterKey() != null) {
                    renter = renterCache.computeIfAbsent(item.getRenterKey(),
                            key -> renterRepository.findByUserIdAndFirestoreKey(userId, key).orElse(null));
                }

                RenterPayment payment = RenterAdapters.renterPaymentItemToRenterPayment(item,  userRef);
                payment.setRenter(renter);
                toSave.add(payment);
            }

            if (!toSave.isEmpty()) {
                renterPaymentRepository.saveAll(toSave);
            }
        });
    }

    /* ==========================================
     * CATEGORY PROCESSING (UPSERT IDEMPOTENT)
     * ========================================== */
    private void processCategories(JsonParser parser, Long userId, UserEntity userRef, Map<String, ExpenseCategory> categoryCache) throws IOException {
        if (parser.currentToken() != JsonToken.START_ARRAY) return;

        List<CategoryExportDto> categoryBatch = new ArrayList<>();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            CategoryExportDto dto = parser.readValueAs(CategoryExportDto.class);
            categoryBatch.add(dto);

            if (categoryBatch.size() >= BATCH_SIZE) {
                persistCategoryBatch(categoryBatch, userId, userRef, categoryCache);
                categoryBatch.clear();
            }
        }

        if (!categoryBatch.isEmpty()) {
            persistCategoryBatch(categoryBatch, userId, userRef, categoryCache);
        }
    }

    private void persistCategoryBatch(List<CategoryExportDto> dtos, Long userId, UserEntity userRef, Map<String, ExpenseCategory> categoryCache) {
        transactionTemplate.executeWithoutResult(status -> {
            for (CategoryExportDto dto : dtos) {
                ExpenseCategory category = categoryRepository.findByUserIdAndName(userId, dto.name())
                        .map(existing -> {
                            existing.setDescription(dto.description());
                            existing.setImageUrl(dto.imageUrl());
                            existing.setSynced(dto.isSynced());
                            existing.setCreated(dto.created());
                            existing.setModified(dto.modified());
                            existing.setKey(dto.key());
                            return existing;
                        })
                        .orElseGet(() -> ExpenseCategory.builder()
                                .name(dto.name())
                                .description(dto.description())
                                .imageUrl(dto.imageUrl())
                                .isSynced(dto.isSynced())
                                .user(userRef)
                                .created(dto.created())
                                .modified(dto.modified())
                                .key(dto.key())
                                .build());

                ExpenseCategory saved = categoryRepository.save(category);
                categoryCache.put(saved.getName(), saved);
            }
        });
    }

    /* ==========================================
     * EXPENSE PROCESSING (BATCHED IDEMPOTENT)
     * ========================================== */
    private void processExpenses(JsonParser parser, Long userId, UserEntity userRef, Map<String, ExpenseCategory> categoryCache) throws IOException {
        if (parser.currentToken() != JsonToken.START_ARRAY) return;

        List<ExpenseExportDto> expenseBatch = new ArrayList<>();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            ExpenseExportDto dto = parser.readValueAs(ExpenseExportDto.class);
            expenseBatch.add(dto);

            if (expenseBatch.size() >= BATCH_SIZE) {
                persistExpenseBatch(expenseBatch, userId, userRef, categoryCache);
                expenseBatch.clear();
            }
        }

        if (!expenseBatch.isEmpty()) {
            persistExpenseBatch(expenseBatch, userId, userRef, categoryCache);
        }
    }

    private void persistExpenseBatch(List<ExpenseExportDto> dtos, Long userId, UserEntity userRef, Map<String, ExpenseCategory> categoryCache) {
        transactionTemplate.executeWithoutResult(status -> {
            Set<Long> categoryIds = new HashSet<>();
            Map<ExpenseExportDto, ExpenseCategory> dtoToCategoryMap = new HashMap<>();

            for (ExpenseExportDto dto : dtos) {
                ExpenseCategory category = categoryCache.computeIfAbsent(dto.categoryName(),
                        name -> categoryRepository.findByUserIdAndName(userId, name)
                                .orElseThrow(() -> new IllegalStateException("Category not found: " + name)));

                categoryIds.add(category.getId());
                dtoToCategoryMap.put(dto, category);
            }

            // Fetch existing fingerprints in bulk to prevent N+1 queries
            Set<String> existingFingerprints = expenseRepository.findExistingFingerprints(userId, categoryIds);

            List<Expense> newExpenses = new ArrayList<>();

            for (ExpenseExportDto dto : dtos) {
                ExpenseCategory category = dtoToCategoryMap.get(dto);
                String fingerprint = generateFingerprint(category.getId(), dto);

                if (!existingFingerprints.contains(fingerprint)) {
                    Expense expense = Expense.builder()
                            .key(dto.key())
                            .currency(StringUtils.hasText(dto.currency()) ? dto.currency() : "₹")
                            .categoryKey(dto.categoryKey())
                            .spentOn(dto.spentOn())
                            .amount(dto.amount())
                            .category(category)
                            .paymentMethods(dto.paymentMethods())
                            .isSynced(dto.isSynced())
                            .user(userRef)
                            .created(dto.created())
                            .modified(dto.modified())
                            .build();

                    newExpenses.add(expense);
                    existingFingerprints.add(fingerprint); // Deduplicate within the same import file
                }
            }

            if (!newExpenses.isEmpty()) {
                expenseRepository.saveAll(newExpenses);
            }
        });
    }

    private String generateFingerprint(Long categoryId, ExpenseExportDto dto) {
        return categoryId + ":"
                + dto.amount() + ":"
                + (dto.spentOn() != null ? dto.spentOn() : "") + ":"
                + dto.key() + ":"
                + dto.created();
    }

    /* ==========================================
     * AUTOMATIC GZIP / RAW STREAM DETECTOR
     * ========================================== */
    private InputStream getDecompressedInputStream(InputStream originalStream) throws IOException {
        PushbackInputStream pushbackStream = new PushbackInputStream(new BufferedInputStream(originalStream), 2);
        byte[] signature = new byte[2];
        int bytesRead = pushbackStream.read(signature, 0, 2);

        if (bytesRead == 2) {
            pushbackStream.unread(signature, 0, bytesRead);
            int head = ((int) signature[0] & 0xff) | ((signature[1] << 8) & 0xff00);
            if (GZIPInputStream.GZIP_MAGIC == head) {
                return new GZIPInputStream(pushbackStream);
            }
        }
        return pushbackStream;
    }
}
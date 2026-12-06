package com.rtb.manageyourmoneybackend.renters.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.service.HelperServiceImpl;
import com.rtb.manageyourmoneybackend.expense.filter.DateRangePreset;
import com.rtb.manageyourmoneybackend.firebase.models.renter.PropertyItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.renters.adapters.RenterAdapters;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyRequest;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyResponse;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.models.PropertyRevenueProjection;
import com.rtb.manageyourmoneybackend.renters.repository.PropertyRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterPaymentRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterRepository;
import com.rtb.manageyourmoneybackend.renters.service.PropertyService;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import com.rtb.manageyourmoneybackend.user.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PropertyServiceImpl implements PropertyService {

    private final PropertyRepository propertyRepository;
    private final UserRepository userRepository;
    private final RenterPaymentRepository paymentRepository;
    private final RenterRepository renterRepository;
    private final HelperServiceImpl helperService;
    private final FirestoreService firestoreService;
    private final CacheEvictionService cacheEvictionService;

    @Override
    @Transactional
    public PropertyResponse createProperty(Long userId, PropertyRequest request) {
        UserEntity user = getUserOrThrow(userId);

        if (propertyRepository.existsByNameAndUserId(request.getName(), userId)) {
            throw new IllegalArgumentException("A property with this name already exists.");
        }

        Property property = Property.builder()
                .user(user)
                .name(request.getName())
                .address(request.getAddress())
                .firestoreKey(UUID.randomUUID().toString())
                .created(Instant.now())
                .modified(Instant.now())
                .build();

        property = propertyRepository.save(property);

        String uid = helperService.getUid(userId);
        if (StringUtils.hasText(uid)) {
            uploadToFirestore(
                    RenterAdapters.propertyToPropertyItem(property, uid),
                    false
            );
        }


        log.info("Property '{}' created by user {}", property.getId(), userId);
        evictUserCaches(userId);
        return mapToResponse(property);
    }


    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.PROPERTIES_LIST, key = "#userId + ':' + #dateRange")
    public List<PropertyResponse> getAllProperties(Long userId, DateRangePreset dateRange) {
        List<Property> properties = propertyRepository.findAllByUserIdOrderByCreatedDesc(userId);

        // 1. Calculate Date Range
        Map<Long, BigDecimal> revenueMap = calculateRevenue(userId, dateRange);

        // 3. Map to DTOs
        return properties.stream()
                .map(p -> {
                    PropertyResponse res = mapToResponse(p);
                    res.setTotalRevenue(revenueMap.getOrDefault(p.getId(), BigDecimal.ZERO));
                    res.setTotalRenters(renterRepository.getCountByPropertyIdAndUserId(p.getId(), userId));
                    return res;
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.PROPERTIES_LIST,
            key = "#userId + ':' + #propertyId +':' + #dateRange")
    public PropertyResponse getPropertyById(Long userId, Long propertyId, DateRangePreset dateRange) {
        Property property = getPropertyOrThrow(userId, propertyId);
        PropertyResponse propertyResponse = mapToResponse(property);

        // 1. Calculate Date Range
        Map<Long, BigDecimal> revenueMap = calculateRevenue(userId, dateRange);
        propertyResponse.setTotalRevenue(revenueMap.getOrDefault(propertyId, BigDecimal.ZERO));
        propertyResponse.setTotalRenters(renterRepository.getCountByPropertyIdAndUserId(propertyId, userId));

        return propertyResponse;
    }

    private Map<Long, BigDecimal> calculateRevenue(Long userId, DateRangePreset dateRange) {
        Instant fromDate = Instant.EPOCH; // Default for ALL_TIME
        Instant toDate = Instant.now();

        if (dateRange != null && dateRange != DateRangePreset.ALL_TIME) {
            Instant[] resolve = dateRange.resolve();
            fromDate = resolve[0];
            toDate = resolve[1];
        }

        List<PropertyRevenueProjection> revenueData = paymentRepository.sumRevenueByProperty(userId, fromDate, toDate);

        return revenueData.stream()
                .collect(Collectors.toMap(
                        PropertyRevenueProjection::getPropertyId,
                        proj -> proj.getTotalRevenue() != null ? proj.getTotalRevenue() : BigDecimal.ZERO
                ));
    }

    @Override
    @Transactional
    public PropertyResponse updateProperty(Long userId, Long propertyId, PropertyRequest request) {
        Property property = getPropertyOrThrow(userId, propertyId);

        // Check if name is changing and if the new name is already taken
        if (!property.getName().equals(request.getName()) &&
                propertyRepository.existsByNameAndUserId(request.getName(), userId)) {
            throw new IllegalArgumentException("A property with this name already exists.");
        }

        property.setName(request.getName());
        property.setAddress(request.getAddress());
        property.setModified(Instant.now());

        property = propertyRepository.save(property);

        String uid = helperService.getUid(userId);
        if (StringUtils.hasText(uid)) {
            uploadToFirestore(
                    RenterAdapters.propertyToPropertyItem(property, uid),
                    true
            );
        }
        evictUserCaches(userId);
        return mapToResponse(property);
    }

    @Override
    @Transactional
    public void deleteProperty(Long userId, Long propertyId) {
        Property property = getPropertyOrThrow(userId, propertyId);

        deleteFromFirestore(property.getFirestoreKey(), userId);
        deleteRentersAndPaymentsFromFirestore(property.getId(), userId);

        // Note: Because of ON DELETE CASCADE in the DB,
        // deleting a property will automatically delete all its renters and payments.
        propertyRepository.delete(property);

        evictUserCaches(userId);
        log.info("Property {} deleted by user {}", propertyId, userId);
    }

    private void deleteRentersAndPaymentsFromFirestore(Long propertyId, Long userId) {

        String uid = helperService.getUid(userId);
        if (!StringUtils.hasText(uid)) {
            return;
        }

        try {
            List<String> firestoreKeyByPropertyIdAndUserId = paymentRepository.findFirestoreKeyByPropertyIdAndUserId(propertyId, userId);
            firestoreService.deleteBatch(RenterPaymentItem.class, firestoreKeyByPropertyIdAndUserId);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete the payments{}", e.getMessage());
        }

        try {
            List<String> firestoreKeysByPropertyIdAndUserId = renterRepository.findFirestoreKeysByPropertyIdAndUserId(propertyId, userId);
            firestoreService.deleteBatch(RenterItem.class, firestoreKeysByPropertyIdAndUserId);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete the renters{}", e.getMessage());
        }
    }

    // --- Helper Methods ---

    private UserEntity getUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    private Property getPropertyOrThrow(Long userId, Long propertyId) {
        return propertyRepository.findByIdAndUserId(propertyId, userId)
                .orElseThrow(() -> new AccessDeniedException("Property not found or access denied"));
    }

    private PropertyResponse mapToResponse(Property property) {
        return PropertyResponse.builder()
                .id(property.getId())
                .name(property.getName())
                .address(property.getAddress())
                .created(property.getCreated())
                .modified(property.getModified())
                .build();
    }

    private void uploadToFirestore(PropertyItem propertyItem, boolean update) {

        try {
            firestoreService.save(propertyItem, update);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to upload to firestore", e);
        }
    }

    private void deleteFromFirestore(String key, Long userId) {

        // save to firestore
        try {
            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }
            firestoreService.delete(PropertyItem.class, key);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete item from firestore", e);
        }
    }

    private void evictUserCaches(Long userId) {
        try {
            cacheEvictionService.evictByUser(userId, CacheNameConstants.PROPERTIES_LIST, CacheNameConstants.PROPERTIES_BY_ID);
        } catch (Exception ex) {
            log.warn("Cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
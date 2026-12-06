package com.rtb.manageyourmoneybackend.renters.service.impl;

import com.rtb.manageyourmoneybackend.common.cache.CacheEvictionService;
import com.rtb.manageyourmoneybackend.common.cache.CacheNameConstants;
import com.rtb.manageyourmoneybackend.common.exception.DuplicateResourceException;
import com.rtb.manageyourmoneybackend.common.model.SimpleMessageResponse;
import com.rtb.manageyourmoneybackend.common.service.HelperServiceImpl;
import com.rtb.manageyourmoneybackend.common.util.CommonAppUtil;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.renters.adapters.RenterAdapters;
import com.rtb.manageyourmoneybackend.renters.dto.RenterRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterResponse;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.RenterStatus;
import com.rtb.manageyourmoneybackend.renters.mapper.RenterMapper;
import com.rtb.manageyourmoneybackend.renters.repository.PropertyRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterPaymentRepository;
import com.rtb.manageyourmoneybackend.renters.repository.RenterRepository;
import com.rtb.manageyourmoneybackend.renters.service.RenterService;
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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RenterServiceImpl implements RenterService {

    private final RenterRepository renterRepository;
    private final PropertyRepository propertyRepository;
    private final UserRepository userRepository;
    private final RenterMapper renterMapper;
    private final RenterPaymentRepository paymentRepository;
    private final FirestoreService firestoreService;
    private final HelperServiceImpl helperService;
    private final CacheEvictionService cacheEvictionService;

    @Override
    @Transactional
    public RenterResponse createRenter(Long userId, RenterRequest request) {

        CommonAppUtil.validateIdField(userId, "userId");
        UserEntity user = getUserOrThrow(userId);

        CommonAppUtil.validateIdField(request.getPropertyId(), "propertyId");
        Property property = getPropertyOrThrow(userId, request.getPropertyId());

        // Prevent duplicate room numbers in the same property
        if (request.getRoomNumber() != null) {
            Optional<Renter> renter = renterRepository.findByPropertyIdAndRoomNumberAndUserId(property.getId(), request.getRoomNumber(), userId);
            if (renter.isPresent() && renter.get().getStatus().equals(RenterStatus.ACTIVE)) {
                throw new DuplicateResourceException("Room " + request.getRoomNumber() + " is already occupied in this property.");
            }
        }

        Renter renter = renterMapper.toEntity(request);
        renter.setUser(user);
        renter.setProperty(property); // MapStruct mapped the ID, but we have the entity

        // Generate Firestore key if not provided by the mobile app
        if (renter.getFirestoreKey() == null) {
            renter.setFirestoreKey(UUID.randomUUID().toString());
        }

        renter.setFirestoreKey(UUID.randomUUID().toString());
        renter.setCreated(Instant.now());
        renter.setModified(Instant.now());

        // Defaults
        if (renter.getStatus() == null) renter.setStatus(RenterStatus.ACTIVE);
        if (renter.getNoOfFamilyMembers() == null) renter.setNoOfFamilyMembers(1);

        // for future
        setRenterIdAndPassword(renter);

        renter = renterRepository.save(renter);

        uploadToFirestore(renter, property, userId, false);

        log.info("Renter {} created in property {}", renter.getId(), property.getId());

        evictUserCaches(userId);
        return renterMapper.toResponse(renter);
    }

    private void setRenterIdAndPassword(Renter renter) {

        renter.setRenterId(CommonAppUtil.generateRandomString(6, false, false));
        renter.setRenterPassword(CommonAppUtil.generateRandomString(8, true, true));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RENTERS_LIST, key = "#userId + ':' + #propertyId")
    public List<RenterResponse> getAllRenters(Long userId, Long propertyId) {

        CommonAppUtil.validateIdField(userId, "userId");
        List<Renter> renters;

        if (propertyId != null) {
            CommonAppUtil.validateIdField(propertyId, "propertyId");
            renters = renterRepository.findRentersForProperty(propertyId, userId);
        } else {
            renters = renterRepository.findAllByUserIdOrderByModifiedDesc(userId);
        }

        return renters.stream()
                .map(this::mapRenterResponse)
                .collect(Collectors.toList());
    }

    @Override
    public SimpleMessageResponse changeRenterStatus(Long userId, Long renterId) {

        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(renterId, "renterId");

        Renter renter = getRenterOrThrow(userId, renterId);

        if (renter.getStatus() == RenterStatus.ACTIVE) {
            renter.setStatus(RenterStatus.INACTIVE);
        } else {
            renter.setStatus(RenterStatus.ACTIVE);
        }

        renterRepository.saveAndFlush(renter);

        return new SimpleMessageResponse("Changed the status to %s".formatted(renter.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheNameConstants.RENTERS_BY_ID, key = "#userId + ':' + #renterId")
    public RenterResponse getRenterById(Long userId, Long renterId) {
        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(renterId, "renterId");
        Renter renter = getRenterOrThrow(userId, renterId);
        return mapRenterResponse(renter);
    }

    @Override
    @Transactional
    public RenterResponse updateRenter(Long userId, Long renterId, RenterRequest request) {
        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(renterId, "renterId");
        Renter renter = getRenterOrThrow(userId, renterId);

        // If property is changing, verify the new property belongs to the user
        if (!renter.getProperty().getId().equals(request.getPropertyId())) {
            Property newProperty = getPropertyOrThrow(userId, request.getPropertyId());
            renter.setProperty(newProperty);
        }

        renterMapper.updateEntityFromRequest(request, renter);
        renter.setModified(Instant.now());

        renter = renterRepository.save(renter);
        uploadToFirestore(renter, renter.getProperty(), userId, true);

        evictUserCaches(userId);
        return renterMapper.toResponse(renter);
    }

    @Override
    @Transactional
    public void deleteRenter(Long userId, Long renterId) {
        CommonAppUtil.validateIdField(userId, "userId");
        CommonAppUtil.validateIdField(renterId, "renterId");

        Renter renter = getRenterOrThrow(userId, renterId);

        deletePaymentsFromFirestore(renterId, userId);
        deleteFromFirestore(renter.getFirestoreKey(), userId);
        renterRepository.delete(renter);
        evictUserCaches(userId);
        log.info("Renter {} deleted by user {}", renterId, userId);
    }

    private void deletePaymentsFromFirestore(Long renterId, Long userId) {

        try {
            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }
            firestoreService.deleteBatch(RenterPaymentItem.class, paymentRepository.findFirestoreKeyByRenterIdAndUserId(renterId, userId));
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete the payments{}", e.getMessage());
        }

    }

    // --- Helper Methods ---

    private RenterResponse mapRenterResponse(Renter renter) {

        RenterResponse response = renterMapper.toResponse(renter);
        response.setDueOrAdvanceAmount(BigDecimal.ZERO);
        response.setLastPaymentDate(null);
        response.setTotalPaymentAmount(BigDecimal.ZERO);

        Optional<RenterPayment> lastPaymentOpt = paymentRepository.findTopByRenterIdOrderByCreatedDesc(renter.getId());

        if (lastPaymentOpt.isPresent()) {
            RenterPayment lastPayment = lastPaymentOpt.get();
            response.setDueOrAdvanceAmount(lastPayment.getAmountPaid().subtract(lastPayment.getNetDemand()));
            response.setLastPaymentDate(lastPayment.getCreated());
            response.setTotalPaymentAmount(paymentRepository.getTotalPaymentAmountByRenterId(renter.getId()));
        }

        return response;
    }


    private UserEntity getUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    private Property getPropertyOrThrow(Long userId, Long propertyId) {
        return propertyRepository.findByIdAndUserId(propertyId, userId)
                .orElseThrow(() -> new AccessDeniedException("Property not found or access denied"));
    }

    private Renter getRenterOrThrow(Long userId, Long renterId) {
        return renterRepository.findByIdAndUserId(renterId, userId)
                .orElseThrow(() -> new AccessDeniedException("Renter not found or access denied"));
    }

    private void uploadToFirestore(Renter renter, Property property, Long userId, boolean update) {

        try {
            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }
            firestoreService.save(RenterAdapters.renterToRenterItem(renter, property, 0.0, uid), update);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to upload to firestore", e);
            renter.setSynced(false);
            renterRepository.save(renter);
        }
    }

    private void deleteFromFirestore(String key, Long userId) {

        // save to firestore
        try {

            String uid = helperService.getUid(userId);
            if (!StringUtils.hasText(uid)) {
                return;
            }

            firestoreService.delete(RenterItem.class, key);
        } catch (ExecutionException | InterruptedException e) {
            log.error("Unable to delete item from firestore", e);
        }
    }

    private void evictUserCaches(Long userId) {
        try {
            cacheEvictionService.evictByUser(userId,
                    CacheNameConstants.RENTERS_LIST,
                    CacheNameConstants.RENTERS_BY_ID,
                    CacheNameConstants.PROPERTIES_LIST,
                    CacheNameConstants.PROPERTIES_BY_ID
            );
        } catch (Exception ex) {
            log.warn("Cache eviction failed for userId={}: {}", userId, ex.getMessage());
        }
    }
}
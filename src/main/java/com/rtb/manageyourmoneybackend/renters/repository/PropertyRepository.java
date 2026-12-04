package com.rtb.manageyourmoneybackend.renters.repository;

import com.rtb.manageyourmoneybackend.renters.entity.Property;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PropertyRepository extends JpaRepository<Property, Long> {

    // Get all properties belonging to a specific landlord
    List<Property> findAllByUserIdOrderByCreatedDesc(Long userId);

    // Find a specific property, ensuring it belongs to the requesting user
    Optional<Property> findByIdAndUserId(Long id, Long userId);

    // Check if a property with the same name already exists for this user
    boolean existsByNameAndUserId(String name, Long userId);

    @Query("""
        SELECT rp.renter.property.id, SUM(rp.amountPaid)
        FROM RenterPayment rp
        WHERE rp.user.id = :userId
          AND rp.created >= :fromDate
          AND rp.created <= :toDate
        GROUP BY rp.renter.property.id
    """)
    List<Object[]> sumRevenueByProperty(
            @Param("userId") Long userId,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );
}
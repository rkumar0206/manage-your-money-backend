package com.rtb.manageyourmoneybackend.renters.repository;

import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RenterRepository extends JpaRepository<Renter, Long> {

    // Get all renters for a specific user
    List<Renter> findAllByUserIdOrderByCreatedDesc(Long userId);

    @Query("""
                SELECT r FROM Renter r 
                WHERE r.property.id = :propertyId AND r.user.id = :userId 
                ORDER BY 
                  CASE r.status 
                    WHEN 'ACTIVE' THEN 0 
                    ELSE 1 
                  END ASC, 
                  r.roomNumber ASC
            """)
    List<Renter> findRentersForProperty(
            @Param("propertyId") Long propertyId,
            @Param("userId") Long userId
    );

    @Query(
            """
                select r.firestoreKey from Renter r where r.property.id = :propertyId and r.user.id = :userId
            """
    )
    List<String> findFirestoreKeysByPropertyIdAndUserId(Long propertyId, Long userId);

    // Find a specific renter ensuring it belongs to the user
    Optional<Renter> findByIdAndUserId(Long id, Long userId);

    // Check duplicate room number in the same property
    boolean existsByPropertyIdAndRoomNumberAndUserId(Long propertyId, String roomNumber, Long userId);

    Optional<Renter> findByPropertyIdAndRoomNumberAndUserId(Long propertyId, String roomNumber, Long userId);

    @Query("select count(r.id) from Renter r where r.property.id = :propertyId")
    Long getCountByPropertyIdAndUserId(Long propertyId, Long userId);
}
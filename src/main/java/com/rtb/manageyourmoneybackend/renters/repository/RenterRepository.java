package com.rtb.manageyourmoneybackend.renters.repository;

import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Repository
public interface RenterRepository extends JpaRepository<Renter, Long> {

    // Get all renters for a specific user
    List<Renter> findAllByUserIdOrderByModifiedDesc(Long userId);

    @Query("""
                SELECT r FROM Renter r 
                WHERE r.property.id = :propertyId AND r.user.id = :userId 
                ORDER BY 
                  CASE r.status 
                    WHEN 'ACTIVE' THEN 0 
                    ELSE 1 
                  END ASC, 
                  r.modified DESC,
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

    @Query("select count(r.id) from Renter r where r.property.id = :propertyId and r.status = 'ACTIVE'")
    Long getCountByPropertyIdAndUserId(Long propertyId, Long userId);

    @QueryHints(value = {
            @QueryHint(name = HibernateHints.HINT_FETCH_SIZE, value = "500"),
            @QueryHint(name = HibernateHints.HINT_READ_ONLY, value = "true")
    })
    @Query("SELECT r FROM Renter r WHERE r.user.id = :userId")
    Stream<Renter> streamByUserId(Long userId);

    Optional<Renter> findByUserIdAndFirestoreKey(Long userId, String key);
}
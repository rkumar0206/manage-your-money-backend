package com.rtb.manageyourmoneybackend.renters.repository;

import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
import com.rtb.manageyourmoneybackend.renters.models.PropertyRevenueProjection;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Repository
public interface RenterPaymentRepository extends JpaRepository<RenterPayment, Long> {

    List<RenterPayment> findByRenterIdOrderByCreatedDesc(Long renterId);

    Optional<RenterPayment> findByIdAndUserId(Long id, Long userId);

    Optional<RenterPayment> findTopByRenterIdOrderByCreatedDesc(Long renterId);

    @Query(
            """
                    select rp.firestoreKey from RenterPayment rp where rp.renter.property.id = :propertyId and rp.user.id = :userId
                    """
    )
    List<String> findFirestoreKeyByPropertyIdAndUserId(Long propertyId, Long userId);

    @Query(
            """
                    select rp.firestoreKey from RenterPayment rp where rp.renter.id = :renterId and rp.user.id = :userId
                    """
    )
    List<String> findFirestoreKeyByRenterIdAndUserId(Long renterId, Long userId);


    @Query("select sum(rp.amountPaid) from RenterPayment rp where rp.renter.id = :renterId")
    BigDecimal getTotalPaymentAmountByRenterId(Long renterId);

    // --- UPDATED QUERIES based on new Entity fields ---

    @Query("""
                SELECT rp FROM RenterPayment rp 
                WHERE rp.renter.id = :renterId 
                  AND rp.billPeriodType = :billPeriodType 
                  AND rp.fromMonth = :fromMonth 
                  AND rp.fromYear = :fromYear 
                  AND rp.toMonth = :toMonth 
                  AND rp.toYear = :toYear
            """)
    Optional<RenterPayment> findDuplicateMonthPayment(
            @Param("renterId") Long renterId,
            @Param("billPeriodType") BillPeriodType billPeriodType,
            @Param("fromMonth") Integer fromMonth,
            @Param("fromYear") Integer fromYear,
            @Param("toMonth") Integer toMonth,
            @Param("toYear") Integer toYear
    );

    @Query("""
                SELECT rp FROM RenterPayment rp 
                WHERE rp.renter.id = :renterId 
                  AND rp.billPeriodType = :billPeriodType 
                  AND rp.fromDate = :fromDate 
                  AND rp.toDate = :toDate
            """)
    Optional<RenterPayment> findDuplicateDatePayment(
            @Param("renterId") Long renterId,
            @Param("billPeriodType") BillPeriodType billPeriodType,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query("""
                SELECT rp FROM RenterPayment rp 
                WHERE rp.renter.id = :renterId 
                  AND rp.created < :currentCreated 
                ORDER BY rp.created DESC
            """)
    List<RenterPayment> findPaymentsBeforeDate(
            @Param("renterId") Long renterId,
            @Param("currentCreated") Instant currentCreated,
            Pageable pageable
    );

    @Query("""
                SELECT rp.renter.property.id AS propertyId, SUM(rp.amountPaid) AS totalRevenue
                FROM RenterPayment rp
                WHERE rp.user.id = :userId
                  AND rp.created >= :fromDate
                  AND rp.created <= :toDate
                GROUP BY rp.renter.property.id
            """)
    List<PropertyRevenueProjection> sumRevenueByProperty(
            @Param("userId") Long userId,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query("""
        SELECT (rp.amountPaid - rp.netDemand) 
        FROM RenterPayment rp 
        WHERE rp.renter.id = :renterId 
        ORDER BY rp.created DESC
    """)
    List<BigDecimal> getLatestPaymentBalance(@Param("renterId") Long renterId, Pageable pageable);

    @QueryHints(value = {
            @QueryHint(name = HibernateHints.HINT_FETCH_SIZE, value = "500"),
            @QueryHint(name = HibernateHints.HINT_READ_ONLY, value = "true")
    })
    @Query("SELECT rp FROM RenterPayment rp WHERE rp.user.id = :userId")
    Stream<RenterPayment> streamByUserId(Long userId);
}
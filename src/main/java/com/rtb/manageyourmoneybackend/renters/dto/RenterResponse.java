package com.rtb.manageyourmoneybackend.renters.dto;

import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RenterResponse {
    private Long id;
    private Long propertyId;
    private String propertyName;

    private String name;
    private String mobileNumber;
    private String emailId;
    private String roomNumber;
    private String occupation;
    private Integer noOfFamilyMembers;

    private String renterId;
    private String status;
    private String imageUrl;

    private List<Renter.RenterDocument> documents;

    private BigDecimal dueOrAdvanceAmount;
    private Instant lastPaymentDate;
    private BigDecimal totalPaymentAmount;

    private Instant created;
    private Instant modified;
}
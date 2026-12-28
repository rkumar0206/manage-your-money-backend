package com.rtb.manageyourmoneybackend.renters.dto;

import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.enums.RenterStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RenterRequest {

    @NotNull(message = "Property ID is required")
    private Long propertyId;

    @NotBlank(message = "Name is required")
    @Size(min = 3, message = "Name should be at least 3 characters long")
    private String name;

    @NotBlank(message = "Mobile Number is required")
    private String mobileNumber;
    private String emailId;
    @NotBlank(message = "Room number is required")
    private String roomNumber;
    private String occupation;
    private Integer noOfFamilyMembers;
    private String imageUrl;

    private RenterStatus status;

    private List<Renter.RenterDocument> documents;
}
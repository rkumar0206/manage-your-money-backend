package com.rtb.manageyourmoneybackend.firebase.models.renter;

import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreCollection;
import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreId;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@FirestoreCollection("Renters")
public class RenterItem {

    @FirestoreId
    private String key;
    private String propertyKey;

    public String address;
    public double dueOrAdvanceAmount;
    public String emailId;
    public String imageUrl;
    public String mobileNumber;
    public long modified;
    public String name;
    public int noOfFamilyMembers;
    public String occupation;
    public String otherDocumentName;
    public String otherDocumentNumber;
    public List<Renter.RenterDocument> documents;
    public String renterId;
    public String renterPassword;
    public String roomNumber;
    public String status;
    public boolean supportingDocAdded;
    public Object supportingDocument;
    public String synced;
    public long timeStamp;
    public String uid;
}

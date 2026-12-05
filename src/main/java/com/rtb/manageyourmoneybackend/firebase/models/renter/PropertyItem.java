package com.rtb.manageyourmoneybackend.firebase.models.renter;

import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreCollection;
import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreId;
import jakarta.persistence.Column;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@FirestoreCollection("Properties")
public class PropertyItem {

    @FirestoreId
    public String key;

    public String name;
    public String address;
    public Instant created;
    public Instant modified;
    public String uid;

}

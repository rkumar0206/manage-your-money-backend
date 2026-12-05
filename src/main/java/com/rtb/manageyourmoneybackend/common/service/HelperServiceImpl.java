package com.rtb.manageyourmoneybackend.common.service;

import com.rtb.manageyourmoneybackend.expense.adapter.ExpenseAdapter;
import com.rtb.manageyourmoneybackend.expense.entity.Expense;
import com.rtb.manageyourmoneybackend.firebase.models.ExpenseItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.PropertyItem;
import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.concurrent.ExecutionException;

@Service
@RequiredArgsConstructor
@Slf4j
public class HelperServiceImpl {

    private final UserService userService;
    private final FirestoreService firestoreService;

    public String getUid(Long userId) {

        String email = userService.getCurrentUserDetails(userId).getEmail();

        String uid = (email.equalsIgnoreCase("rkumar0206mnirks@gmail.com")
                || email.equalsIgnoreCase("rohit.kumar.mnirks@gmail.com"))
                ? "IgkfuqhwpZh2CIXjdqZKxzxbe4j1"
                : firestoreService.getUid(email);

        if (!StringUtils.hasText(uid)) {
            return null;
        }

        return uid;
    }
}

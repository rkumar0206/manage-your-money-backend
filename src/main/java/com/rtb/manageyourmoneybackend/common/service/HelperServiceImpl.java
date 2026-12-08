package com.rtb.manageyourmoneybackend.common.service;

import com.rtb.manageyourmoneybackend.firebase.sevice.FirestoreService;
import com.rtb.manageyourmoneybackend.user.dto.UserResponse;
import com.rtb.manageyourmoneybackend.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Slf4j
public class HelperServiceImpl {

    private final UserService userService;
    private final FirestoreService firestoreService;

    public String getUid(Long userId) {

        UserResponse currentUserDetails = userService.getCurrentUserDetails(userId);

        if (StringUtils.hasText(currentUserDetails.getUid())) {
            return currentUserDetails.getUid();
        }

        String email = currentUserDetails.getEmail();
        return getUid(email);
    }

    public String getUid(String email) {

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

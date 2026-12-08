package com.rtb.manageyourmoneybackend.user;

import com.rtb.manageyourmoneybackend.common.service.HelperServiceImpl;
import com.rtb.manageyourmoneybackend.common.util.CommonAppUtil;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import com.rtb.manageyourmoneybackend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

@Component
@RequiredArgsConstructor
public class TempServiceToAssignUids implements CommandLineRunner {

    private final UserRepository userRepository;
    private final HelperServiceImpl helperService;

    @Value("${addUid}")
    private boolean addUid;

    @Override
    public void run(String... args) throws Exception {

        if (!addUid) {
            return;
        }

        List<UserEntity> allUsers = userRepository.findAll();

        for (UserEntity user : allUsers) {

            if (user.getUid() == null) {
                String uid = helperService.getUid(user.getEmail());

                if (!StringUtils.hasText(uid)) {
                    user.setUid(CommonAppUtil.generateUid());
                }else {
                    user.setUid(uid);
                }

                userRepository.save(user);
            }
        }

    }
}

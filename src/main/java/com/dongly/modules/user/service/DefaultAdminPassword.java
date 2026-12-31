package com.dongly.modules.user.service;

import com.dongly.modules.user.entity.User;
import com.dongly.modules.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Cảnh báo khi tài khoản quản trị vẫn dùng mật khẩu mặc định công khai trong migration V3.
 */
@Slf4j
@Component
public class DefaultAdminPassword implements ApplicationRunner {

    /** Trùng với giá trị đã nạp ở V3__seed_auth_roles_permissions.sql. */
    private static final String SEEDED_HASH = "$2a$12$3SZ83askNMehOtF1FIc1GOqjqHIZQDs/XOU.v5OJ6IEcQXqkKDBu2";

    private final UserRepository userRepository;

    public DefaultAdminPassword(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public static boolean isUsedBy(User user) {
        return SEEDED_HASH.equals(user.getPasswordHash());
    }

    @Override
    public void run(ApplicationArguments args) {
        userRepository.findByUsername("admin")
                .filter(DefaultAdminPassword::isUsedBy)
                .ifPresent(user -> log.warn(
                        "CẢNH BÁO AN NINH: tài khoản 'admin' vẫn dùng mật khẩu mặc định. Hãy đăng nhập trang quản trị và đổi ngay."));
    }
}

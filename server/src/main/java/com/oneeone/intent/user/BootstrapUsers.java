package com.oneeone.intent.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BootstrapUsers implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapUsers.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminPassword;
    private final String demoUsername;
    private final String demoPassword;

    public BootstrapUsers(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.admin.username:admin}") String adminUsername,
            @Value("${app.bootstrap.admin.password:admin123}") String adminPassword,
            @Value("${app.bootstrap.demo.username:user}") String demoUsername,
            @Value("${app.bootstrap.demo.password:user123}") String demoPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.demoUsername = demoUsername;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createIfMissing(adminUsername, adminPassword, Role.ADMIN);
        createIfMissing(demoUsername, demoPassword, Role.USER);
    }

    private void createIfMissing(String username, String password, Role role) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            log.info("跳过内置 {} 账号创建：未显式提供用户名或密码（生产环境预期行为）", role);
            return;
        }
        if (userRepository.existsByUsername(username)) {
            return;
        }
        userRepository.save(new User(username, passwordEncoder.encode(password), role));
        log.info("已创建内置账号 {} (角色: {})", username, role);
    }
}

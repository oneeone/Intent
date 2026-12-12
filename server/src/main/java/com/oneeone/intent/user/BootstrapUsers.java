package com.oneeone.intent.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Component
public class BootstrapUsers implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapUsers.class);

    /** 仅允许出现在 dev/test 的演示密码；生产环境即使显式配置也会被拒绝。 */
    private static final Set<String> DEMO_PASSWORDS = Set.of("admin123", "user123");
    private static final int MIN_PROD_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final String adminUsername;
    private final String adminPassword;
    private final String demoUsername;
    private final String demoPassword;

    public BootstrapUsers(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment,
            @Value("${app.bootstrap.admin.username:}") String adminUsername,
            @Value("${app.bootstrap.admin.password:}") String adminPassword,
            @Value("${app.bootstrap.demo.username:}") String demoUsername,
            @Value("${app.bootstrap.demo.password:}") String demoPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.demoUsername = demoUsername;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        createIfMissing(adminUsername, adminPassword, Role.ADMIN, isProd);
        createIfMissing(demoUsername, demoPassword, Role.USER, isProd);
        if (isProd && !hasText(adminUsername) && !hasText(demoUsername)) {
            log.warn("生产环境未提供内置账号（BOOTSTRAP_* 均为空）：请确认已通过其它方式初始化管理员账号");
        }
    }

    private void createIfMissing(String username, String password, Role role, boolean isProd) {
        boolean hasUsername = hasText(username);
        boolean hasPassword = hasText(password);
        if (!hasUsername && !hasPassword) {
            log.info("跳过内置 {} 账号创建：未显式提供用户名和密码", role);
            return;
        }
        if (hasUsername != hasPassword) {
            throw new IllegalStateException(
                    "内置 " + role + " 账号配置不完整：用户名和密码必须同时提供或同时留空");
        }
        if (isProd) {
            if (DEMO_PASSWORDS.contains(password)) {
                throw new IllegalStateException(
                        "禁止在生产环境使用演示密码创建内置 " + role + " 账号，请设置强密码");
            }
            if (password.length() < MIN_PROD_PASSWORD_LENGTH) {
                throw new IllegalStateException(
                        "生产环境内置 " + role + " 账号密码长度至少为 " + MIN_PROD_PASSWORD_LENGTH + " 位");
            }
        }
        if (userRepository.existsByUsername(username)) {
            return;
        }
        userRepository.save(new User(username, passwordEncoder.encode(password), role));
        log.info("已创建内置账号 {} (角色: {})", username, role);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

package com.oneeone.intent;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 配置层防回归：JWT 密钥与 demo 账号只允许出现在 dev/test profile，
 * 基础配置与生产配置必须在漏配环境变量时 fail closed。
 *
 * <p>这里断言解析后的配置值而不是原始文本，避免注释中的示例值造成误判。
 */
class SecurityConfigProfileTest {
    @Test
    void baseConfigHasNoJwtSecretOrDemoAccounts() {
        Map<String, Object> base = load("src/main/resources/application.yml");

        assertEquals("${JWT_SECRET:}", value(base, "app", "jwt", "secret"),
                "基础配置不应提供 JWT 默认密钥");
        assertEquals("${BOOTSTRAP_ADMIN_USERNAME:}",
                value(base, "app", "bootstrap", "admin", "username"),
                "基础配置不应提供管理员用户名默认值");
        assertEquals("${BOOTSTRAP_ADMIN_PASSWORD:}",
                value(base, "app", "bootstrap", "admin", "password"),
                "基础配置不应提供管理员密码默认值");
        assertEquals("${BOOTSTRAP_DEMO_USERNAME:}",
                value(base, "app", "bootstrap", "demo", "username"),
                "基础配置不应提供演示用户名默认值");
        assertEquals("${BOOTSTRAP_DEMO_PASSWORD:}",
                value(base, "app", "bootstrap", "demo", "password"),
                "基础配置不应提供演示密码默认值");
    }

    @Test
    void prodConfigRequiresExplicitSecretAndAccounts() {
        Map<String, Object> prod = load("src/main/resources/application-prod.yml");

        assertEquals("${JWT_SECRET}", value(prod, "app", "jwt", "secret"),
                "生产配置必须要求显式 JWT_SECRET，且不允许默认值");
        assertEquals("${BOOTSTRAP_ADMIN_USERNAME:}",
                value(prod, "app", "bootstrap", "admin", "username"));
        assertEquals("${BOOTSTRAP_ADMIN_PASSWORD:}",
                value(prod, "app", "bootstrap", "admin", "password"));
        assertEquals("${BOOTSTRAP_DEMO_USERNAME:}",
                value(prod, "app", "bootstrap", "demo", "username"));
        assertEquals("${BOOTSTRAP_DEMO_PASSWORD:}",
                value(prod, "app", "bootstrap", "demo", "password"));
    }

    @Test
    void devAndTestProfilesOwnTheLocalOnlyDefaults() {
        Map<String, Object> dev = load("src/main/resources/application-dev.yml");
        String devSecret = String.valueOf(value(dev, "app", "jwt", "secret"));
        assertTrue(devSecret.contains("dev-only-"), "dev 密钥必须显式标记为仅开发使用");
        assertEquals("${BOOTSTRAP_ADMIN_USERNAME:admin}",
                value(dev, "app", "bootstrap", "admin", "username"));
        assertEquals("${BOOTSTRAP_ADMIN_PASSWORD:admin123}",
                value(dev, "app", "bootstrap", "admin", "password"));
        assertEquals("${BOOTSTRAP_DEMO_USERNAME:user}",
                value(dev, "app", "bootstrap", "demo", "username"));
        assertEquals("${BOOTSTRAP_DEMO_PASSWORD:user123}",
                value(dev, "app", "bootstrap", "demo", "password"));

        Map<String, Object> test = load("src/test/resources/application-test.yml");
        assertTrue(String.valueOf(value(test, "app", "jwt", "secret")).contains("test-secret-key"));
        assertEquals("admin123", value(test, "app", "bootstrap", "admin", "password"));
    }

    @Test
    void demoPasswordIsNotUsedOutsideDevAndTest() {
        String baseSecret = String.valueOf(value(load("src/main/resources/application.yml"), "app", "jwt", "secret"));
        assertFalse(baseSecret.contains("admin123"));
    }

    @SuppressWarnings("unchecked")
    private static Object value(Map<String, Object> root, String... path) {
        Object current = root;
        for (String key : path) {
            current = ((Map<String, Object>) current).get(key);
        }
        return current;
    }

    private static Map<String, Object> load(String relativePath) {
        Path path = locate(relativePath);
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return new Yaml().load(reader);
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取配置: " + path, exception);
        }
    }

    private static Path locate(String relativePath) {
        List<Path> candidates = List.of(Path.of(relativePath), Path.of("server", relativePath));
        return candidates.stream()
                .filter(Files::exists)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "找不到 " + relativePath + "，请在 server 模块或仓库根目录运行测试"));
    }
}

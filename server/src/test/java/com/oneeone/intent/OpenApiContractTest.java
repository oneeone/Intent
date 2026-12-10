package com.oneeone.intent;

import com.oneeone.intent.api.ErrorCode;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 校验 OpenAPI 契约与后端实际鉴权行为保持一致：
 * auth 接口、BearerAuth、401/403/409 响应与错误码枚举必须同步。
 *
 * <p>契约文件位于仓库根目录 {@code contracts/openapi/intent-api.yaml}，
 * 测试从 {@code server} 模块目录运行时通过 {@code ../contracts} 定位。
 */
class OpenApiContractTest {
    private static final Map<String, Object> ROOT = loadOpenApi();

    @Test
    void declaresBearerAuthSecurityScheme() {
        Map<String, Object> scheme = map(map(ROOT.get("components")).get("securitySchemes"))
                .entrySet().stream()
                .filter(entry -> "bearerAuth".equals(entry.getKey()))
                .map(Map.Entry::getValue)
                .map(OpenApiContractTest::map)
                .findFirst()
                .orElseThrow(() -> new AssertionError("OpenAPI 缺少 bearerAuth securityScheme"));

        assertEquals("http", scheme.get("type"));
        assertEquals("bearer", scheme.get("scheme"));
        assertEquals("JWT", scheme.get("bearerFormat"));
        assertFalse(list(ROOT.get("security")).isEmpty(), "根级 security 应要求 bearerAuth");
    }

    @Test
    void documentsAuthEndpoints() {
        Map<String, Object> paths = map(ROOT.get("paths"));

        Map<String, Object> register = operation(paths, "/api/v1/auth/register", "post");
        assertEquals(List.of(), register.get("security"), "注册接口应公开访问");
        assertTrue(map(register.get("responses")).containsKey("409"), "注册接口应声明 409 冲突");

        Map<String, Object> login = operation(paths, "/api/v1/auth/login", "post");
        assertEquals(List.of(), login.get("security"), "登录接口应公开访问");
        assertTrue(map(login.get("responses")).containsKey("401"), "登录接口应声明 401");

        Map<String, Object> users = operation(paths, "/api/v1/auth/users", "get");
        Map<String, Object> usersResponses = map(users.get("responses"));
        assertTrue(usersResponses.containsKey("401"), "用户列表应声明 401");
        assertTrue(usersResponses.containsKey("403"), "用户列表应声明 403（仅管理员）");
    }

    @Test
    void protectedBusinessEndpointsDeclareUnauthorized() {
        Map<String, Object> paths = map(ROOT.get("paths"));

        for (Map.Entry<String, Map<String, Map<String, Object>>> path : operations(paths).entrySet()) {
            for (Map.Entry<String, Map<String, Object>> operation : path.getValue().entrySet()) {
                Map<String, Object> definition = operation.getValue();
                boolean isPublic = definition.get("security") instanceof List<?> security && security.isEmpty();
                if (isPublic) {
                    continue;
                }
                assertTrue(
                        map(definition.get("responses")).containsKey("401"),
                        path.getKey() + " " + operation.getKey() + " 应声明 401 响应");
            }
        }
    }

    @Test
    void errorCodeEnumMatchesServerErrorCodes() {
        Map<String, Object> apiError = map(map(map(ROOT.get("components")).get("schemas")).get("ApiError"));
        Map<String, Object> codeProperty = map(map(apiError.get("properties")).get("code"));
        List<String> documentedCodes = list(codeProperty.get("enum")).stream()
                .map(String::valueOf)
                .toList();

        for (ErrorCode errorCode : ErrorCode.values()) {
            assertTrue(
                    documentedCodes.contains(errorCode.name()),
                    "OpenAPI ApiError.code 缺少服务端错误码 " + errorCode.name());
        }
        assertTrue(documentedCodes.contains("UNAUTHORIZED"));
        assertTrue(documentedCodes.contains("INVALID_CREDENTIALS"));
        assertTrue(documentedCodes.contains("FORBIDDEN"));
        assertTrue(documentedCodes.contains("USER_ALREADY_EXISTS"));
    }

    private static Map<String, Object> operation(Map<String, Object> paths, String path, String method) {
        Object pathItem = paths.get(path);
        assertNotNull(pathItem, "OpenAPI 缺少路径 " + path);
        Object definition = map(pathItem).get(method);
        assertNotNull(definition, "OpenAPI 缺少 " + method.toUpperCase() + " " + path);
        return map(definition);
    }

    /** 收集所有 path + method，便于遍历；忽略 parameters 等非操作字段。 */
    private static Map<String, Map<String, Map<String, Object>>> operations(Map<String, Object> paths) {
        Map<String, Map<String, Map<String, Object>>> result = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, Object> path : paths.entrySet()) {
            Map<String, Map<String, Object>> methods = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, Object> method : map(path.getValue()).entrySet()) {
                if (List.of("get", "post", "put", "patch", "delete").contains(method.getKey())) {
                    methods.put(method.getKey(), map(method.getValue()));
                }
            }
            result.put(path.getKey(), methods);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return (List<Object>) value;
    }

    private static Map<String, Object> loadOpenApi() {
        Path path = locateOpenApi();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return map(new Yaml().load(reader));
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取 OpenAPI 契约: " + path, exception);
        }
    }

    private static Path locateOpenApi() {
        List<Path> candidates = List.of(
                Path.of("..", "contracts", "openapi", "intent-api.yaml"),
                Path.of("contracts", "openapi", "intent-api.yaml"));
        return candidates.stream()
                .filter(Files::exists)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "找不到 contracts/openapi/intent-api.yaml，请在 server 模块或仓库根目录运行测试"));
    }
}

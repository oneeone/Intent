package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oneeone.intent.api.ApiModels.ClassifyNotificationRequest;
import com.oneeone.intent.api.ApiModels.CompileRuleRequest;
import com.oneeone.intent.api.ErrorCode;
import com.oneeone.intent.service.ClassificationService;
import com.oneeone.intent.service.RuleCompilationService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static com.oneeone.intent.gateway.ModelTaskType.NOTIFICATION_CLASSIFICATION;
import static org.junit.jupiter.api.Assertions.*;

class LocalModelGatewayTest {
    private static final String OTP = """
            {"category":"OTP","risk":"HIGH","confidence":"HIGH","suggestedAction":"PROTECT","reasonCode":"OTP_PROTECTED"}
            """;
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;
    private int port;
    private volatile String body;
    private volatile int status = 200;
    private volatile JsonNode received;
    private volatile boolean slow;

    @BeforeEach
    void listen() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        body = envelope(OTP);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                received = mapper.readTree(exchange.getRequestBody());
                if (slow) {
                    try {
                        Thread.sleep(300);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (status == 302) exchange.getResponseHeaders().set("Location", "/v1/chat/completions");
                byte[] reply = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, reply.length);
                exchange.getResponseBody().write(reply);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String envelope(String content) {
        var root = mapper.createObjectNode();
        root.putArray("choices").addObject().putObject("message").put("content", content);
        return root.toString();
    }

    private ModelGateway configured(boolean mock, boolean local) {
        return new ModelGatewayConfig().modelGateway(mapper, mock, local, port, "test-llm:1",
                3, 5000, 3000, true, 60000, 16);
    }

    private ModelTask task() {
        return new ModelTask(NOTIFICATION_CLASSIFICATION, mapper.createObjectNode()
                .put("content", "[OTP]").put("eventId", "private-marker"), "request-marker");
    }

    @Test
    void requiresTwoExplicitSwitches() {
        assertEquals("mock", configured(true, true).complete(task()).profile().provider());
        assertFalse(configured(false, false).health().available());
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, assertThrows(ModelGatewayException.class,
                () -> configured(false, false).complete(task())).getErrorCode());
        assertEquals(0, requests.get());
        assertThrows(IllegalArgumentException.class, () -> new LocalModelGateway(mapper, 0, "name", 1000));
        assertThrows(IllegalArgumentException.class, () -> new LocalModelGateway(mapper, port, "", 1000));
    }

    @Test
    void servicesUseSeparatePromptsAndOnlyRequiredInput() {
        var gateway = configured(false, true);
        assertFalse(gateway.health().available());
        var validator = new ModelOutputValidator();
        var classification = new ClassificationService(gateway, validator, mapper).classify(
                new ClassifyNotificationRequest("evt-secret", "app.secret", "优惠", "[OTP]", "secret"));
        assertEquals("OTP_PROTECTED", classification.reasonCode());
        assertEquals("local", classification.modelProfile().provider());
        assertEquals("test-llm:1", received.path("model").asText());
        assertFalse(received.toString().contains("secret"));
        String classifyPrompt = received.at("/messages/0/content").asText();
        assertTrue(gateway.health().available());

        body = envelope("""
                {"name":"促销","keywords":["促销"],"action":"ARCHIVE","priority":50,
                 "confidence":"MEDIUM","requiresConfirmation":true}
                """);
        var result = new RuleCompilationService(gateway, validator, mapper)
                .compile(new CompileRuleRequest("促销收起来", "zh-CN"));
        assertTrue(result.draft().requiresConfirmation());
        assertFalse(result.warnings().getFirst().contains("Mock"));
        assertEquals("local-json-v1", result.modelProfile().promptVersion());
        assertNotEquals(classifyPrompt, received.at("/messages/0/content").asText());
        assertTrue(received.at("/messages/1/content").asText().contains("促销收起来"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not JSON", "{}", "{\"choices\":[]}", "null", "{} {}"})
    void rejectsMalformedTransport(String invalid) {
        body = invalid;
        var gateway = configured(false, true);
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID,
                assertThrows(ModelGatewayException.class, () -> gateway.complete(task())).getErrorCode());
        assertFalse(gateway.health().available());
    }

    @Test
    void sizeLimitAndDuplicateKeys() {
        var gateway = configured(false, true);
        body = envelope("x".repeat(32769));
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task())).getErrorCode());
        body = envelope(OTP.replace("{", "{\"risk\":\"LOW\","));
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task())).getErrorCode());
    }

    @Test
    void invalidResultIsNotCachedAndRecoveryIsVisible() {
        var gateway = configured(false, true);
        body = envelope(OTP.replace("PROTECT\"", "ARCHIVE\""));
        var error = assertThrows(ModelGatewayException.class, () -> gateway.complete(task()));
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, error.getErrorCode());
        assertFalse(gateway.health().available());
        body = envelope(OTP);
        gateway.complete(task());
        gateway.complete(task());
        assertEquals(2, requests.get());
        assertTrue(gateway.health().available());
        assertFalse(received.toString().contains("marker"));
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 429, 503})
    void refusesRedirectAndHidesUpstreamDetails(int code) {
        status = code;
        body = "private-marker";
        var gateway = configured(false, true);
        var error = assertThrows(ModelGatewayException.class, () -> gateway.complete(task()));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, error.getErrorCode());
        assertFalse(error.getMessage().contains(body));
        assertEquals(1, requests.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"[OTP]", "[BANK_CARD]", "[amount]"})
    void ordinarySuggestionCannotOverrideRedactedMarker(String marker) {
        var gateway = configured(false, true);
        body = envelope("""
                {"category":"PROMOTION","risk":"LOW","confidence":"HIGH","suggestedAction":"ARCHIVE","reasonCode":"PROMOTION"}
                """);
        var input = mapper.createObjectNode().put("title", "优惠").put("content", marker);
        var task = new ModelTask(NOTIFICATION_CLASSIFICATION, input, "id");
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task)).getErrorCode());
    }

    @Test
    void rulesNeedConfirmationAndAtLeastOneCondition() {
        var gateway = configured(false, true);
        var service = new RuleCompilationService(gateway, new ModelOutputValidator(), mapper);
        String valid = """
                {"name":"促销","keywords":["促销"],"action":"ARCHIVE","priority":50,"confidence":"HIGH","requiresConfirmation":true}
                """;
        for (String invalid : new String[]{valid.replace("true", "false"), valid.replace("[\"促销\"]", "[]")}) {
            body = envelope(invalid);
            assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, assertThrows(ModelGatewayException.class,
                    () -> service.compile(new CompileRuleRequest("收纳促销", "zh-CN"))).getErrorCode());
        }
    }

    @Test
    void slowReplyTimesOut() {
        slow = true;
        var gateway = new LocalModelGateway(mapper, port, "test-llm", 50);
        assertEquals(ErrorCode.MODEL_TIMEOUT, assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task())).getErrorCode());
        assertFalse(gateway.health().available());
    }
}

package com.oneeone.intent;

import com.oneeone.intent.web.GlobalExceptionHandler;
import com.oneeone.intent.web.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class ReleaseLoggingTest {
    @Test
    void logsOnlyOperationStatusAndTiming(CapturedOutput output) throws Exception {
        var request = new MockHttpServletRequest();
        request.setServletPath("/api/v1/notifications/classify");
        request.addHeader("X-Request-Id", "bad id\nsecret-marker");
        request.addHeader("Authorization", "Bearer secret-marker");
        request.setContent("secret-marker".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var response = new MockHttpServletResponse();
        new RequestIdFilter().doFilter(request, response, (req, res) -> {
            assertEquals(response.getHeader("X-Request-Id"), MDC.get("requestId"));
            new GlobalExceptionHandler().unexpected(new IllegalStateException("secret-marker"));
            response.setStatus(500);
        });
        assertTrue(response.getHeader("X-Request-Id").matches("[a-f0-9-]{36}"));
        assertNull(MDC.get("requestId"));
        assertTrue(output.getAll().contains("operation=classify status=500 elapsedMs="));
        assertFalse(output.getAll().contains("secret-marker"));
    }
}

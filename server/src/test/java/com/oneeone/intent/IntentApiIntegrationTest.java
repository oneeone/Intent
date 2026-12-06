package com.oneeone.intent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class IntentApiIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReportsMockMode() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.mockMode").value(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    void otpClassificationAlwaysProtects() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/classify")
                        .header("X-Request-Id", "test-request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "evt-1",
                                  "packageName": "com.example.bank",
                                  "title": "安全验证",
                                  "content": "您的验证码为 [OTP]"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "test-request"))
                .andExpect(jsonPath("$.category").value("OTP"))
                .andExpect(jsonPath("$.risk").value("HIGH"))
                .andExpect(jsonPath("$.suggestedAction").value("PROTECT"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void invalidRequestUsesStableErrorShape() throws Exception {
        mockMvc.perform(post("/api/v1/rules/compile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"\",\"locale\":\"zh-CN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }
}

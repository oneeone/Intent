package com.oneeone.intent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IntentApiIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReportsMockMode() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.mockMode").value(true))
                .andExpect(jsonPath("$.schemaVersion").value("1.0"));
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
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.requestId").value("test-request"))
                .andExpect(jsonPath("$.data.category").value("OTP"))
                .andExpect(jsonPath("$.data.risk").value("HIGH"))
                .andExpect(jsonPath("$.data.suggestedAction").value("PROTECT"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void compileRuleReturnsConfirmableDraft() throws Exception {
        mockMvc.perform(post("/api/v1/rules/compile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "text": "验证码通知请重点提醒我",
                                  "locale": "zh-CN"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.draft.requiresConfirmation").value(true))
                .andExpect(jsonPath("$.data.draft.action").value("ALERT"))
                .andExpect(jsonPath("$.data.draft.timeWindow").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.draft.exceptions").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.draft.categories[0]").value("OTP"))
                .andExpect(jsonPath("$.data.draft.keywords[0]").value("验证码"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void humanMessageClassificationAlerts() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/classify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "evt-2",
                                  "packageName": "com.example.chat",
                                  "title": "新消息",
                                  "content": "对方发来一条私聊"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("HUMAN_MESSAGE"))
                .andExpect(jsonPath("$.data.suggestedAction").value("ALERT"))
                .andExpect(jsonPath("$.data.reasonCode").value("HUMAN_MESSAGE"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void refundFinanceClassificationProtects() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/classify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "evt-3",
                                  "packageName": "com.example.bank",
                                  "title": "退款到账",
                                  "content": "您的退款 [amount] 已原路退回"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("FINANCE"))
                .andExpect(jsonPath("$.data.risk").value("CRITICAL"))
                .andExpect(jsonPath("$.data.suggestedAction").value("PROTECT"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void logisticsMessageStillClassifiesAsLogistics() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/classify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "evt-4",
                                  "packageName": "com.example.delivery",
                                  "title": "包裹状态更新",
                                  "content": "您的包裹已到达配送站，点击查看物流消息"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("LOGISTICS"))
                .andExpect(jsonPath("$.data.suggestedAction").value("ARCHIVE"))
                .andExpect(jsonPath("$.data.reasonCode").value("LOGISTICS"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void promotionMessageStillClassifiesAsPromotion() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/classify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId": "evt-5",
                                  "packageName": "com.example.shop",
                                  "title": "限时优惠",
                                  "content": "您有一张满减券，查看优惠消息"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("PROMOTION"))
                .andExpect(jsonPath("$.data.suggestedAction").value("ARCHIVE"))
                .andExpect(jsonPath("$.data.reasonCode").value("PROMOTION"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void invalidRequestUsesStableErrorShape() throws Exception {
        mockMvc.perform(post("/api/v1/rules/compile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"\",\"locale\":\"zh-CN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.details.text").isNotEmpty());
    }
}

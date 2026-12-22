package com.oneeone.intent;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"intent.rate-limit.capacity=1", "intent.rate-limit.refill-per-second=0.01"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RateLimitIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "USER")
    void exhaustedCompileBucketDoesNotBlockClassification() throws Exception {
        String rule = """
                {"text":"归档促销通知","locale":"zh-CN"}
                """;
        mockMvc.perform(post("/api/v1/rules/compile").contentType(MediaType.APPLICATION_JSON).content(rule))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/rules/compile").contentType(MediaType.APPLICATION_JSON).content(rule))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        mockMvc.perform(post("/api/v1/notifications/classify").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"evt-1","packageName":"com.example.bank","title":"安全验证","content":"验证码 [OTP]"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.suggestedAction").value("PROTECT"));
    }
}

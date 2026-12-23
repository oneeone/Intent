package com.oneeone.intent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oneeone.intent.api.ErrorCode;
import com.oneeone.intent.gateway.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "intent.rate-limit.capacity=30")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@WithMockUser
class CloudFallbackTest {
    @TestConfiguration
    static class Faults {
        @Bean
        @Primary
        ModelGateway scripted(ObjectMapper mapper) {
            return new MockModelGateway(mapper) {
                @Override
                public ModelResult complete(ModelTask task) {
                    return switch (task.requestId()) {
                        case "MODEL_TIMEOUT", "SERVICE_UNAVAILABLE" ->
                                throw new ModelGatewayException(ErrorCode.valueOf(task.requestId()), "private-marker");
                        case "MODEL_OUTPUT_INVALID" -> new ModelResult(
                                mapper.createObjectNode().put("invalid", "private-marker"), null, 0);
                        default -> super.complete(task);
                    };
                }
            };
        }
    }

    @Autowired MockMvc mvc;

    @ParameterizedTest
    @CsvSource({
            "rules/compile, MODEL_TIMEOUT, 504",
            "rules/compile, MODEL_OUTPUT_INVALID, 502",
            "rules/compile, SERVICE_UNAVAILABLE, 503",
            "notifications/classify, MODEL_TIMEOUT, 504",
            "notifications/classify, MODEL_OUTPUT_INVALID, 502",
            "notifications/classify, SERVICE_UNAVAILABLE, 503"
    })
    void failClosedThenRecover(String route, String code, int statusCode) throws Exception {
        boolean compile = route.equals("rules/compile");
        String payload = compile
                ? """
                  {"text":"验证码请提醒我","locale":"zh-CN"}
                  """
                : """
                  {"eventId":"evt","packageName":"example.demo","title":"促销","content":"一次性密码"}
                  """;
        String path = "/api/v1/" + route;
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("X-Request-Id", code))
                .andExpect(status().is(statusCode))
                .andExpect(header().string("X-Request-Id", code))
                .andExpect(jsonPath("$.requestId").value(code))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(ErrorCode.valueOf(code).getDefaultMessage()))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(content().string(not(containsString("private-marker"))));

        var recovered = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.modelProfile.modelId").value("intent-mock-1"))
                .andExpect(jsonPath("$.data.modelProfile.promptVersion").value("prompt-v1"))
                .andExpect(jsonPath("$.data.modelProfile.schemaVersion").value("1.0"));
        if (compile) {
            recovered.andExpect(jsonPath("$.data.draft.requiresConfirmation").value(true));
        } else {
            recovered.andExpect(jsonPath("$.data.suggestedAction").value("PROTECT"))
                    .andExpect(jsonPath("$.data.reasonCode").value("OTP_PROTECTED"));
        }
    }
}

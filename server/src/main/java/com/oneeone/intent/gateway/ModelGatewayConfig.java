package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 默认 Mock。只有显式关闭 Mock 并启用本机接入时才允许调用回环模型。 */
@Configuration
public class ModelGatewayConfig {

    @Bean
    public ModelGateway modelGateway(
            ObjectMapper objectMapper,
            @Value("${intent.mock-mode:true}") boolean mockMode,
            @Value("${intent.model.local.enabled:false}") boolean localEnabled,
            @Value("${intent.model.local.port:0}") int localPort,
            @Value("${intent.model.local.id:}") String localModelId,
            @Value("${intent.model.circuit-breaker-failure-threshold:3}") int failureThreshold,
            @Value("${intent.model.circuit-breaker-cooldown-ms:30000}") long cooldownMs,
            @Value("${intent.model.timeout-ms:1500}") long timeoutMs,
            @Value("${intent.model.cache-enabled:true}") boolean cacheEnabled,
            @Value("${intent.model.cache-ttl-ms:60000}") long cacheTtlMs,
            @Value("${intent.model.cache-max-entries:256}") int cacheMaxEntries
    ) {
        ModelGateway delegate;
        if (mockMode) {
            delegate = new MockModelGateway(objectMapper);
        } else if (localEnabled) {
            delegate = new LocalModelGateway(objectMapper, localPort, localModelId, timeoutMs);
        } else {
            delegate = new UnavailableModelGateway("未启用本机模型");
        }

        // 由内到外：超时 → 缓存 → 熔断，保证失败与慢请求都进入熔断统计，
        // 缓存命中则不触碰下游，也无需等待超时预算。
        ModelGateway gateway = new TimeoutModelGateway(delegate, timeoutMs);
        if (cacheEnabled) {
            gateway = new CachedModelGateway(gateway, cacheTtlMs, cacheMaxEntries);
        }
        return new CircuitBreakerModelGateway(gateway, failureThreshold, cooldownMs);
    }
}

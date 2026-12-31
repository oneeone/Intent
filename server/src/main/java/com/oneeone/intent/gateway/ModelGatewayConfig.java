package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 组装 {@link ModelGateway}。当前只提供两种实现：
 * <ul>
 *   <li>{@code intent.mock-mode=true}：确定性 Mock 模型（首个接入的模型）。</li>
 *   <li>{@code intent.mock-mode=false}：不可用实现，统一返回 {@code SERVICE_UNAVAILABLE}，
 *       直到后续接入真实模型供应商。</li>
 * </ul>
 *
 * <p>无论哪种实现，外层统一套 {@link CircuitBreakerModelGateway}，
 * 保证连续失败达到阈值后进入熔断，冷却期内不再调用下游。
 */
@Configuration
public class ModelGatewayConfig {

    @Bean
    public ModelGateway modelGateway(
            ObjectMapper objectMapper,
            @Value("${intent.mock-mode:true}") boolean mockMode,
            @Value("${intent.model.circuit-breaker-failure-threshold:3}") int failureThreshold,
            @Value("${intent.model.circuit-breaker-cooldown-ms:30000}") long cooldownMs,
            @Value("${intent.model.timeout-ms:1500}") long timeoutMs,
            @Value("${intent.model.cache-enabled:true}") boolean cacheEnabled,
            @Value("${intent.model.cache-ttl-ms:60000}") long cacheTtlMs,
            @Value("${intent.model.cache-max-entries:256}") int cacheMaxEntries
    ) {
        ModelGateway delegate = mockMode
                ? new MockModelGateway(objectMapper)
                : new UnavailableModelGateway("真实模型尚未接入（intent.mock-mode=false）");

        // 由内到外：超时 → 缓存 → 熔断，保证失败与慢请求都进入熔断统计，
        // 缓存命中则不触碰下游，也无需等待超时预算。
        ModelGateway gateway = new TimeoutModelGateway(delegate, timeoutMs);
        if (cacheEnabled) {
            gateway = new CachedModelGateway(gateway, cacheTtlMs, cacheMaxEntries);
        }
        return new CircuitBreakerModelGateway(gateway, failureThreshold, cooldownMs);
    }
}

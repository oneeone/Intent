package com.oneeone.intent.gateway;

import java.util.LinkedHashMap;

/**
 * 缓存装饰器：对确定性输出做进程内缓存，命中时直接返回，避免重复调用模型。
 *
 * <p>缓存键由「任务类型 + 输入 JSON」构成，只有完全一致的输入才会命中；分类请求包含
 * 每次不同的 {@code eventId}，因此天然不会跨事件命中，编译请求（text+locale）可复用结果。
 * 仅缓存成功结果，超时、熔断等失败不会被缓存。缓存有过期时间与容量上限，防止无限增长。
 */
public class CachedModelGateway implements ModelGateway {
    private final ModelGateway delegate;
    private final ModelOutputValidator validator = new ModelOutputValidator();
    private final long ttlMs;
    private final int maxEntries;
    private final LinkedHashMap<String, Entry> cache = new LinkedHashMap<>(16, 0.75f, true);

    public CachedModelGateway(ModelGateway delegate, long ttlMs, int maxEntries) {
        this.delegate = delegate;
        this.ttlMs = ttlMs;
        this.maxEntries = maxEntries;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        String key = task.type().name() + "|" + task.input();
        synchronized (cache) {
            Entry entry = cache.get(key);
            if (entry != null && System.currentTimeMillis() - entry.createdAtMs < ttlMs) {
                return copy(entry.result);
            }
            cache.remove(key);
        }

        // 下游可能阻塞，不持锁等待模型。
        ModelResult result = delegate.complete(task);
        // 服务层校验发生在网关返回之后，不能依赖它来防止缓存非法结果。
        validator.validate(task.type(), result.output());
        if (maxEntries > 0 && ttlMs > 0) {
            synchronized (cache) {
                long now = System.currentTimeMillis();
                if (cache.size() >= maxEntries) {
                    cache.values().removeIf(entry -> now - entry.createdAtMs >= ttlMs);
                }
                cache.put(key, new Entry(copy(result), now));
                if (cache.size() > maxEntries) {
                    cache.pollFirstEntry();
                }
            }
        }
        return result;
    }

    private static ModelResult copy(ModelResult result) {
        return new ModelResult(result.output().deepCopy(), result.profile(), result.latencyMs());
    }

    @Override
    public ModelHealth health() {
        return delegate.health();
    }

    private record Entry(ModelResult result, long createdAtMs) {
    }
}

package com.oneeone.intent.gateway;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 缓存装饰器：对确定性输出做进程内缓存，命中时直接返回，避免重复调用模型。
 *
 * <p>缓存键由「任务类型 + 输入 JSON」构成，只有完全一致的输入才会命中；分类请求包含
 * 每次不同的 {@code eventId}，因此天然不会跨事件命中，编译请求（text+locale）可复用结果。
 * 仅缓存成功结果，超时、熔断等失败不会被缓存。缓存有过期时间与容量上限，防止无限增长。
 */
public class CachedModelGateway implements ModelGateway {
    private final ModelGateway delegate;
    private final long ttlMs;
    private final int maxEntries;
    private final ConcurrentHashMap<String, Entry> cache = new ConcurrentHashMap<>();

    public CachedModelGateway(ModelGateway delegate, long ttlMs, int maxEntries) {
        this.delegate = delegate;
        this.ttlMs = ttlMs;
        this.maxEntries = maxEntries;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        String key = task.type().name() + "|" + task.input();
        long now = System.currentTimeMillis();

        Entry entry = cache.get(key);
        if (entry != null && now - entry.createdAtMs <= ttlMs) {
            return entry.result;
        }
        if (entry != null) {
            cache.remove(key, entry); // 过期清理
        }

        ModelResult result = delegate.complete(task);
        if (cache.size() < maxEntries) {
            cache.put(key, new Entry(result, now));
        }
        return result;
    }

    @Override
    public ModelHealth health() {
        return delegate.health();
    }

    private record Entry(ModelResult result, long createdAtMs) {
    }
}

package com.oneeone.intent.gateway;

import com.oneeone.intent.api.ErrorCode;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 超时装饰器：为下游模型调用加上硬性时间预算。超过 {@code timeoutMs} 仍未返回时，
 * 取消任务并抛出 {@link ErrorCode#MODEL_TIMEOUT}，避免单个慢请求拖垮整条链路。
 *
 * <p>使用虚拟线程执行下游调用，阻塞语义与同步调用一致，但可以在超时后安全中断。
 */
public class TimeoutModelGateway implements ModelGateway {
    private final ModelGateway delegate;
    private final long timeoutMs;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public TimeoutModelGateway(ModelGateway delegate, long timeoutMs) {
        this.delegate = delegate;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        Future<ModelResult> future = executor.submit(() -> delegate.complete(task));
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            throw new ModelGatewayException(
                    ErrorCode.MODEL_TIMEOUT,
                    "模型未在 " + timeoutMs + " 毫秒预算内返回");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new ModelGatewayException(ErrorCode.SERVICE_UNAVAILABLE, "模型调用被中断");
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof ModelGatewayException gatewayException) {
                throw gatewayException;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new ModelGatewayException(ErrorCode.INTERNAL_ERROR, "模型调用失败", cause);
        }
    }

    @Override
    public ModelHealth health() {
        return delegate.health();
    }
}

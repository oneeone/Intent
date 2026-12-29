package com.oneeone.intent.gateway;

/**
 * 模型调用网关（端口）。业务层只依赖该接口，具体模型供应商 SDK 隔离在基础设施层，
 * 从而支持真实、Mock 和不可用三种实现之间的可替换切换，切换模型不影响业务接口。
 *
 * <p>调用约定：{@link #complete(ModelTask)} 返回的 {@link ModelResult#output()}
 * 必须由应用层再经过 {@link ModelOutputValidator} 校验，禁止把模型输出直接当成可信结果。
 */
public interface ModelGateway {

    /**
     * 执行一次模型调用。
     *
     * @param task 任务输入
     * @return 模型原始输出及版本元数据
     * @throws ModelGatewayException 模型不可用、输出非法、超时等统一异常
     */
    ModelResult complete(ModelTask task);

    /**
     * 返回当前网关可用性，供健康检查汇总。
     */
    ModelHealth health();
}

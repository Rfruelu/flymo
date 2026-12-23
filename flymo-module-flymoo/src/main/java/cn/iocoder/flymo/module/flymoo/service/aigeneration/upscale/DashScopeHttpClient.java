package cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale;

import java.util.Map;

/**
 * DashScope HTTP 客户端 seam（详设 §5.8.2）。
 *
 * <p>把真实网络调用隔离到可注入/可 mock 的实现，单测离线运行。
 * 网络异常以 {@link RuntimeException} 抛出（可重试）；HTTP 状态码经 {@link Response#statusCode()} 暴露，
 * 由调用方区分 5xx（可重试）与 4xx（不可重试）。</p>
 */
public interface DashScopeHttpClient {

    /**
     * 发起一次 HTTP 请求。
     *
     * @param method  HTTP 方法（POST/GET）
     * @param url     完整 URL
     * @param headers 请求头（含 Authorization，禁止落日志）
     * @param body    请求体（GET 时为 null）
     * @return 状态码 + 响应体
     */
    Response execute(String method, String url, Map<String, String> headers, String body);

    /**
     * HTTP 响应：状态码 + 原始响应体。
     */
    record Response(int statusCode, String body) {

        public boolean isServerError() {
            return statusCode >= 500 && statusCode < 600;
        }

        public boolean isSuccess() {
            return statusCode >= 200 && statusCode < 300;
        }
    }

}
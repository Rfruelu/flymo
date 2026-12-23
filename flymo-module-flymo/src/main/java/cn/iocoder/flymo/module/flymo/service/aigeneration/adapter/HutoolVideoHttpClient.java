package cn.iocoder.flymo.module.flymo.service.aigeneration.adapter;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.iocoder.flymo.module.flymo.framework.config.FlymoProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * {@link VideoHttpClient} 的 Hutool 实现（详设 §5.8 / §7.3）。
 *
 * <p>超时取 {@code flymo.ai.submit-timeout-seconds}（默认 10s）。网络异常由 Hutool 以
 * {@code IORuntimeException}（RuntimeException）抛出，交上层重试；不打印请求头/响应体，避免密钥落日志。</p>
 */
@Component
public class HutoolVideoHttpClient implements VideoHttpClient {

    @Resource
    private FlymoProperties properties;

    @Override
    public Response execute(String method, String url, Map<String, String> headers, String body) {
        HttpRequest request = "GET".equalsIgnoreCase(method)
                ? HttpRequest.get(url) : HttpRequest.post(url);
        request.addHeaders(headers).timeout(properties.getAi().getSubmitTimeoutSeconds() * 1000);
        if (body != null) {
            request.body(body);
        }
        try (HttpResponse response = request.execute()) {
            return new Response(response.getStatus(), response.body());
        }
    }

}
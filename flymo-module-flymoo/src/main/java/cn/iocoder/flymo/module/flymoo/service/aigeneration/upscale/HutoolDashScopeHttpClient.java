package cn.iocoder.flymo.module.flymoo.service.aigeneration.upscale;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * {@link DashScopeHttpClient} 的 Hutool 实现（详设 §5.8.2）。
 *
 * <p>网络异常由 Hutool 以 {@code IORuntimeException}（RuntimeException）抛出，交上层重试；
 * 不打印请求头/响应体，避免密钥落日志。</p>
 */
@Component
public class HutoolDashScopeHttpClient implements DashScopeHttpClient {

    private static final int TIMEOUT_MILLIS = 30_000;

    @Override
    public Response execute(String method, String url, Map<String, String> headers, String body) {
        HttpRequest request = "GET".equalsIgnoreCase(method)
                ? HttpRequest.get(url) : HttpRequest.post(url);
        request.addHeaders(headers).timeout(TIMEOUT_MILLIS);
        if (body != null) {
            request.body(body);
        }
        try (HttpResponse response = request.execute()) {
            return new Response(response.getStatus(), response.body());
        }
    }

}
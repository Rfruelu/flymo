package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;

/**
 * 视频适配器路由：Spring 注入 {@link VideoGenerationAdapter} 列表建表，按 {@code ai_model.platform} 选择（详设 §5.8）。
 */
@Component
public class VideoGenerationAdapterRouter {

    private final Map<String, VideoGenerationAdapter> adapters;

    public VideoGenerationAdapterRouter(List<VideoGenerationAdapter> adapters) {
        this.adapters = adapters.stream()
                .collect(Collectors.toMap(VideoGenerationAdapter::platform, Function.identity()));
    }

    public VideoGenerationAdapter get(String platform) {
        VideoGenerationAdapter adapter = adapters.get(platform);
        if (adapter == null) {
            throw exception0(AI_PARAM_UNSUPPORTED.getCode(), "无平台({})对应的视频适配器", platform);
        }
        return adapter;
    }

}
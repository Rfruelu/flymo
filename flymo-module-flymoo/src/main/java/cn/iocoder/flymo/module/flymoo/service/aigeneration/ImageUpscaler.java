package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;

import java.util.List;

/**
 * 图片超分：按 factor 补足档位像素（详设 §5.8.2）。
 *
 * <p>{@code factor <= 1} 原样返回（不调远端）；失败抛 {@code AI_UPSCALE_FAILED}，
 * 绝不静默降级返回未放大的原图冒充 4K。中途失败整批抛出，但已成功的逐图账本可供重试复用。</p>
 */
public interface ImageUpscaler {

    /**
     * 对生成结果 URL 逐张超分，返回超分后的结果 URL（顺序与入参一致）。
     *
     * @param sourceUrls 生成结果 URL（OSS 24h 时效，直传百炼）
     * @param factor     超分倍数；&lt;=1 时原样返回，不发起任何远端调用
     * @return 超分后的 URL 列表
     */
    List<String> upscale(List<String> sourceUrls, int factor);

    /**
     * 带任务账本上下文的逐图超分：每张图提交前落 STARTED，成功后落 SUCCEEDED；
     * 重试时复用该任务已成功的同源图超分结果，避免重复付费。
     */
    default List<String> upscale(AiGenerationTaskDO task, List<String> sourceUrls, int factor) {
        return upscale(sourceUrls, factor);
    }

}

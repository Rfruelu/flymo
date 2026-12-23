package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import java.util.List;

/**
 * 视频生成适配器：提交→外部任务ID；查询→状态/结果URL。每视频服务商一个实现（图片不走此接口，详设 §5.8）
 */
public interface VideoGenerationAdapter {

    /**
     * 支持的服务平台标识（与 ai_model.platform 对齐）
     */
    String platform();

    /**
     * 提交生成，返回外部任务 ID（同步返回结果的服务商亦包装为已完成任务）
     */
    SubmitResult submit(GenerationContext ctx);

    /**
     * 查询外部任务状态与结果 URL
     */
    QueryResult query(String externalTaskId, GenerationContext ctx);

    record SubmitResult(String externalTaskId, boolean immediatelyDone, List<String> resultUrls) {}

    record QueryResult(Status status, List<String> resultUrls, String errorMsg) {}

    enum Status { RUNNING, SUCCEEDED, FAILED }

}
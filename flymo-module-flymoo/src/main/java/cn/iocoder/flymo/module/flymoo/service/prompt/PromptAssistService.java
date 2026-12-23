package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistRespDTO;

/**
 * AI 提示词辅助扩写 Service：把中文需求扩写为结构化提示词建议，结果仅作为建议返回，不写入任何任务或提示词表。
 */
public interface PromptAssistService {

    String STATUS_SUCCEEDED = "SUCCEEDED";
    String STATUS_DEGRADED = "DEGRADED";

    /**
     * 扩写提示词建议；模型不可用、超时、解析失败等一律降级回退原文，不阻塞任务创建。
     */
    PromptAssistRespDTO assist(PromptAssistReqDTO req);

}

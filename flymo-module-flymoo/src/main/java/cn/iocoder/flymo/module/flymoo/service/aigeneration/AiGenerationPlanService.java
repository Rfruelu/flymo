package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import jakarta.validation.Valid;

/**
 * AI 生成计划 Service：预览只落计划不触发付费调用，审批通过后才创建任务与调用。
 */
public interface AiGenerationPlanService {

    AiGenerationPlanRespDTO preview(@Valid AiGenerationPlanCreateReqDTO req);

    AiGenerationPlanRespDTO getPlan(Long id);

    boolean approve(Long id);

    boolean secondApprove(Long id);

    boolean cancel(Long id);

    boolean retryItem(@Valid AiGenerationPlanItemRetryReqDTO req);

    int retryFailed(Long planId);

    AiGenerationPlanCallSummaryRespDTO getPlanCalls(Long planId);
}

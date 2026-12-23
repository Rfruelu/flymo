package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCapabilityRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRefineReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCandidateService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationPlanService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AI 生成任务")
@RestController
@RequestMapping("/flymoo/ai-generation")
@Validated
public class AiGenerationController {

    @Resource
    private AiGenerationService aiGenerationService;

    @Resource
    private AiGenerationPlanService aiGenerationPlanService;

    @Resource
    private AiGenerationCandidateService aiGenerationCandidateService;

    @PostMapping("/create")
    @Operation(summary = "创建 AI 生成任务（requestId 幂等，立即返回任务 id）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:create')")
    public CommonResult<Long> createTask(@Valid @RequestBody AiGenerationCreateReqDTO req) {
        return success(aiGenerationService.createTask(req));
    }

    @GetMapping("/get")
    @Operation(summary = "获得 AI 生成任务")
    @Parameter(name = "id", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<AiGenerationRespDTO> getTask(@RequestParam("id") Long id) {
        return success(aiGenerationService.getTask(id));
    }

    @GetMapping("/list")
    @Operation(summary = "获得面板批次历史（按流程 + 节点，最新在前）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<List<AiGenerationRespDTO>> getTaskList(@RequestParam("processId") Long processId,
                                                              @RequestParam("nodeCode") String nodeCode) {
        return success(aiGenerationService.getTaskList(processId, nodeCode));
    }

    @PostMapping("/refresh")
    @Operation(summary = "手动刷新（图片返回本地状态；视频立即查询一次见 010）")
    @Parameter(name = "id", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<AiGenerationRespDTO> refreshTask(@RequestParam("id") Long id) {
        return success(aiGenerationService.refreshTask(id));
    }

    @PostMapping("/retry")
    @Operation(summary = "重试（FAILED 可直接重试；OUTCOME_UNKNOWN 需确认可能重复计费并填写原因）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<Boolean> retryTask(@Valid @RequestBody AiGenerationRetryReqDTO req) {
        aiGenerationService.retryTask(req);
        return success(true);
    }

    @GetMapping("/calls")
    @Operation(summary = "获得任务付费调用账本与脱敏请求/响应快照")
    @Parameter(name = "taskId", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<List<AiGenerationCallRespDTO>> getTaskCalls(@RequestParam("taskId") Long taskId) {
        return success(aiGenerationService.getTaskCalls(taskId));
    }

    @PostMapping("/plan/preview")
    @Operation(summary = "预览生成计划（只落计划与快照，不创建任务、不触发付费调用）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:create')")
    public CommonResult<AiGenerationPlanRespDTO> previewPlan(
            @Valid @RequestBody AiGenerationPlanCreateReqDTO req) {
        return success(aiGenerationPlanService.preview(req));
    }

    @GetMapping("/plan/get")
    @Operation(summary = "获得生成计划详情")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<AiGenerationPlanRespDTO> getPlan(@RequestParam("id") Long id) {
        return success(aiGenerationPlanService.getPlan(id));
    }

    @PostMapping("/plan/approve")
    @Operation(summary = "审批通过生成计划（幂等；仅审批通过后才创建任务）")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:create')")
    public CommonResult<Boolean> approvePlan(@RequestParam("id") Long id) {
        return success(aiGenerationPlanService.approve(id));
    }

    @PostMapping("/plan/second-approve")
    @Operation(summary = "二次审批超过阈值的生成计划（通过后才创建任务）")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:create')")
    public CommonResult<Boolean> secondApprovePlan(@RequestParam("id") Long id) {
        return success(aiGenerationPlanService.secondApprove(id));
    }

    @PostMapping("/plan/retry-failed")
    @Operation(summary = "仅重试计划中失败条目的任务（不触碰其他条目）")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<Integer> retryPlanFailed(@RequestParam("planId") Long planId) {
        return success(aiGenerationPlanService.retryFailed(planId));
    }

    @GetMapping("/plan/calls")
    @Operation(summary = "获得计划账本汇总（按计划与条目/矩阵分组）")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<AiGenerationPlanCallSummaryRespDTO> getPlanCalls(@RequestParam("planId") Long planId) {
        return success(aiGenerationPlanService.getPlanCalls(planId));
    }

    @PostMapping("/plan/cancel")
    @Operation(summary = "取消待审批生成计划")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:cancel')")
    public CommonResult<Boolean> cancelPlan(@RequestParam("id") Long id) {
        return success(aiGenerationPlanService.cancel(id));
    }

    @PostMapping("/plan/retry-item")
    @Operation(summary = "选择性重跑计划条目（失败/结果未知重试；成功条目需确认覆盖）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<Boolean> retryPlanItem(@Valid @RequestBody AiGenerationPlanItemRetryReqDTO req) {
        return success(aiGenerationPlanService.retryItem(req));
    }

    @PostMapping("/cancel")
    @Operation(summary = "取消（仅 PENDING/RUNNING→CANCELED）")
    @Parameter(name = "id", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:cancel')")
    public CommonResult<Boolean> cancelTask(@RequestParam("id") Long id) {
        aiGenerationService.cancelTask(id);
        return success(true);
    }

    @PostMapping("/result/select")
    @Operation(summary = "选用候选结果（同任务仅一个选用结果，幂等回写节点输出）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<AiGenerationCandidateRespDTO> selectCandidate(
            @Valid @RequestBody AiGenerationCandidateReqDTO req) {
        return success(aiGenerationCandidateService.select(req.getTaskId(), req.getCandidateId()));
    }

    @PostMapping("/result/discard")
    @Operation(summary = "弃用候选结果（已选用候选需先选用其他候选替换）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<Boolean> discardCandidate(@Valid @RequestBody AiGenerationCandidateReqDTO req) {
        return success(aiGenerationCandidateService.discard(req.getTaskId(), req.getCandidateId()));
    }

    @PostMapping("/result/refine")
    @Operation(summary = "上传精修素材替换生成结果（登记精修候选并选用回写节点输出）")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<AiGenerationCandidateRespDTO> addRefinedCandidate(
            @Valid @RequestBody AiGenerationRefineReqDTO req) {
        return success(aiGenerationCandidateService.addRefined(req.getTaskId(), req.getMaterialId()));
    }

    @PostMapping("/result/writeback")
    @Operation(summary = "幂等回写当前已选用候选到节点输出")
    @Parameter(name = "taskId", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:update')")
    public CommonResult<Boolean> writeBackSelected(@RequestParam("taskId") Long taskId) {
        return success(aiGenerationCandidateService.writeBack(taskId));
    }

    @GetMapping("/result/list")
    @Operation(summary = "获得任务候选结果列表（含原始/生成/精修来源链）")
    @Parameter(name = "taskId", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<List<AiGenerationCandidateRespDTO>> getCandidateList(
            @RequestParam("taskId") Long taskId) {
        return success(aiGenerationCandidateService.getCandidateList(taskId));
    }

    @GetMapping("/capability")
    @Operation(summary = "模型能力查询（尺寸档位/比例/数量上限/超分可用性，前端据此渲染档位）")
    @Parameter(name = "modelId", description = "生成模型编号", example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:ai-generation:query')")
    public CommonResult<AiGenerationCapabilityRespDTO> getCapability(
            @RequestParam(value = "modelId", required = false) Long modelId) {
        return success(aiGenerationService.getCapability(modelId));
    }

}
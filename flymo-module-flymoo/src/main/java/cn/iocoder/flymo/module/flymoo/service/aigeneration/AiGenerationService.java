package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCapabilityRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationRetryReqDTO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AI 生成任务 Service 接口（详设 §2.6 / §5.8 / §7.2）
 */
public interface AiGenerationService {

    /**
     * 创建生成任务：requestId + 规范请求指纹幂等，落 PENDING + 提示词快照，事务提交后投递，立即返回任务 id
     */
    Long createTask(@Valid AiGenerationCreateReqDTO req);

    /**
     * 审批通过后按计划项创建任务：额外写入 planId/planItemId 与审批时固化的提示词快照
     */
    Long createPlanTask(@Valid AiGenerationCreateReqDTO req, Long planId, Long planItemId,
                        AiPromptSnapshot promptSnapshot);

    /**
     * 获得任务
     */
    AiGenerationRespDTO getTask(Long id);

    /**
     * 面板批次历史：按流程 + 节点，最新在前
     */
    List<AiGenerationRespDTO> getTaskList(Long processId, String nodeCode);

    /**
     * 手动刷新：图片无外部任务可查，直接返回本地状态（视频立即查询一次见 010）
     */
    AiGenerationRespDTO refreshTask(Long id);

    /**
     * 重试：仅 FAILED→PENDING，可换模型，并重新投递
     */
    void retryTask(@Valid AiGenerationRetryReqDTO req);

    /**
     * 取消：仅 PENDING/RUNNING→CANCELED；RUNNING 中无法中断远端，由转存前状态校验丢弃迟到结果
     */
    void cancelTask(Long id);

    /**
     * 按流程实例 + 节点批量取消进行中的生成任务（015 补拍中断当前 AI 生成），返回取消条数
     *
     * @param procInstId 流程实例 ID
     * @param nodeCode   节点编码（= userTask formKey）
     */
    int cancelRunningByNode(String procInstId, String nodeCode);

    /**
     * 调度扫描（job 调用）：图片重投到期 PENDING + 收敛超时 RUNNING，返回处理条数
     */
    int pollDueTasks();

    /**
     * 模型能力查询（详设 §2.6.2 / §5.8.2）：下发尺寸档位/比例/数量上限/超分可用性，前端据此渲染，不硬编码。
     *
     * @param modelId 生成模型 ID（用于校验，能力本身由配置驱动）
     */
    AiGenerationCapabilityRespDTO getCapability(Long modelId);

    /**
     * 校验创建参数并固化为提示词快照（不落库、不调用模型），供任务创建与计划预览共用
     */
    AiPromptSnapshot prepareCreateRequest(@Valid AiGenerationCreateReqDTO req);

    /**
     * 查询任务付费调用账本（含脱敏快照），按调用时间升序
     */
    List<cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO> getTaskCalls(Long taskId);

}
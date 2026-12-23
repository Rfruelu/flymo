package cn.iocoder.flymo.module.flymoo.service.process;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.flymo.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessPageReqVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_NOT_EXISTS;

/**
 * 上新流程 Service 实现类
 */
@Service
@Validated
public class LaunchProcessServiceImpl implements LaunchProcessService {

    // 概设 §4.4 允许区间＝生产 BPMN parallelMediaFork 之后「文案输出→模特图修图审核」主线：copyOutput/copyReview 与 stylingPlanOutput→…→retouchReview 两条腿，不含静物图修图/视频/页面/支线节点
    private static final Set<String> MANUAL_BRANCH_ALLOWED_NODES = Set.of(
            NodeCodeConstants.COPY_OUTPUT, NodeCodeConstants.COPY_REVIEW,
            NodeCodeConstants.STYLING_PLAN_OUTPUT, NodeCodeConstants.STYLING_PLAN_REVIEW,
            NodeCodeConstants.IMAGE_GENERATION_ASSIGN, NodeCodeConstants.IMAGE_GENERATION,
            NodeCodeConstants.IMAGE_REVIEW_L1, NodeCodeConstants.IMAGE_GENERATION_AFTER_L1,
            NodeCodeConstants.IMAGE_REVIEW_L2, NodeCodeConstants.RETOUCH_ASSIGN,
            NodeCodeConstants.RETOUCH, NodeCodeConstants.RETOUCH_REVIEW);

    /**
     * 启动流程允许外部传入的办理人变量白名单；流程主键、时间、审核人列表、平台列表等内部变量禁止覆盖。
     */
    private static final Set<String> ALLOWED_ASSIGNEE_KEYS = Set.of(
            "sampleDeliveryAssignee", "confirmSampleAssignee", "stillPhotoAssignee",
            "stillImageColorCorrectionAssignAssignee", "stillImageColorCorrectionAssignee",
            "stillImageColorCorrectionReviewAssignee", "copyOutputAssignee", "copyReviewAssignee",
            "stylingPlanOutputAssignee", "imageGenerationAssignAssignee", "imageGenerationAssignee",
            "imageReviewL1Assignee", "imageGenerationAfterL1Assignee", "imageReviewL2Assignee",
            "retouchAssignAssignee", "retouchAssignee", "retouchReviewAssignee",
            "stillImageRetouchAssignAssignee", "stillImageRetouchAssignee", "stillImageRetouchReviewAssignee",
            "videoScriptProductionAssignee", "videoScriptReviewAssignee", "videoProductionAssignee",
            "videoReviewAssignee", "pageProductionAssignAssignee", "pageProductionAssignee",
            "pageLaunchAssignAssignee");

    @Resource
    private LaunchProcessMapper processMapper;

    @Resource
    private BpmProcessInstanceService processInstanceService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(Long userId, LaunchProcessCreateReqDTO req) {
        // 1. businessKey 查重，重复直接返回原 id（幂等）
        LaunchProcessDO existing = processMapper.selectByBusinessKey(req.getBusinessKey());
        if (existing != null) {
            return existing.getId();
        }

        // 2. 先落业务主表拿到 id，作为 flymooProcessId 流程变量（详设 §7.6：立即创建实例，定时由 BPMN 承担）
        LaunchProcessDO process = LaunchProcessDO.builder()
                .businessKey(req.getBusinessKey())
                .developYear(req.getDevelopYear())
                .season(req.getSeason())
                .mainPlatform(req.getMainPlatform())
                .keyStyle(req.getKeyStyle())
                .status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(req.getSampleDeliveryStartTime())
                .build();
        try {
            processMapper.insert(process);
        } catch (DuplicateKeyException e) {
            // 并发创建兜底：唯一约束冲突时返回原 id
            LaunchProcessDO duplicated = processMapper.selectByBusinessKey(req.getBusinessKey());
            if (duplicated != null) {
                return duplicated.getId();
            }
            throw e;
        }

        // 3. 发起 BPM 流程
        String processInstanceId = processInstanceService.createProcessInstance(userId,
                new BpmProcessInstanceCreateReqDTO()
                        .setProcessDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY)
                        .setBusinessKey(req.getBusinessKey())
                        .setVariables(buildVariables(process.getId(), req)));

        // 4. 回写流程实例 ID
        LaunchProcessDO update = new LaunchProcessDO();
        update.setId(process.getId());
        update.setProcessInstanceId(processInstanceId);
        processMapper.updateById(update);
        return process.getId();
    }

    private Map<String, Object> buildVariables(Long processId, LaunchProcessCreateReqDTO req) {
        Map<String, Object> variables = new HashMap<>();
        putValidatedAssignees(variables, req.getAssignees());
        variables.put(NodeCodeConstants.VAR_PROCESS_ID, processId);
        variables.put(NodeCodeConstants.VAR_SAMPLE_DELIVERY_START_TIME, req.getSampleDeliveryStartTime());
        variables.put("stylingPlanReviewerIds", req.getStylingPlanReviewerIds());
        variables.put("pageReviewerIds", req.getPageReviewerIds());
        // LaunchTargetDTO 未实现 Serializable，转 Map 结构避免 Flowable 变量序列化失败，同时保留多实例集合语义
        List<Map<String, Object>> launchTargets = req.getLaunchTargets().stream().map(target -> {
            Map<String, Object> item = new HashMap<>();
            item.put("platformCode", target.getPlatformCode());
            item.put("assignee", target.getAssignee());
            item.put("deadline", target.getDeadline());
            return item;
        }).collect(Collectors.toList());
        variables.put("launchTargets", launchTargets);
        variables.put("productLaunchAssigneeIds", req.getLaunchTargets().stream()
                .map(LaunchTargetDTO::getAssignee).toList());
        variables.put("needStillImageColorCorrection", req.getNeedStillImageColorCorrection());
        variables.put("needVideoScriptProduction", req.getNeedVideoScriptProduction());
        return variables;
    }

    private void putValidatedAssignees(Map<String, Object> variables, Map<String, String> assignees) {
        if (assignees == null) {
            return;
        }
        assignees.forEach((key, value) -> {
            if (StrUtil.isBlank(key) || !ALLOWED_ASSIGNEE_KEYS.contains(key)) {
                throw exception(LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID, StrUtil.blankToDefault(key, "<空>"));
            }
            variables.put(key, value);
        });
    }

    @Override
    public PageResult<LaunchProcessDO> getProcessPage(LaunchProcessPageReqVO pageReqVO) {
        return processMapper.selectPage(pageReqVO, pageReqVO.getBusinessKey(),
                pageReqVO.getDevelopYear(), null, pageReqVO.getStatus());
    }

    @Override
    public LaunchProcessDO getProcess(Long id) {
        LaunchProcessDO process = processMapper.selectById(id);
        if (process == null) {
            throw exception(LAUNCH_PROCESS_NOT_EXISTS);
        }
        return process;
    }

    @Override
    public String getProcessInstanceId(Long processId) {
        return getProcess(processId).getProcessInstanceId();
    }

    @Override
    public boolean isManualBranchAllowedNode(String nodeCode) {
        return MANUAL_BRANCH_ALLOWED_NODES.contains(nodeCode);
    }

    @Override
    public void markTerminated(Long processId, Long userId, String reason) {
        LaunchProcessDO process = getProcess(processId);
        // 条件 UPDATE：已 TERMINATED 时不覆盖首次终止三要素，保证重复终止幂等
        processMapper.update(null, new LambdaUpdateWrapper<LaunchProcessDO>()
                .eq(LaunchProcessDO::getId, process.getId())
                .ne(LaunchProcessDO::getStatus, LaunchProcessStatusEnum.TERMINATED.getStatus())
                .set(LaunchProcessDO::getStatus, LaunchProcessStatusEnum.TERMINATED.getStatus())
                .set(LaunchProcessDO::getTerminationReason, reason)
                .set(LaunchProcessDO::getTerminatedBy, String.valueOf(userId))
                .set(LaunchProcessDO::getTerminatedAt, LocalDateTime.now()));
    }

}
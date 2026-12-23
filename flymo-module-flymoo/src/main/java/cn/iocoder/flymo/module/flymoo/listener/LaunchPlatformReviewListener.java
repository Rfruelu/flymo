package cn.iocoder.flymo.module.flymoo.listener;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchPlatformReviewService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.UserTask;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.delegate.event.AbstractFlowableEngineEventListener;
import org.flowable.task.api.Task;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 平台上新审核预建监听器：TASK_CREATED 时，若 BPMN 节点声明 platformCollection 扩展属性，
 * 则按对应流程变量（launchTargets / manualLaunchTargets）预建平台审核行（详设 §5.10）。
 *
 * <p>扩展属性约定：{@code flowable:property name="platformCollection"} 指定平台集合变量名；
 * {@code flowable:property name="branchType"} 指定分支（缺省 MAIN）。
 * 多实例每个实例各触发一次 TASK_CREATED，按分支已有行幂等跳过，不覆盖已提交的决定。</p>
 */
@Component
@Slf4j
public class LaunchPlatformReviewListener extends AbstractFlowableEngineEventListener {

    @Resource
    @Lazy // 延迟加载，避免与 ProcessEngine 形成循环依赖（引擎配置阶段收集本监听器）
    private RepositoryService repositoryService;

    @Resource
    @Lazy // 解决循环依赖
    private RuntimeService runtimeService;

    @Resource
    private LaunchPlatformReviewMapper platformReviewMapper;

    @Resource
    private LaunchPlatformReviewService platformReviewService;

    public LaunchPlatformReviewListener() {
        super(Set.of(FlowableEngineEventType.TASK_CREATED));
    }

    @Override
    protected void taskCreated(FlowableEngineEntityEvent event) {
        Task task = (Task) event.getEntity();
        if (StrUtil.isBlank(task.getFormKey())) {
            return;
        }

        // 1. 过滤到上新流程：以 BPMN 主流程 id 判定（processDefinitionId 在不同环境可能是 UUID，不可靠）
        BpmnModel bpmnModel = repositoryService.getBpmnModel(task.getProcessDefinitionId());
        if (bpmnModel == null || bpmnModel.getMainProcess() == null
                || !NodeCodeConstants.PROCESS_DEFINITION_KEY.equals(bpmnModel.getMainProcess().getId())) {
            return;
        }

        // 2. 读 BPMN 扩展属性 platformCollection / branchType，仅平台多实例节点预建
        FlowElement flowElement = BpmnModelUtils.getFlowElementById(bpmnModel, task.getTaskDefinitionKey());
        if (!(flowElement instanceof UserTask userTask)) {
            return;
        }
        String platformCollection = propertyValue(userTask, "platformCollection");
        if (StrUtil.isBlank(platformCollection)) {
            return;
        }
        String branchType = StrUtil.blankToDefault(propertyValue(userTask, "branchType"),
                BranchTypeEnum.MAIN.getType());

        // 3. 解析业务主表 id
        Long processId = Convert.toLong(runtimeService.getVariable(
                task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
        if (processId == null) {
            return;
        }

        // 4. 幂等预建：该分支已有行则跳过（多实例逐实例触发 / 整改重做均不重复建行、不覆盖决定）
        if (!platformReviewMapper.selectByProcessAndBranch(processId, branchType).isEmpty()) {
            return;
        }
        List<LaunchTargetDTO> targets = resolveTargets(runtimeService.getVariable(
                task.getProcessInstanceId(), platformCollection));
        if (targets.isEmpty()) {
            return;
        }
        try {
            platformReviewService.prebuild(processId, branchType, targets);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一键冲突说明其它实例已预建，忽略
            log.debug("[taskCreated][processId({}) branchType({}) 平台审核行已存在，跳过]", processId, branchType);
        }
    }

    /**
     * 读 flowable:property name=xxx 的 value（属性式扩展元素）
     */
    private String propertyValue(UserTask userTask, String name) {
        List<ExtensionElement> properties = userTask.getExtensionElements().get("property");
        if (properties == null) {
            return null;
        }
        return properties.stream()
                .filter(property -> name.equals(property.getAttributeValue(null, "name")))
                .map(property -> property.getAttributeValue(null, "value"))
                .findFirst().orElse(null);
    }

    /**
     * 平台集合变量为 List&lt;Map&gt;（002 启动时转换，LaunchTargetDTO 未实现 Serializable）
     */
    private List<LaunchTargetDTO> resolveTargets(Object collection) {
        if (!(collection instanceof List<?> list)) {
            return List.of();
        }
        List<LaunchTargetDTO> targets = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            LaunchTargetDTO target = new LaunchTargetDTO();
            target.setPlatformCode(Convert.toStr(map.get("platformCode")));
            target.setAssignee(Convert.toLong(map.get("assignee")));
            target.setDeadline(Convert.toLocalDateTime(map.get("deadline")));
            if (StrUtil.isNotBlank(target.getPlatformCode())) {
                targets.add(target);
            }
        }
        return targets;
    }

}
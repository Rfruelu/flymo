package cn.iocoder.flymo.module.flymoo.listener;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 上新节点计划监听器：TASK_CREATED 时，若 BPMN 节点 planningEnabled=true 则补建计划行（详设 §5.10）。
 *
 * <p>该监听器对所有流程生效，故先按流程定义 key 过滤到上新流程；同节点重做幂等不重复建行。</p>
 */
@Component
@Slf4j
public class LaunchNodePlanListener extends AbstractFlowableEngineEventListener {

    @Resource
    @Lazy // 延迟加载，避免与 ProcessEngine 形成循环依赖（引擎配置阶段收集本监听器）
    private RepositoryService repositoryService;

    @Resource
    @Lazy // 解决循环依赖
    private RuntimeService runtimeService;

    @Resource
    private LaunchNodePlanMapper launchNodePlanMapper;

    public LaunchNodePlanListener() {
        super(Set.of(FlowableEngineEventType.TASK_CREATED));
    }

    @Override
    protected void taskCreated(FlowableEngineEntityEvent event) {
        Task task = (Task) event.getEntity();
        String nodeCode = task.getFormKey();
        if (StrUtil.isBlank(nodeCode)) {
            return;
        }

        // 1. 过滤到上新流程：以 BPMN 主流程 id 判定（processDefinitionId 在不同环境可能是 UUID，不可靠）
        BpmnModel bpmnModel = repositoryService.getBpmnModel(task.getProcessDefinitionId());
        if (bpmnModel == null || bpmnModel.getMainProcess() == null
                || !NodeCodeConstants.PROCESS_DEFINITION_KEY.equals(bpmnModel.getMainProcess().getId())) {
            return;
        }

        // 2. 读 BPMN 扩展属性 planningEnabled，仅 true 才建计划
        FlowElement flowElement = BpmnModelUtils.getFlowElementById(bpmnModel, task.getTaskDefinitionKey());
        if (!(flowElement instanceof UserTask userTask) || !isPlanningEnabled(userTask)) {
            return;
        }

        // 3. 解析业务主表 id
        Long processId = Convert.toLong(runtimeService.getVariable(
                task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
        if (processId == null) {
            return;
        }

        // 4. 幂等补建：已有计划行则跳过（默认 start/end=now、duration=0）
        if (launchNodePlanMapper.selectByProcessAndNode(processId, nodeCode) != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            launchNodePlanMapper.insert(LaunchNodePlanDO.builder()
                    .processId(processId)
                    .nodeCode(nodeCode)
                    .planStartTime(now)
                    .planEndTime(now)
                    .planDuration(0)
                    .build());
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一键冲突说明已有计划行，忽略
            log.debug("[taskCreated][processId({}) nodeCode({}) 计划行已存在，跳过]", processId, nodeCode);
        }
    }

    /**
     * 读 flowable:property name="planningEnabled" 的 value（属性式扩展元素）
     */
    private boolean isPlanningEnabled(UserTask userTask) {
        List<ExtensionElement> properties = userTask.getExtensionElements().get("property");
        if (properties == null) {
            return false;
        }
        return properties.stream().anyMatch(property ->
                "planningEnabled".equals(property.getAttributeValue(null, "name"))
                        && Boolean.parseBoolean(property.getAttributeValue(null, "value")));
    }

}
package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import cn.iocoder.flymo.module.flymoo.enums.PageReworkRouteEnum;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PAGE_REWORK_ROUTE_INVALID;

/**
 * 搭配方案输出（提交节点，非会签）：整改模式下透传前端选择的 pageReworkRoute，
 * 由 BPMN 网关 gwPageReworkRoute 路由；pageReworkMode 由连线设置/清除，本处理器不写。
 */
@Component
public class StylingPlanOutputHandler extends AbstractReviewNodeHandler {

    private static final String REWORK_MODE = "pageReworkMode";
    private static final String REWORK_ROUTE = "pageReworkRoute";

    @Override
    public Set<String> supportedNodeCodes() {
        return Set.of(NodeCodeConstants.STYLING_PLAN_OUTPUT);
    }

    @Override
    public List<String> allowedDecisions(Task task) {
        return List.of(NodeDecisionConstants.APPROVE);
    }

    @Override
    public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        super.validate(userId, task, req);
        if (inReworkMode(task) && !PageReworkRouteEnum.isSelectable(req.getPageReworkRoute())) {
            throw exception(PAGE_REWORK_ROUTE_INVALID);
        }
    }

    @Override
    public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
        NodeVariables vars = localDecision(task, req);
        if (inReworkMode(task)) {
            // 全局而非详设字面的「本地」：complete 的 task-local 变量下游网关读不到，
            // 且连线监听器 execution.setVariable 清的是流程实例作用域，必须同域才能路由+清除
            vars.global(REWORK_ROUTE, req.getPageReworkRoute());
        }
        return vars;
    }

    private boolean inReworkMode(Task task) {
        return Boolean.TRUE.equals(runtimeService.getVariable(task.getProcessInstanceId(), REWORK_MODE));
    }

}
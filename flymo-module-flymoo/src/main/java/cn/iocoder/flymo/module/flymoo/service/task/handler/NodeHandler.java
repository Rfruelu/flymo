package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import org.flowable.task.api.Task;

import java.util.List;
import java.util.Set;

/**
 * 节点处理器：校验决定、落库输出、聚合会签/多实例、构建流程变量
 */
public interface NodeHandler {

    /**
     * 支持的节点编码（NodeCodeConstants）
     */
    Set<String> supportedNodeCodes();

    /**
     * 当前节点合法决定值，供任务详情接口返回
     */
    List<String> allowedDecisions(Task task);

    /**
     * 决定合法性 / 审核意见必填 / 上新冻结等业务校验，失败抛 ServiceException
     */
    void validate(Long userId, Task task, CompleteTaskReqDTO req);

    /**
     * 同事务保存表单数据 + 汇总组件输出（upsert）
     */
    void persistOutputs(Long processId, Task task, CompleteTaskReqDTO req);

    /**
     * 聚合会签/多实例，返回全局变量 + 本地决定变量
     */
    NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req);

}
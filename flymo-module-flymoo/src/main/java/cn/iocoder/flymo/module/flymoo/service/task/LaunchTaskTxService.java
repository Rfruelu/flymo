package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeVariables;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 完成落库 + 引擎推进同事务；引擎与业务同库，Flowable 命令上下文加入同一 Spring 事务
 */
@Service
public class LaunchTaskTxService {

    @Resource
    private TaskService taskService;

    @Resource
    private RuntimeService runtimeService;

    @Resource
    private LaunchTaskRecordService launchTaskRecordService;

    @Transactional(rollbackFor = Exception.class)
    public void doComplete(Long userId, Long processId, Task task, NodeHandler handler, CompleteTaskReqDTO req) {
        // 1. 表单数据 + 组件输出 upsert
        handler.persistOutputs(processId, task, req);
        // 2. 操作记录（decision/comment/attachments）
        launchTaskRecordService.saveRecord(userId, processId, task, req);
        // 3. 聚合会签/多实例，构建变量
        NodeVariables vars = handler.buildVariables(userId, task, req);
        // 4. 跨节点共享变量 → 流程实例全局作用域
        if (!vars.getGlobal().isEmpty()) {
            runtimeService.setVariables(task.getProcessInstanceId(), vars.getGlobal());
        }
        // 5. 决定变量 → 随 complete 写执行作用域（localScope=false）：true 会落成 task-local 并随任务删除，网关读不到
        taskService.complete(task.getId(), vars.getLocal(), false);
    }

}
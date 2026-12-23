package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import jakarta.validation.Valid;

import java.util.Map;

/**
 * 上新任务 Service 接口
 */
public interface LaunchTaskService {

    /**
     * 上新任务分页：按 nodeCode（formKey）查询 Flowable 待办，关联业务信息
     */
    PageResult<LaunchTaskRespDTO> getTaskPage(Long userId, @Valid LaunchTaskPageReqDTO req);

    /**
     * 上新任务详情
     */
    LaunchTaskDetailRespDTO getTaskDetail(Long userId, String taskId);

    /**
     * 完成任务：Redisson 互斥 + 已办校验 + NodeHandler 路由 + 同事务落库推进
     */
    void completeTask(Long userId, @Valid CompleteTaskReqDTO req);

    /**
     * 流程视觉需求单变量（供 AI 生成面板预填与必填校验）
     */
    Map<String, String> getRequirementVariables(Long processId);

}
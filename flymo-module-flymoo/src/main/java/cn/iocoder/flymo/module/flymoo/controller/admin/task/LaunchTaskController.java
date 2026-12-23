package cn.iocoder.flymo.module.flymoo.controller.admin.task;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;
import static cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 上新任务")
@RestController
@RequestMapping("/flymoo/launch-task")
@Validated
public class LaunchTaskController {

    @Resource
    private LaunchTaskService taskService;

    @GetMapping("/page")
    @Operation(summary = "获得上新任务分页")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-task:query')")
    public CommonResult<PageResult<LaunchTaskRespDTO>> getTaskPage(@Valid LaunchTaskPageReqDTO req) {
        return success(taskService.getTaskPage(getLoginUserId(), req));
    }

    @GetMapping("/get")
    @Operation(summary = "获得上新任务详情")
    @Parameter(name = "taskId", description = "任务 ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-task:query')")
    public CommonResult<LaunchTaskDetailRespDTO> getTaskDetail(@RequestParam("taskId") String taskId) {
        return success(taskService.getTaskDetail(getLoginUserId(), taskId));
    }

    @PostMapping("/complete")
    @Operation(summary = "完成上新任务")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-task:complete')")
    public CommonResult<Boolean> completeTask(@Valid @RequestBody CompleteTaskReqDTO req) {
        taskService.completeTask(getLoginUserId(), req);
        return success(true);
    }

    @GetMapping("/requirement-variables")
    @Operation(summary = "获得流程视觉需求单变量")
    @Parameter(name = "processId", description = "流程 ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-task:query')")
    public CommonResult<Map<String, String>> getRequirementVariables(@RequestParam("processId") Long processId) {
        return success(taskService.getRequirementVariables(processId));
    }

}
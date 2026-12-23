package cn.iocoder.flymo.module.flymoo.controller.admin.task;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchNodePlanService;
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

@Tag(name = "管理后台 - 上新节点计划")
@RestController
@RequestMapping("/flymoo/launch-node-plan")
@Validated
public class LaunchNodePlanController {

    @Resource
    private LaunchNodePlanService nodePlanService;

    @PostMapping("/save")
    @Operation(summary = "保存节点计划（幂等 upsert）")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-node-plan:save')")
    public CommonResult<Boolean> saveNodePlan(@Valid @RequestBody NodePlanSaveReqDTO req) {
        nodePlanService.saveNodePlans(req);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得流程的节点计划列表")
    @Parameter(name = "processId", description = "业务主表 id", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-node-plan:query')")
    public CommonResult<List<NodePlanRespDTO>> getNodePlanList(@RequestParam("processId") Long processId) {
        return success(nodePlanService.getNodePlanList(processId));
    }

}
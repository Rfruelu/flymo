package cn.iocoder.flymo.module.flymoo.controller.admin.process;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessPageReqVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessRespVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessTerminateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerManualBranchReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerReshootReqDTO;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchMessageService;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;
import static cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 上新流程")
@RestController
@RequestMapping("/flymoo/launch-process")
@Validated
public class LaunchProcessController {

    @Resource
    private LaunchProcessService processService;

    @Resource
    private LaunchMessageService messageService;

    @PostMapping("/create")
    @Operation(summary = "启动上新流程")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:create')")
    public CommonResult<Long> createProcess(@Valid @RequestBody LaunchProcessCreateReqDTO req) {
        return success(processService.create(getLoginUserId(), req));
    }

    @GetMapping("/page")
    @Operation(summary = "获得上新流程分页")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:query')")
    public CommonResult<PageResult<LaunchProcessRespVO>> getProcessPage(@Valid LaunchProcessPageReqVO pageReqVO) {
        return success(BeanUtils.toBean(processService.getProcessPage(pageReqVO), LaunchProcessRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得上新流程")
    @Parameter(name = "id", description = "业务主表 id", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:query')")
    public CommonResult<LaunchProcessRespVO> getProcess(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(processService.getProcess(id), LaunchProcessRespVO.class));
    }

    @PostMapping("/trigger-manual-branch")
    @Operation(summary = "触发手动页面支线")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:trigger-manual-branch')")
    public CommonResult<Boolean> triggerManualBranch(@Valid @RequestBody TriggerManualBranchReqDTO req) {
        messageService.startManualPageBranch(getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/trigger-reshoot")
    @Operation(summary = "触发静物图补拍")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:trigger-reshoot')")
    public CommonResult<Boolean> triggerReshoot(@Valid @RequestBody TriggerReshootReqDTO req) {
        messageService.requestStillPhotoReshoot(getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/terminate")
    @Operation(summary = "终止上新流程")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-process:terminate')")
    public CommonResult<Boolean> terminateProcess(@Valid @RequestBody LaunchProcessTerminateReqDTO req) {
        messageService.terminate(getLoginUserId(), req.getId(), req.getTerminationReason());
        return success(true);
    }

}
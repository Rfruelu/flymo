package cn.iocoder.flymo.module.flymoo.controller.admin.sample;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleFlowRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SamplePageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleReturnBoardCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleStyleOptionRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleTransitionReqDTO;
import cn.iocoder.flymo.module.flymoo.service.sample.SampleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;
import static cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 样衣台账")
@RestController
@RequestMapping("/flymoo/sample")
@Validated
public class SampleController {

    @Resource
    private SampleService sampleService;

    @GetMapping("/page")
    @Operation(summary = "获得样衣分页")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:query')")
    public CommonResult<PageResult<SampleRespDTO>> getSamplePage(@Valid SamplePageReqDTO req) {
        return success(sampleService.getSamplePage(req));
    }

    @PostMapping("/save")
    @Operation(summary = "保存样衣（id 空=新增，非空=更新；强关联现有款式）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:sample:create', 'flymoo:sample:update')")
    public CommonResult<Long> saveSample(@Valid @RequestBody SampleSaveReqDTO req) {
        return success(sampleService.saveSample(req));
    }

    @PostMapping("/transition")
    @Operation(summary = "样衣流转（借出/拍摄/归还/归位/退板，全流程留痕）")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:transition')")
    public CommonResult<Boolean> transitionSample(@Valid @RequestBody SampleTransitionReqDTO req) {
        sampleService.transitionSample(getLoginUserId(), req);
        return success(true);
    }

    @GetMapping("/flow-list")
    @Operation(summary = "获得样衣流转留痕")
    @Parameter(name = "sampleId", description = "样衣编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:query')")
    public CommonResult<List<SampleFlowRespDTO>> getFlowList(@RequestParam("sampleId") Long sampleId) {
        return success(sampleService.getFlowList(sampleId));
    }

    @GetMapping("/style-options")
    @Operation(summary = "获得可关联的款式选项")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:query')")
    public CommonResult<List<SampleStyleOptionRespDTO>> listStyleOptions() {
        return success(sampleService.listStyleOptions());
    }

    @GetMapping("/return-board/candidates")
    @Operation(summary = "退板候选（入库超过天数阈值）")
    @Parameter(name = "days", description = "天数阈值（空=取配置默认值）", example = "30")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:return-board')")
    public CommonResult<List<SampleReturnBoardCandidateRespDTO>> getReturnBoardCandidates(
            @RequestParam(value = "days", required = false) Integer days) {
        return success(sampleService.getReturnBoardCandidates(days));
    }

    @PostMapping("/return-board/sales-preview")
    @Operation(summary = "退板销量规则 CSV 预览")
    @PreAuthorize("@ss.hasPermission('flymoo:sample:return-board')")
    public CommonResult<SampleSalesPreviewRespDTO> previewSalesRule(@Valid @RequestBody SampleSalesPreviewReqDTO req) {
        return success(sampleService.previewSalesRule(req));
    }

}

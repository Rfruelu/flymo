package cn.iocoder.flymo.module.flymoo.controller.admin.sample;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCompleteReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryScanReqDTO;
import cn.iocoder.flymo.module.flymoo.service.sample.SampleInventoryService;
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

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;
import static cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 样衣盘点")
@RestController
@RequestMapping("/flymoo/sample-inventory")
@Validated
public class SampleInventoryController {

    @Resource
    private SampleInventoryService sampleInventoryService;

    @PostMapping("/create")
    @Operation(summary = "创建盘点单（快照当前在册样衣）")
    @PreAuthorize("@ss.hasPermission('flymoo:sample-inventory:create')")
    public CommonResult<Long> createInventory(@Valid @RequestBody SampleInventoryCreateReqDTO req) {
        return success(sampleInventoryService.createInventory(getLoginUserId(), req));
    }

    @GetMapping("/page")
    @Operation(summary = "获得盘点单分页")
    @PreAuthorize("@ss.hasPermission('flymoo:sample-inventory:query')")
    public CommonResult<PageResult<SampleInventoryRespDTO>> getInventoryPage(@Valid SampleInventoryPageReqDTO req) {
        return success(sampleInventoryService.getInventoryPage(req));
    }

    @GetMapping("/get")
    @Operation(summary = "获得盘点单详情（含盘点明细）")
    @Parameter(name = "id", description = "盘点单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:sample-inventory:query')")
    public CommonResult<SampleInventoryRespDTO> getInventory(@RequestParam("id") Long id) {
        return success(sampleInventoryService.getInventory(id));
    }

    @PostMapping("/scan")
    @Operation(summary = "录入实盘（编码输入，空仓位=同账面）")
    @PreAuthorize("@ss.hasPermission('flymoo:sample-inventory:scan')")
    public CommonResult<Boolean> scan(@Valid @RequestBody SampleInventoryScanReqDTO req) {
        sampleInventoryService.scan(getLoginUserId(), req);
        return success(true);
    }

    @PostMapping("/complete")
    @Operation(summary = "完成盘点（计算正常/位置差异/盘亏）")
    @PreAuthorize("@ss.hasPermission('flymoo:sample-inventory:complete')")
    public CommonResult<Boolean> complete(@Valid @RequestBody SampleInventoryCompleteReqDTO req) {
        sampleInventoryService.complete(getLoginUserId(), req);
        return success(true);
    }

}

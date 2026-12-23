package cn.iocoder.flymo.module.flymoo.controller.admin.ledger;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;
import cn.iocoder.flymo.module.flymoo.service.ledger.LaunchLedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 款号全链路进度台账")
@RestController
@RequestMapping("/flymoo/launch-ledger")
@Validated
public class LaunchLedgerController {

    @Resource
    private LaunchLedgerService ledgerService;

    @GetMapping("/page")
    @Operation(summary = "获得款号全链路进度台账分页")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-ledger:query')")
    public CommonResult<PageResult<LaunchLedgerRespDTO>> getLedgerPage(@Valid LaunchLedgerPageReqDTO req) {
        return success(ledgerService.getLedgerPage(req));
    }

}

package cn.iocoder.flymo.module.flymoo.controller.admin.style;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import cn.iocoder.flymo.module.flymoo.service.style.LaunchStyleService;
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

@Tag(name = "管理后台 - 上新款式")
@RestController
@RequestMapping("/flymoo/launch-style")
@Validated
public class LaunchStyleController {

    @Resource
    private LaunchStyleService styleService;

    @GetMapping("/list")
    @Operation(summary = "获得流程的款式列表")
    @Parameter(name = "processId", description = "业务主表 id", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-style:query')")
    public CommonResult<List<StyleRespDTO>> getStyleList(@RequestParam("processId") Long processId) {
        return success(styleService.listByProcessId(processId));
    }
    @PostMapping("/confirm")
    @Operation(summary = "确认静物拍摄款式")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-style:confirm')")
    public CommonResult<List<StyleRespDTO>> confirmStyle(@Valid @RequestBody StyleConfirmReqDTO req) {
        return success(styleService.confirm(req));
    }

}
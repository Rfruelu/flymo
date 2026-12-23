package cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputService;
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

@Tag(name = "管理后台 - 上新节点输出")
@RestController
@RequestMapping("/flymoo/launch-node-output")
@Validated
public class LaunchNodeOutputController {

    @Resource
    private LaunchNodeOutputService nodeOutputService;

    @GetMapping("/resolve")
    @Operation(summary = "解析数据引用（流程 + 来源节点 + 款式 + 输出编码）")
    @PreAuthorize("@ss.hasPermission('flymoo:launch-node-output:resolve')")
    public CommonResult<NodeOutputResolveRespDTO> resolveNodeOutput(@Valid NodeOutputResolveReqDTO req) {
        return success(nodeOutputService.resolve(req));
    }

}
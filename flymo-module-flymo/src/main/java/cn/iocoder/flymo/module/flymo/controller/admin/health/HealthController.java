package cn.iocoder.flymo.module.flymo.controller.admin.health;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymo.controller.admin.health.vo.HealthRespVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 飞牛服装健康检查")
@RestController
@RequestMapping("/flymo/health")
@Validated
public class HealthController {

    @GetMapping
    @Operation(summary = "健康检查", description = "返回模块装配状态，用于冒烟验证")
    public CommonResult<HealthRespVO> health() {
        return success(new HealthRespVO("UP"));
    }

}

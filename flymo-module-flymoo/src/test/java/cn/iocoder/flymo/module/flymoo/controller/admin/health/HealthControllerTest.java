package cn.iocoder.flymo.module.flymoo.controller.admin.health;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.health.vo.HealthRespVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HealthControllerTest {

    private final HealthController controller = new HealthController();

    @Test
    void health_returnsUp() {
        CommonResult<HealthRespVO> result = controller.health();

        assertEquals(0, result.getCode());
        assertEquals("UP", result.getData().getStatus());
    }

}

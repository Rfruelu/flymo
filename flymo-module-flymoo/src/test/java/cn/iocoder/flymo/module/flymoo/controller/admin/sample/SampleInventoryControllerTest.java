package cn.iocoder.flymo.module.flymoo.controller.admin.sample;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCompleteReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryScanReqDTO;
import cn.iocoder.flymo.module.flymoo.service.sample.SampleInventoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

/**
 * {@link SampleInventoryController} 的单元测试：响应透传 + 权限点声明
 */
@ExtendWith(MockitoExtension.class)
public class SampleInventoryControllerTest {

    @InjectMocks
    private SampleInventoryController controller;

    @Mock
    private SampleInventoryService inventoryService;

    private String preAuthorizeOf(String methodName, Class<?>... paramTypes) throws NoSuchMethodException {
        Method method = SampleInventoryController.class.getMethod(methodName, paramTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertNotNull(preAuthorize, methodName + " 缺少 @PreAuthorize");
        return preAuthorize.value();
    }

    @Test
    public void testPermissionAnnotations() throws NoSuchMethodException {
        assertEquals("@ss.hasPermission('flymoo:sample-inventory:create')",
                preAuthorizeOf("createInventory", SampleInventoryCreateReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:sample-inventory:query')",
                preAuthorizeOf("getInventoryPage", SampleInventoryPageReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:sample-inventory:query')",
                preAuthorizeOf("getInventory", Long.class));
        assertEquals("@ss.hasPermission('flymoo:sample-inventory:scan')",
                preAuthorizeOf("scan", SampleInventoryScanReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:sample-inventory:complete')",
                preAuthorizeOf("complete", SampleInventoryCompleteReqDTO.class));
    }

    @Test
    public void testGetInventory_passThrough() {
        SampleInventoryRespDTO resp = new SampleInventoryRespDTO();
        resp.setId(66L);
        resp.setInventoryNo("INV-1");
        when(inventoryService.getInventory(66L)).thenReturn(resp);

        CommonResult<SampleInventoryRespDTO> result = controller.getInventory(66L);

        assertEquals(0, result.getCode());
        assertEquals("INV-1", result.getData().getInventoryNo());
    }

}

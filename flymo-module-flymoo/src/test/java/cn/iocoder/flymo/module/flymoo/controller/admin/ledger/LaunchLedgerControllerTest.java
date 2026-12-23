package cn.iocoder.flymo.module.flymoo.controller.admin.ledger;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;
import cn.iocoder.flymo.module.flymoo.service.ledger.LaunchLedgerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LaunchLedgerController} 的单元测试：响应透传 + 权限点声明（权限隔离由 @PreAuthorize 强制）
 */
@ExtendWith(MockitoExtension.class)
public class LaunchLedgerControllerTest {

    @InjectMocks
    private LaunchLedgerController controller;

    @Mock
    private LaunchLedgerService ledgerService;

    @Test
    public void testGetLedgerPage() {
        LaunchLedgerPageReqDTO req = new LaunchLedgerPageReqDTO();
        LaunchLedgerRespDTO row = new LaunchLedgerRespDTO();
        row.setProcessId(100L);
        row.setBusinessKey("BK-1");
        row.setStyleNo("S001");
        when(ledgerService.getLedgerPage(req)).thenReturn(new PageResult<>(List.of(row), 1L));

        CommonResult<PageResult<LaunchLedgerRespDTO>> result = controller.getLedgerPage(req);

        assertEquals(0, result.getCode());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("S001", result.getData().getList().get(0).getStyleNo());
        verify(ledgerService).getLedgerPage(req);
    }

    @Test
    public void testGetLedgerPage_requiresLedgerQueryPermission() throws NoSuchMethodException {
        Method method = LaunchLedgerController.class.getMethod("getLedgerPage", LaunchLedgerPageReqDTO.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("flymoo:launch-ledger:query"));
    }

}

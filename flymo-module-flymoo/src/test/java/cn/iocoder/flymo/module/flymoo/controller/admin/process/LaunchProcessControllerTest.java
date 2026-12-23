package cn.iocoder.flymo.module.flymoo.controller.admin.process;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessPageReqVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessRespVO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/**
 * {@link LaunchProcessController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class LaunchProcessControllerTest {

    @InjectMocks
    private LaunchProcessController controller;

    @Mock
    private LaunchProcessService processService;

    @Test
    public void testCreateProcess() {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        when(processService.create(1L, req)).thenReturn(100L);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            CommonResult<Long> result = controller.createProcess(req);
            assertEquals(0, result.getCode());
            assertEquals(100L, result.getData());
        }
        verify(processService).create(1L, req);
    }

    @Test
    public void testGetProcessPage() {
        LaunchProcessPageReqVO req = new LaunchProcessPageReqVO();
        LaunchProcessDO process = LaunchProcessDO.builder().id(100L).businessKey("BK-1").build();
        when(processService.getProcessPage(req)).thenReturn(new PageResult<>(List.of(process), 1L));

        CommonResult<PageResult<LaunchProcessRespVO>> result = controller.getProcessPage(req);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().getTotal());
        assertEquals("BK-1", result.getData().getList().get(0).getBusinessKey());
    }

    @Test
    public void testGetProcess() {
        LaunchProcessDO process = LaunchProcessDO.builder().id(100L).businessKey("BK-1").build();
        when(processService.getProcess(100L)).thenReturn(process);

        CommonResult<LaunchProcessRespVO> result = controller.getProcess(100L);

        assertEquals(0, result.getCode());
        assertEquals(100L, result.getData().getId());
        assertEquals("BK-1", result.getData().getBusinessKey());
    }

}
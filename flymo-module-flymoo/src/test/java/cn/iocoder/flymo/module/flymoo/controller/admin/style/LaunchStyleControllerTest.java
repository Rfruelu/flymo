package cn.iocoder.flymo.module.flymoo.controller.admin.style;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import cn.iocoder.flymo.module.flymoo.service.style.LaunchStyleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LaunchStyleController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class LaunchStyleControllerTest {

    @InjectMocks
    private LaunchStyleController controller;

    @Mock
    private LaunchStyleService styleService;

    @Test
    public void testGetStyleList() {
        StyleRespDTO style = new StyleRespDTO();
        style.setId(1L);
        style.setStyleNo("S001");
        when(styleService.listByProcessId(100L)).thenReturn(List.of(style));

        CommonResult<List<StyleRespDTO>> result = controller.getStyleList(100L);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals("S001", result.getData().get(0).getStyleNo());
    }
    @Test
    public void testConfirmStyle() {
        StyleConfirmReqDTO req = new StyleConfirmReqDTO();
        req.setProcessId(100L);
        req.setTaskId("task-1");
        when(styleService.confirm(req)).thenReturn(List.of());

        CommonResult<List<StyleRespDTO>> result = controller.confirmStyle(req);

        assertEquals(0, result.getCode());
        verify(styleService).confirm(req);
    }

}
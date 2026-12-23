package cn.iocoder.flymo.module.flymoo.controller.admin.sample;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SamplePageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleTransitionReqDTO;
import cn.iocoder.flymo.module.flymoo.service.sample.SampleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SampleController} 的单元测试：响应透传 + 权限点声明
 */
@ExtendWith(MockitoExtension.class)
public class SampleControllerTest {

    @InjectMocks
    private SampleController controller;

    @Mock
    private SampleService sampleService;

    private String preAuthorizeOf(String methodName, Class<?>... paramTypes) throws NoSuchMethodException {
        Method method = SampleController.class.getMethod(methodName, paramTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertNotNull(preAuthorize, methodName + " 缺少 @PreAuthorize");
        return preAuthorize.value();
    }

    @Test
    public void testPermissionAnnotations() throws NoSuchMethodException {
        assertEquals("@ss.hasPermission('flymoo:sample:query')",
                preAuthorizeOf("getSamplePage", SamplePageReqDTO.class));
        assertEquals("@ss.hasAnyPermissions('flymoo:sample:create', 'flymoo:sample:update')",
                preAuthorizeOf("saveSample", SampleSaveReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:sample:transition')",
                preAuthorizeOf("transitionSample", SampleTransitionReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:sample:query')",
                preAuthorizeOf("getFlowList", Long.class));
        assertEquals("@ss.hasPermission('flymoo:sample:query')",
                preAuthorizeOf("listStyleOptions"));
        assertEquals("@ss.hasPermission('flymoo:sample:return-board')",
                preAuthorizeOf("getReturnBoardCandidates", Integer.class));
        assertEquals("@ss.hasPermission('flymoo:sample:return-board')",
                preAuthorizeOf("previewSalesRule", SampleSalesPreviewReqDTO.class));
    }

    @Test
    public void testGetSamplePage_passThrough() {
        SamplePageReqDTO req = new SamplePageReqDTO();
        SampleRespDTO row = new SampleRespDTO();
        row.setSampleCode("SY-001");
        when(sampleService.getSamplePage(req)).thenReturn(new PageResult<>(List.of(row), 1L));

        CommonResult<PageResult<SampleRespDTO>> result = controller.getSamplePage(req);

        assertEquals(0, result.getCode());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("SY-001", result.getData().getList().get(0).getSampleCode());
    }

    @Test
    public void testSaveSample_passThrough() {
        SampleSaveReqDTO req = new SampleSaveReqDTO();
        when(sampleService.saveSample(req)).thenReturn(88L);

        CommonResult<Long> result = controller.saveSample(req);

        assertEquals(88L, result.getData());
        verify(sampleService).saveSample(req);
    }

    @Test
    public void testPreviewSalesRule_passThrough() {
        SampleSalesPreviewReqDTO req = new SampleSalesPreviewReqDTO();
        SampleSalesPreviewRespDTO resp = new SampleSalesPreviewRespDTO();
        resp.setSalesThreshold(50);
        resp.setRows(List.of());
        when(sampleService.previewSalesRule(req)).thenReturn(resp);

        CommonResult<SampleSalesPreviewRespDTO> result = controller.previewSalesRule(req);

        assertEquals(50, result.getData().getSalesThreshold());
    }

}

package cn.iocoder.flymo.module.flymoo.controller.admin.report;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyOverdueNodeDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportRespDTO;
import cn.iocoder.flymo.module.flymoo.service.report.LaunchEfficiencyReportService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LaunchEfficiencyReportController} 的单元测试：响应透传、Excel 导出响应头、权限点声明
 */
@ExtendWith(MockitoExtension.class)
public class LaunchEfficiencyReportControllerTest {

    @InjectMocks
    private LaunchEfficiencyReportController controller;

    @Mock
    private LaunchEfficiencyReportService reportService;

    private String preAuthorizeOf(String methodName, Class<?>... paramTypes) throws NoSuchMethodException {
        Method method = LaunchEfficiencyReportController.class.getMethod(methodName, paramTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertNotNull(preAuthorize, methodName + " 缺少 @PreAuthorize");
        return preAuthorize.value();
    }

    @Test
    public void testPermissionAnnotations() throws NoSuchMethodException {
        assertEquals("@ss.hasPermission('flymoo:launch-efficiency-report:query')",
                preAuthorizeOf("getReport", LaunchEfficiencyReportReqDTO.class));
        assertEquals("@ss.hasPermission('flymoo:launch-efficiency-report:export')",
                preAuthorizeOf("exportReportExcel", LaunchEfficiencyReportReqDTO.class,
                        HttpServletResponse.class));
    }

    @Test
    public void testGetReport_passThrough() {
        LaunchEfficiencyReportReqDTO req = new LaunchEfficiencyReportReqDTO();
        LaunchEfficiencyReportRespDTO resp = new LaunchEfficiencyReportRespDTO();
        resp.setReportDate(LocalDate.of(2026, 12, 18));
        resp.setStartedProcessCount(2L);
        resp.setAiSuccessRate(new BigDecimal("50.0"));
        when(reportService.getReport(req)).thenReturn(resp);

        CommonResult<LaunchEfficiencyReportRespDTO> result = controller.getReport(req);

        assertEquals(0, result.getCode());
        assertEquals(LocalDate.of(2026, 12, 18), result.getData().getReportDate());
        assertEquals(2L, result.getData().getStartedProcessCount());
        verify(reportService).getReport(req);
    }

    @Test
    public void testReportDate_serializedAsDateString() throws Exception {
        LaunchEfficiencyReportRespDTO resp = new LaunchEfficiencyReportRespDTO();
        resp.setReportDate(LocalDate.of(2026, 12, 18));
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());

        JsonNode json = mapper.readTree(mapper.writeValueAsString(resp));

        assertEquals("2026-12-18", json.get("reportDate").asText());
    }

    @Test
    public void testExportReportExcel_writesHeadersBeforeBodyCommitted() throws Exception {
        LaunchEfficiencyReportReqDTO req = new LaunchEfficiencyReportReqDTO();
        LaunchEfficiencyReportRespDTO resp = new LaunchEfficiencyReportRespDTO();
        resp.setReportDate(LocalDate.of(2026, 12, 18));
        when(reportService.getReport(req)).thenReturn(resp);
        MockHttpServletResponse response = new MockHttpServletResponse() {
            @Override
            public void addHeader(String name, String value) {
                if (getContentAsByteArray().length == 0) {
                    super.addHeader(name, value);
                }
            }

            @Override
            public void setContentType(String type) {
                if (getContentAsByteArray().length == 0) {
                    super.setContentType(type);
                }
            }
        };

        controller.exportReportExcel(req, response);

        assertTrue(response.getContentType().startsWith("application/vnd.ms-excel"));
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;filename="));
    }

    @Test
    public void testExportReportExcel_writesXlsAttachment() throws Exception {
        LaunchEfficiencyReportReqDTO req = new LaunchEfficiencyReportReqDTO();
        LaunchEfficiencyReportRespDTO resp = new LaunchEfficiencyReportRespDTO();
        resp.setReportDate(LocalDate.of(2026, 12, 18));
        resp.setStartedProcessCount(3L);
        resp.setAvgTransferMinutes(new BigDecimal("12.5"));
        resp.setAiSuccessRate(new BigDecimal("66.7"));
        resp.setOverdueNodes(List.of(LaunchEfficiencyOverdueNodeDTO.builder()
                .nodeCode("COPY_REVIEW").overdueCount(2L).maxOverdueMinutes(30L).build()));
        when(reportService.getReport(req)).thenReturn(resp);
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.exportReportExcel(req, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/vnd.ms-excel"));
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;filename="));
        assertTrue(response.getContentAsByteArray().length > 0);
        verify(reportService).getReport(req);
    }

}

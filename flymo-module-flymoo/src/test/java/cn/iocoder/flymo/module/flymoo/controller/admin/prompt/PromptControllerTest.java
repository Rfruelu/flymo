package cn.iocoder.flymo.module.flymoo.controller.admin.prompt;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptUpdateStatusReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PromptController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class PromptControllerTest {

    @InjectMocks
    private PromptController controller;

    @Mock
    private PromptService promptService;

    @Test
    public void testSavePrompt() {
        PromptSaveReqDTO req = new PromptSaveReqDTO();
        req.setCategoryId(10L);
        req.setName("白底图生成");
        when(promptService.savePrompt(req)).thenReturn(200L);

        CommonResult<Long> result = controller.savePrompt(req);

        assertEquals(0, result.getCode());
        assertEquals(200L, result.getData());
    }

    @Test
    public void testUpdatePromptStatus() {
        PromptUpdateStatusReqDTO req = new PromptUpdateStatusReqDTO();
        req.setId(200L);
        req.setStatus(1);

        CommonResult<Boolean> result = controller.updatePromptStatus(req);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(promptService).updatePromptStatus(200L, 1);
    }

    @Test
    public void testDeletePrompt() {
        CommonResult<Boolean> result = controller.deletePrompt(200L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(promptService).deletePrompt(200L);
    }

    @Test
    public void testGetPromptPage() {
        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setStatus(0); // 选择器只取启用项
        LocalDateTime createTime = LocalDateTime.of(2026, 11, 13, 10, 0);
        PromptDO prompt = PromptDO.builder().id(200L).categoryId(10L).templateCode("WHITE_BG").version(2)
                .name("白底图生成")
                .systemPrompt("你是电商摄影助手").userPrompt("生成白底图").negativePrompt("blurry")
                .variables(List.of(PromptVariableDTO.builder().name("styleNo").label("款号")
                        .required(true).defaultValue("A001").build()))
                .targetNode("IMAGE_GENERATION").modelCapability("IMAGE_EDIT").description("静物拍摄节点用")
                .status(0).build();
        prompt.setCreateTime(createTime);
        when(promptService.getPromptPage(req)).thenReturn(new PageResult<>(List.of(prompt), 1L));

        CommonResult<PageResult<PromptRespDTO>> result = controller.getPromptPage(req);

        assertEquals(0, result.getCode());
        assertEquals(1L, result.getData().getTotal());
        PromptRespDTO resp = result.getData().getList().get(0);
        assertEquals(200L, resp.getId());
        assertEquals(10L, resp.getCategoryId());
        assertEquals("WHITE_BG", resp.getTemplateCode());
        assertEquals(2, resp.getVersion());
        assertEquals("白底图生成", resp.getName());
        assertEquals("你是电商摄影助手", resp.getSystemPrompt());
        assertEquals("生成白底图", resp.getUserPrompt());
        assertEquals("blurry", resp.getNegativePrompt());
        assertEquals(1, resp.getVariables().size());
        assertEquals("styleNo", resp.getVariables().get(0).getName());
        assertEquals("IMAGE_GENERATION", resp.getTargetNode());
        assertEquals("IMAGE_EDIT", resp.getModelCapability());
        assertEquals("静物拍摄节点用", resp.getDescription());
        assertEquals(0, resp.getStatus());
        assertEquals(createTime, resp.getCreateTime());
    }

    @Test
    public void testGetPromptVersions() {
        PromptDO v2 = PromptDO.builder().id(201L).categoryId(10L).templateCode("WHITE_BG").version(2)
                .name("白底图生成").status(0).build();
        PromptDO v1 = PromptDO.builder().id(200L).categoryId(10L).templateCode("WHITE_BG").version(1)
                .name("白底图生成").status(0).build();
        when(promptService.getPromptVersions("WHITE_BG")).thenReturn(List.of(v2, v1));

        CommonResult<List<PromptRespDTO>> result = controller.getPromptVersions("WHITE_BG");

        assertEquals(0, result.getCode());
        assertEquals(2, result.getData().size());
        assertEquals(2, result.getData().get(0).getVersion());
        assertEquals(1, result.getData().get(1).getVersion());
        verify(promptService).getPromptVersions("WHITE_BG");
    }

}
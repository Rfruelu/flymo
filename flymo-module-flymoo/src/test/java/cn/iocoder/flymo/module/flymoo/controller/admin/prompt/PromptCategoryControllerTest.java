package cn.iocoder.flymo.module.flymoo.controller.admin.prompt;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptCategoryService;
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
 * {@link PromptCategoryController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class PromptCategoryControllerTest {

    @InjectMocks
    private PromptCategoryController controller;

    @Mock
    private PromptCategoryService promptCategoryService;

    @Test
    public void testSaveCategory() {
        PromptCategorySaveReqDTO req = new PromptCategorySaveReqDTO();
        req.setName("图片生成");
        when(promptCategoryService.saveCategory(req)).thenReturn(100L);

        CommonResult<Long> result = controller.saveCategory(req);

        assertEquals(0, result.getCode());
        assertEquals(100L, result.getData());
    }

    @Test
    public void testDeleteCategory() {
        CommonResult<Boolean> result = controller.deleteCategory(100L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(promptCategoryService).deleteCategory(100L);
    }

    @Test
    public void testGetCategoryList() {
        LocalDateTime createTime = LocalDateTime.of(2026, 11, 13, 10, 0);
        PromptCategoryDO category = PromptCategoryDO.builder()
                .id(100L).name("图片生成").description("AI 生图类提示词").build();
        category.setCreateTime(createTime);
        when(promptCategoryService.getCategoryList()).thenReturn(List.of(category));

        CommonResult<List<PromptCategoryRespDTO>> result = controller.getCategoryList();

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        PromptCategoryRespDTO resp = result.getData().get(0);
        assertEquals(100L, resp.getId());
        assertEquals("图片生成", resp.getName());
        assertEquals("AI 生图类提示词", resp.getDescription());
        assertEquals(createTime, resp.getCreateTime());
    }

}
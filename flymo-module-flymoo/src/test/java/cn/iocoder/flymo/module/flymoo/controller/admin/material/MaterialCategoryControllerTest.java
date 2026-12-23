package cn.iocoder.flymo.module.flymoo.controller.admin.material;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialCategoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MaterialCategoryController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class MaterialCategoryControllerTest {

    @InjectMocks
    private MaterialCategoryController controller;

    @Mock
    private MaterialCategoryService materialCategoryService;

    @Test
    public void testSaveCategory() {
        MaterialCategorySaveReqDTO req = new MaterialCategorySaveReqDTO();
        req.setName("模特");
        req.setType(1);
        when(materialCategoryService.saveCategory(req)).thenReturn(100L);

        CommonResult<Long> result = controller.saveCategory(req);

        assertEquals(0, result.getCode());
        assertEquals(100L, result.getData());
    }

    @Test
    public void testDeleteCategory() {
        CommonResult<Boolean> result = controller.deleteCategory(100L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(materialCategoryService).deleteCategory(100L);
    }

    @Test
    public void testGetCategoryList() {
        MaterialCategoryDO category = MaterialCategoryDO.builder()
                .id(100L).name("模特").type(1).sort(2).status(0).build();
        when(materialCategoryService.getCategoryList(1)).thenReturn(List.of(category));

        CommonResult<List<MaterialCategoryRespDTO>> result = controller.getCategoryList(1);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        MaterialCategoryRespDTO resp = result.getData().get(0);
        assertEquals(100L, resp.getId());
        assertEquals("模特", resp.getName());
        assertEquals(1, resp.getType());
        assertEquals(2, resp.getSort());
        assertEquals(0, resp.getStatus());
    }

}
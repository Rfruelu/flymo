package cn.iocoder.flymo.module.flymoo.controller.admin.material;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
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
 * {@link MaterialController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class MaterialControllerTest {

    @InjectMocks
    private MaterialController controller;

    @Mock
    private MaterialService materialService;

    @Test
    public void testSaveMaterial() {
        MaterialSaveReqDTO req = new MaterialSaveReqDTO();
        req.setCategoryId(10L);
        req.setName("白色连衣裙");
        req.setFileUrl("https://file.example.com/a.png");
        when(materialService.saveMaterial(req)).thenReturn(200L);

        CommonResult<Long> result = controller.saveMaterial(req);

        assertEquals(0, result.getCode());
        assertEquals(200L, result.getData());
    }

    @Test
    public void testUpdateMaterialCategory() {
        CommonResult<Boolean> result = controller.updateMaterialCategory(200L, 20L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(materialService).updateMaterialCategory(200L, 20L);
    }

    @Test
    public void testDeleteMaterial() {
        CommonResult<Boolean> result = controller.deleteMaterial(200L);

        assertEquals(0, result.getCode());
        assertTrue(result.getData());
        verify(materialService).deleteMaterial(200L);
    }

    @Test
    public void testGetMaterialPage() {
        MaterialPageReqDTO req = new MaterialPageReqDTO();
        LocalDateTime createTime = LocalDateTime.of(2026, 11, 13, 10, 0);
        MaterialDO material = MaterialDO.builder().id(200L).categoryId(10L).materialType(1)
                .name("白色连衣裙").fileUrl("https://file.example.com/a.png").resolution("2048x2048")
                .source(1).styleNo("SS26-001").color("白色").build();
        material.setCreateTime(createTime);
        when(materialService.getMaterialPage(req)).thenReturn(new PageResult<>(List.of(material), 1L));

        CommonResult<PageResult<MaterialRespDTO>> result = controller.getMaterialPage(req);

        assertEquals(0, result.getCode());
        assertEquals(1L, result.getData().getTotal());
        MaterialRespDTO resp = result.getData().getList().get(0);
        assertEquals(200L, resp.getId());
        assertEquals(10L, resp.getCategoryId());
        assertEquals(1, resp.getMaterialType());
        assertEquals("白色连衣裙", resp.getName());
        assertEquals("https://file.example.com/a.png", resp.getFileUrl());
        assertEquals("2048x2048", resp.getResolution());
        assertEquals(1, resp.getSource());
        assertEquals("SS26-001", resp.getStyleNo());
        assertEquals("白色", resp.getColor());
        assertEquals(createTime, resp.getCreateTime());
    }

}
package cn.iocoder.flymo.module.flymoo.service.material;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.enums.MaterialSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MaterialServiceImpl} 的单元测试（H2 真实 DB）
 */
@Import(MaterialServiceImpl.class)
public class MaterialServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MaterialServiceImpl materialService;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private MaterialCategoryMapper materialCategoryMapper;

    private Long insertCategory(String name, Integer type) {
        MaterialCategoryDO category = MaterialCategoryDO.builder()
                .name(name).type(type).sort(0).status(0).build();
        materialCategoryMapper.insert(category);
        return category.getId();
    }

    private MaterialSaveReqDTO buildSaveReq(Long categoryId) {
        MaterialSaveReqDTO req = new MaterialSaveReqDTO();
        req.setCategoryId(categoryId);
        req.setName("白色连衣裙");
        req.setFileUrl("https://file.example.com/a.png");
        req.setResolution("2048x2048");
        req.setStyleNo("SS26-001");
        req.setColor("白色");
        return req;
    }

    private MaterialDO insertMaterial(Long categoryId, Integer materialType, String name,
                                      String styleNo, String color) {
        MaterialDO material = MaterialDO.builder().categoryId(categoryId).materialType(materialType)
                .name(name).fileUrl("https://file.example.com/x.png").resolution("1024x1024")
                .source(1).styleNo(styleNo).color(color).build();
        materialMapper.insert(material);
        return material;
    }

    // ========== saveMaterial ==========

    @Test
    public void testSaveMaterial_create_setsTypeFromCategory_sourceDefault() {
        Long categoryId = insertCategory("服装", 2); // 视频分类
        MaterialSaveReqDTO req = buildSaveReq(categoryId);
        req.setSource(null); // 前端显式传 null：服务端兜底缺省 1

        Long id = materialService.saveMaterial(req);

        assertNotNull(id);
        MaterialDO material = materialMapper.selectById(id);
        assertEquals(categoryId, material.getCategoryId());
        // materialType 冗余自所属分类的 type（免 join）
        assertEquals(2, material.getMaterialType());
        // source 缺省 1（上传）
        assertEquals(1, material.getSource());
        assertEquals("白色连衣裙", material.getName());
        assertEquals("https://file.example.com/a.png", material.getFileUrl());
        assertEquals("2048x2048", material.getResolution());
        assertEquals("SS26-001", material.getStyleNo());
        assertEquals("白色", material.getColor());
        assertNotNull(material.getCreateTime());
    }

    @Test
    public void testSaveMaterial_create_sourceGiven3() {
        Long categoryId = insertCategory("道具", 1);
        MaterialSaveReqDTO req = buildSaveReq(categoryId);
        req.setSource(3); // 道具同步

        Long id = materialService.saveMaterial(req);

        MaterialDO material = materialMapper.selectById(id);
        assertEquals(3, material.getSource());
        assertEquals(1, material.getMaterialType());
        assertEquals("https://file.example.com/a.png", material.getFileUrl());
    }

    @Test
    public void testSaveMaterial_create_categoryNotExists() {
        assertServiceException(() -> materialService.saveMaterial(buildSaveReq(999L)),
                MATERIAL_CATEGORY_NOT_EXISTS);

        assertEquals(0L, materialMapper.selectCount());
    }

    @Test
    public void testSaveMaterial_update_success() {
        Long categoryId = insertCategory("服装", 2);
        MaterialDO material = insertMaterial(categoryId, 2, "白色连衣裙", "SS26-001", "白色");
        MaterialSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(material.getId());
        req.setName("白色连衣裙-改");

        Long id = materialService.saveMaterial(req);

        assertEquals(material.getId(), id);
        MaterialDO updated = materialMapper.selectById(id);
        assertEquals("白色连衣裙-改", updated.getName());
        // 更新时同样按所属分类同步 materialType
        assertEquals(2, updated.getMaterialType());
        // 更新不产生新行
        assertEquals(1L, materialMapper.selectCount());
    }

    @Test
    public void testSaveMaterial_update_notExists() {
        Long categoryId = insertCategory("服装", 1);
        MaterialSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(999L);

        assertServiceException(() -> materialService.saveMaterial(req), MATERIAL_NOT_EXISTS);
    }

    // ========== updateMaterialCategory ==========

    @Test
    public void testUpdateMaterialCategory_success() {
        Long oldCategory = insertCategory("服装", 1);
        Long newCategory = insertCategory("道具", 2);
        MaterialDO material = insertMaterial(oldCategory, 1, "白色连衣裙", "SS26-001", "白色");

        materialService.updateMaterialCategory(material.getId(), newCategory);

        MaterialDO updated = materialMapper.selectById(material.getId());
        assertEquals(newCategory, updated.getCategoryId());
        // 改分类时同步冗余 materialType 为新分类 type
        assertEquals(2, updated.getMaterialType());
    }

    @Test
    public void testUpdateMaterialCategory_idempotent() {
        Long oldCategory = insertCategory("服装", 1);
        Long newCategory = insertCategory("道具", 2);
        MaterialDO material = insertMaterial(oldCategory, 1, "白色连衣裙", "SS26-001", "白色");

        materialService.updateMaterialCategory(material.getId(), newCategory);
        materialService.updateMaterialCategory(material.getId(), newCategory);

        MaterialDO updated = materialMapper.selectById(material.getId());
        assertEquals(newCategory, updated.getCategoryId());
        assertEquals(2, updated.getMaterialType());
    }

    @Test
    public void testUpdateMaterialCategory_materialNotExists() {
        Long newCategory = insertCategory("道具", 2);

        assertServiceException(() -> materialService.updateMaterialCategory(999L, newCategory),
                MATERIAL_NOT_EXISTS);
    }

    @Test
    public void testUpdateMaterialCategory_categoryNotExists() {
        Long oldCategory = insertCategory("服装", 1);
        MaterialDO material = insertMaterial(oldCategory, 1, "白色连衣裙", "SS26-001", "白色");

        assertServiceException(() -> materialService.updateMaterialCategory(material.getId(), 999L),
                MATERIAL_CATEGORY_NOT_EXISTS);
    }

    // ========== deleteMaterial ==========

    @Test
    public void testDeleteMaterial_success() {
        Long categoryId = insertCategory("服装", 1);
        MaterialDO material = insertMaterial(categoryId, 1, "白色连衣裙", "SS26-001", "白色");

        materialService.deleteMaterial(material.getId());

        // 逻辑删除后查不到
        assertNull(materialMapper.selectById(material.getId()));
    }

    @Test
    public void testDeleteMaterial_notExists() {
        assertServiceException(() -> materialService.deleteMaterial(999L), MATERIAL_NOT_EXISTS);
    }

    @Test
    public void testDeleteMaterial_removesFromPage() {
        Long categoryId = insertCategory("服装", 1);
        MaterialDO keep = insertMaterial(categoryId, 1, "保留素材", "SS26-001", "白色");
        MaterialDO remove = insertMaterial(categoryId, 1, "删除素材", "SS26-002", "黑色");

        materialService.deleteMaterial(remove.getId());

        PageResult<MaterialDO> page = materialService.getMaterialPage(new MaterialPageReqDTO());
        assertEquals(1L, page.getTotal());
        assertEquals(keep.getId(), page.getList().get(0).getId());
    }

    // ========== registerAiGenerated ==========

    @Test
    public void testRegisterAiGenerated_createsAiCategoryAndSource2() {
        Long id = materialService.registerAiGenerated("AI-1-1.png", "https://file.example.com/ai/a.png", 768, 1024);

        assertNotNull(id);
        MaterialDO material = materialMapper.selectById(id);
        // source=2 AI生成，materialType 冗余自「AI生成」图片分类
        assertEquals(MaterialSourceEnum.AI_GENERATED.getSource(), material.getSource());
        assertEquals(MaterialTypeEnum.IMAGE.getType(), material.getMaterialType());
        assertEquals("768x1024", material.getResolution());
        assertEquals("https://file.example.com/ai/a.png", material.getFileUrl());
        assertEquals("AI-1-1.png", material.getName());
        MaterialCategoryDO category = materialCategoryMapper.selectById(material.getCategoryId());
        assertEquals("AI生成", category.getName());
        assertEquals(MaterialTypeEnum.IMAGE.getType(), category.getType());
        assertEquals(0, category.getStatus());
    }

    @Test
    public void testRegisterAiGenerated_reusesExistingCategory() {
        Long existing = insertCategory("AI生成", MaterialTypeEnum.IMAGE.getType());

        Long first = materialService.registerAiGenerated("a.png", "https://file.example.com/a.png", 64, 64);
        Long second = materialService.registerAiGenerated("b.png", "https://file.example.com/b.png", 32, 32);

        assertEquals(existing, materialMapper.selectById(first).getCategoryId());
        assertEquals(existing, materialMapper.selectById(second).getCategoryId());
        assertEquals(1L, materialCategoryMapper.selectCount());
        assertEquals(2L, materialMapper.selectCount());
    }

    @Test
    public void testRegisterAiGenerated_videoCategoryWithSameNameNotReused() {
        // 同名视频分类不能复用：materialType 会变成 2，图片筛选丢失
        insertCategory("AI生成", MaterialTypeEnum.VIDEO.getType());

        Long id = materialService.registerAiGenerated("a.png", "https://file.example.com/a.png", 64, 64);

        assertEquals(MaterialTypeEnum.IMAGE.getType(), materialMapper.selectById(id).getMaterialType());
        assertEquals(2L, materialCategoryMapper.selectCount());
    }

    @Test
    public void testRegisterAiGenerated_nullDimensionResolutionEmpty() {
        Long id = materialService.registerAiGenerated("a.png", "https://file.example.com/a.png", null, null);

        // resolution 列 NOT NULL：解析不到像素时落空串，不写 "nullxnull"
        assertEquals("", materialMapper.selectById(id).getResolution());
    }

    // ========== getMaterialPage ==========

    @Test
    public void testGetMaterialPage_filterByCategoryId() {
        Long category1 = insertCategory("服装", 1);
        Long category2 = insertCategory("道具", 1);
        MaterialDO target = insertMaterial(category1, 1, "连衣裙", "SS26-001", "白色");
        insertMaterial(category2, 1, "帽子", "SS26-002", "黑色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setCategoryId(category1);
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(target.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialPage_filterByMaterialType() {
        Long category = insertCategory("服装", 1);
        MaterialDO image = insertMaterial(category, 1, "图片素材", "SS26-001", "白色");
        insertMaterial(category, 2, "视频素材", "SS26-002", "黑色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setMaterialType(1);
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(image.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialPage_filterByNameLike() {
        Long category = insertCategory("服装", 1);
        MaterialDO target = insertMaterial(category, 1, "白色连衣裙", "SS26-001", "白色");
        insertMaterial(category, 1, "黑色半身裙", "SS26-002", "黑色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setName("连衣裙"); // 模糊匹配
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(target.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialPage_filterByStyleNoAndColor() {
        Long category = insertCategory("服装", 1);
        MaterialDO target = insertMaterial(category, 1, "连衣裙", "SS26-001", "白色");
        insertMaterial(category, 1, "半身裙", "SS26-002", "黑色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setStyleNo("SS26-001");
        req.setColor("白色");
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(target.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialPage_blankFiltersIgnored() {
        Long category = insertCategory("服装", 1);
        insertMaterial(category, 1, "连衣裙", "SS26-001", "白色");
        insertMaterial(category, 2, "半身裙", "SS26-002", "黑色");

        // 前端未设置的过滤项传空串 ""：eqIfPresent/likeIfPresent 必须忽略，不能当真实过滤值（工单 002 同款回归）
        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setCategoryId(null);
        req.setMaterialType(null);
        req.setName("");
        req.setStyleNo("");
        req.setColor("");
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(2L, page.getTotal());
        assertEquals(2, page.getList().size());
    }

    @Test
    public void testGetMaterialPage_combinedFilters() {
        Long category1 = insertCategory("服装", 1);
        Long category2 = insertCategory("道具", 1);
        MaterialDO target = insertMaterial(category1, 1, "白色连衣裙", "SS26-001", "白色");
        insertMaterial(category1, 1, "白色连衣裙-黑", "SS26-001", "黑色");
        insertMaterial(category2, 1, "白色连衣裙", "SS26-001", "白色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setCategoryId(category1);
        req.setMaterialType(1);
        req.setName("连衣裙");
        req.setStyleNo("SS26-001");
        req.setColor("白色");
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(target.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetMaterialPage_pagination() {
        Long category = insertCategory("服装", 1);
        MaterialDO m1 = insertMaterial(category, 1, "素材1", "SS26-001", "白色");
        MaterialDO m2 = insertMaterial(category, 1, "素材2", "SS26-002", "黑色");
        MaterialDO m3 = insertMaterial(category, 1, "素材3", "SS26-003", "蓝色");

        MaterialPageReqDTO req = new MaterialPageReqDTO();
        req.setPageNo(1);
        req.setPageSize(2);
        PageResult<MaterialDO> page = materialService.getMaterialPage(req);

        // 按 id 倒序：最新两条在第一页
        assertEquals(3L, page.getTotal());
        assertEquals(2, page.getList().size());
        assertEquals(m3.getId(), page.getList().get(0).getId());
        assertEquals(m2.getId(), page.getList().get(1).getId());

        req.setPageNo(2);
        PageResult<MaterialDO> page2 = materialService.getMaterialPage(req);
        assertEquals(3L, page2.getTotal());
        assertEquals(1, page2.getList().size());
        assertEquals(m1.getId(), page2.getList().get(0).getId());
    }

}
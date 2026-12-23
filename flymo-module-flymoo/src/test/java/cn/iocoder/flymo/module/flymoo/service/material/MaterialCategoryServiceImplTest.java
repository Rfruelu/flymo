package cn.iocoder.flymo.module.flymoo.service.material;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MaterialCategoryServiceImpl} 的单元测试（H2 真实 DB）
 */
@Import(MaterialCategoryServiceImpl.class)
public class MaterialCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MaterialCategoryServiceImpl materialCategoryService;

    @Resource
    private MaterialCategoryMapper materialCategoryMapper;

    @Resource
    private MaterialMapper materialMapper;

    private MaterialCategorySaveReqDTO buildSaveReq() {
        MaterialCategorySaveReqDTO req = new MaterialCategorySaveReqDTO();
        req.setName("模特");
        req.setType(1);
        req.setSort(2);
        req.setStatus(0);
        return req;
    }

    private MaterialCategoryDO insertCategory(String name, Integer type, Integer sort) {
        MaterialCategoryDO category = MaterialCategoryDO.builder()
                .name(name).type(type).sort(sort).status(0).build();
        materialCategoryMapper.insert(category);
        return category;
    }

    // ========== saveCategory ==========

    @Test
    public void testSaveCategory_create_success() {
        Long id = materialCategoryService.saveCategory(buildSaveReq());

        assertNotNull(id);
        MaterialCategoryDO category = materialCategoryMapper.selectById(id);
        assertEquals("模特", category.getName());
        assertEquals(1, category.getType());
        assertEquals(2, category.getSort());
        assertEquals(0, category.getStatus());
    }

    @Test
    public void testSaveCategory_create_duplicateName() {
        insertCategory("模特", 1, 0);

        assertServiceException(() -> materialCategoryService.saveCategory(buildSaveReq()),
                MATERIAL_CATEGORY_NAME_DUPLICATE);

        assertEquals(1L, materialCategoryMapper.selectCount());
    }

    @Test
    public void testSaveCategory_create_sameNameDifferentType_allowed() {
        insertCategory("模特", 1, 0);
        MaterialCategorySaveReqDTO req = buildSaveReq();
        req.setType(2); // 视频分类下允许同名

        Long id = materialCategoryService.saveCategory(req);

        assertNotNull(id);
        assertEquals(2L, materialCategoryMapper.selectCount());
    }

    @Test
    public void testSaveCategory_update_success() {
        MaterialCategoryDO category = insertCategory("模特", 1, 2);
        MaterialCategorySaveReqDTO req = buildSaveReq();
        req.setId(category.getId());
        req.setName("模特-新");
        req.setSort(5);

        Long id = materialCategoryService.saveCategory(req);

        assertEquals(category.getId(), id);
        MaterialCategoryDO updated = materialCategoryMapper.selectById(id);
        assertEquals("模特-新", updated.getName());
        assertEquals(1, updated.getType());
        assertEquals(5, updated.getSort());
        // 更新不产生新行
        assertEquals(1L, materialCategoryMapper.selectCount());
    }

    @Test
    public void testSaveCategory_update_sameNameSelf_allowed() {
        MaterialCategoryDO category = insertCategory("模特", 1, 2);
        MaterialCategorySaveReqDTO req = buildSaveReq();
        req.setId(category.getId()); // 同名记录就是自己：不算重复

        assertEquals(category.getId(), materialCategoryService.saveCategory(req));
    }

    @Test
    public void testSaveCategory_update_duplicateName() {
        insertCategory("模特", 1, 0);
        MaterialCategoryDO other = insertCategory("场景", 1, 1);
        MaterialCategorySaveReqDTO req = buildSaveReq();
        req.setId(other.getId()); // 改成已存在的「模特」

        assertServiceException(() -> materialCategoryService.saveCategory(req),
                MATERIAL_CATEGORY_NAME_DUPLICATE);
    }

    @Test
    public void testSaveCategory_update_notExists() {
        MaterialCategorySaveReqDTO req = buildSaveReq();
        req.setId(999L);

        assertServiceException(() -> materialCategoryService.saveCategory(req), MATERIAL_CATEGORY_NOT_EXISTS);
    }

    // ========== deleteCategory ==========

    @Test
    public void testDeleteCategory_success() {
        MaterialCategoryDO category = insertCategory("模特", 1, 0);

        materialCategoryService.deleteCategory(category.getId());

        // 逻辑删除后查不到
        assertNull(materialCategoryMapper.selectById(category.getId()));
    }

    @Test
    public void testDeleteCategory_hasMaterial() {
        MaterialCategoryDO category = insertCategory("服装", 1, 0);
        materialMapper.insert(MaterialDO.builder().categoryId(category.getId()).materialType(1)
                .name("白色连衣裙").fileUrl("https://file.example.com/a.png").resolution("2048x2048")
                .source(1).styleNo("SS26-001").color("白色").build());

        assertServiceException(() -> materialCategoryService.deleteCategory(category.getId()),
                MATERIAL_CATEGORY_HAS_MATERIAL);

        // 拒删后分类仍在
        assertNotNull(materialCategoryMapper.selectById(category.getId()));
    }

    @Test
    public void testDeleteCategory_notExists() {
        assertServiceException(() -> materialCategoryService.deleteCategory(999L), MATERIAL_CATEGORY_NOT_EXISTS);
    }

    // ========== getCategoryList ==========

    @Test
    public void testGetCategoryList_byTypeAndSort() {
        MaterialCategoryDO scene = insertCategory("场景", 1, 2);
        MaterialCategoryDO model = insertCategory("模特", 1, 1);
        insertCategory("口播视频", 2, 0);

        List<MaterialCategoryDO> list = materialCategoryService.getCategoryList(1);

        // 只返回图片分类，按 sort 升序
        assertEquals(2, list.size());
        assertEquals(model.getId(), list.get(0).getId());
        assertEquals(scene.getId(), list.get(1).getId());
    }

    @Test
    public void testGetCategoryList_allTypes() {
        insertCategory("模特", 1, 0);
        insertCategory("口播视频", 2, 0);

        List<MaterialCategoryDO> list = materialCategoryService.getCategoryList(null);

        assertEquals(2, list.size());
    }

    @Test
    public void testGetCategoryList_empty() {
        assertEquals(0, materialCategoryService.getCategoryList(1).size());
    }

}
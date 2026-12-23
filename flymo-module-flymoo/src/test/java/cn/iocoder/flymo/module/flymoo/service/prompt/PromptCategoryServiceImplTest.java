package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_CATEGORY_HAS_PROMPT;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_CATEGORY_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link PromptCategoryServiceImpl} 的单元测试（H2 真实 DB）
 */
@Import(PromptCategoryServiceImpl.class)
public class PromptCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private PromptCategoryServiceImpl promptCategoryService;

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @Resource
    private PromptMapper promptMapper;

    private PromptCategorySaveReqDTO buildSaveReq() {
        PromptCategorySaveReqDTO req = new PromptCategorySaveReqDTO();
        req.setName("图片生成");
        req.setDescription("AI 生图类提示词");
        return req;
    }

    private PromptCategoryDO insertCategory(String name) {
        PromptCategoryDO category = PromptCategoryDO.builder().name(name).description("").build();
        promptCategoryMapper.insert(category);
        return category;
    }

    // ========== saveCategory ==========

    @Test
    public void testSaveCategory_create_success() {
        Long id = promptCategoryService.saveCategory(buildSaveReq());

        assertNotNull(id);
        PromptCategoryDO category = promptCategoryMapper.selectById(id);
        assertEquals("图片生成", category.getName());
        assertEquals("AI 生图类提示词", category.getDescription());
        assertNotNull(category.getCreateTime());
    }

    @Test
    public void testSaveCategory_update_success() {
        PromptCategoryDO category = insertCategory("图片生成");
        PromptCategorySaveReqDTO req = buildSaveReq();
        req.setId(category.getId());
        req.setName("视频生成");
        req.setDescription("AI 视频类提示词");

        Long id = promptCategoryService.saveCategory(req);

        assertEquals(category.getId(), id);
        PromptCategoryDO updated = promptCategoryMapper.selectById(id);
        assertEquals("视频生成", updated.getName());
        assertEquals("AI 视频类提示词", updated.getDescription());
        // 更新不产生新行
        assertEquals(1L, promptCategoryMapper.selectCount());
    }

    @Test
    public void testSaveCategory_update_notExists() {
        PromptCategorySaveReqDTO req = buildSaveReq();
        req.setId(999L);

        assertServiceException(() -> promptCategoryService.saveCategory(req), PROMPT_CATEGORY_NOT_EXISTS);
    }

    // ========== deleteCategory ==========

    @Test
    public void testDeleteCategory_success() {
        PromptCategoryDO category = insertCategory("图片生成");

        promptCategoryService.deleteCategory(category.getId());

        // 逻辑删除后查不到
        assertNull(promptCategoryMapper.selectById(category.getId()));
    }

    @Test
    public void testDeleteCategory_hasPrompt() {
        PromptCategoryDO category = insertCategory("图片生成");
        promptMapper.insert(PromptDO.builder().categoryId(category.getId()).name("白底图")
                .systemPrompt("sys").userPrompt("user").description("").status(0).build());

        assertServiceException(() -> promptCategoryService.deleteCategory(category.getId()),
                PROMPT_CATEGORY_HAS_PROMPT);

        // 拒删后类别仍在
        assertNotNull(promptCategoryMapper.selectById(category.getId()));
    }

    @Test
    public void testDeleteCategory_notExists() {
        assertServiceException(() -> promptCategoryService.deleteCategory(999L), PROMPT_CATEGORY_NOT_EXISTS);
    }

    // ========== getCategoryList ==========

    @Test
    public void testGetCategoryList() {
        PromptCategoryDO first = insertCategory("图片生成");
        PromptCategoryDO second = insertCategory("视频生成");

        List<PromptCategoryDO> list = promptCategoryService.getCategoryList();

        assertEquals(2, list.size());
        assertEquals(first.getId(), list.get(0).getId());
        assertEquals(second.getId(), list.get(1).getId());
    }

    @Test
    public void testGetCategoryList_empty() {
        assertEquals(0, promptCategoryService.getCategoryList().size());
    }

}
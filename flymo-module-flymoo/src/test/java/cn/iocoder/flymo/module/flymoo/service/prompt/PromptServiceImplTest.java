package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link PromptServiceImpl} 的单元测试（H2 真实 DB）
 */
@Import(PromptServiceImpl.class)
public class PromptServiceImplTest extends BaseDbUnitTest {

    @Resource
    private PromptServiceImpl promptService;

    @Resource
    private PromptMapper promptMapper;

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @MockitoBean
    private RedissonClient redissonClient;

    @BeforeEach
    public void setUpLock() {
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
    }

    private Long insertCategory(String name) {
        PromptCategoryDO category = PromptCategoryDO.builder().name(name).description("").build();
        promptCategoryMapper.insert(category);
        return category.getId();
    }

    private PromptSaveReqDTO buildSaveReq(Long categoryId) {
        PromptSaveReqDTO req = new PromptSaveReqDTO();
        req.setCategoryId(categoryId);
        req.setTemplateCode("WHITE_BG");
        req.setName("白底图生成");
        req.setSystemPrompt("你是电商摄影助手");
        req.setUserPrompt("生成白底图：{{styleNo}}");
        req.setDescription("静物拍摄节点用");
        return req;
    }

    private PromptDO insertPrompt(Long categoryId, String name, Integer status) {
        PromptDO prompt = PromptDO.builder().categoryId(categoryId).name(name)
                .systemPrompt("sys").userPrompt("user").description("").status(status).build();
        promptMapper.insert(prompt);
        return prompt;
    }

    // ========== savePrompt ==========

    @Test
    public void testSavePrompt_create_success() {
        Long categoryId = insertCategory("图片生成");

        Long id = promptService.savePrompt(buildSaveReq(categoryId));

        assertNotNull(id);
        PromptDO prompt = promptMapper.selectById(id);
        assertEquals(categoryId, prompt.getCategoryId());
        assertEquals("WHITE_BG", prompt.getTemplateCode());
        assertEquals(1, prompt.getVersion());
        assertEquals("白底图生成", prompt.getName());
        assertEquals("你是电商摄影助手", prompt.getSystemPrompt());
        assertEquals("生成白底图：{{styleNo}}", prompt.getUserPrompt());
        assertEquals("静物拍摄节点用", prompt.getDescription());
        // 状态缺省 0（启用）
        assertEquals(0, prompt.getStatus());
        assertNotNull(prompt.getCreateTime());
    }

    @Test
    public void testSavePrompt_create_statusGiven() {
        Long categoryId = insertCategory("图片生成");
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setStatus(1); // 显式停用

        Long id = promptService.savePrompt(req);

        assertEquals(1, promptMapper.selectById(id).getStatus());
    }

    @Test
    public void testSavePrompt_create_categoryNotExists() {
        assertServiceException(() -> promptService.savePrompt(buildSaveReq(999L)), PROMPT_CATEGORY_NOT_EXISTS);

        assertEquals(0L, promptMapper.selectCount());
    }

    @Test
    public void testSavePrompt_update_createsNewVersion_oldRowImmutable() {
        Long categoryId = insertCategory("图片生成");
        Long v1Id = promptService.savePrompt(buildSaveReq(categoryId));
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(v1Id);
        req.setTemplateCode(null); // 更新沿用原 templateCode
        req.setName("白底图生成-改");
        req.setSystemPrompt("新的系统提示词");
        req.setStatus(1);

        Long v2Id = promptService.savePrompt(req);

        assertNotEquals(v1Id, v2Id);
        // 旧行保持不可变
        PromptDO v1 = promptMapper.selectById(v1Id);
        assertEquals("白底图生成", v1.getName());
        assertEquals("你是电商摄影助手", v1.getSystemPrompt());
        assertEquals("WHITE_BG", v1.getTemplateCode());
        assertEquals(1, v1.getVersion());
        // 新行 version=2，继承 templateCode
        PromptDO v2 = promptMapper.selectById(v2Id);
        assertEquals("白底图生成-改", v2.getName());
        assertEquals("新的系统提示词", v2.getSystemPrompt());
        assertEquals("WHITE_BG", v2.getTemplateCode());
        assertEquals(2, v2.getVersion());
        assertEquals(1, v2.getStatus());
        assertEquals(2L, promptMapper.selectCount());
    }

    @Test
    public void testSavePrompt_update_templateCodeImmutableRejected() {
        Long categoryId = insertCategory("图片生成");
        Long v1Id = promptService.savePrompt(buildSaveReq(categoryId));
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(v1Id);
        req.setTemplateCode("OTHER_CODE");

        assertServiceException(() -> promptService.savePrompt(req), PROMPT_TEMPLATE_CODE_IMMUTABLE);
        assertEquals(1L, promptMapper.selectCount());
    }

    @Test
    public void testSavePrompt_create_invalidTemplateCode() {
        Long categoryId = insertCategory("图片生成");
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setTemplateCode(" ");

        assertServiceException(() -> promptService.savePrompt(req), PROMPT_TEMPLATE_CODE_INVALID);
        assertEquals(0L, promptMapper.selectCount());
    }

    @Test
    public void testSavePrompt_create_invalidVariables() {
        Long categoryId = insertCategory("图片生成");
        PromptSaveReqDTO badName = buildSaveReq(categoryId);
        badName.setVariables(List.of(PromptVariableDTO.builder().name("bad-name").build()));
        assertServiceException(() -> promptService.savePrompt(badName), PROMPT_VARIABLE_INVALID, "bad-name");

        PromptSaveReqDTO duplicated = buildSaveReq(categoryId);
        duplicated.setVariables(List.of(PromptVariableDTO.builder().name("styleNo").build(),
                PromptVariableDTO.builder().name("styleNo").build()));
        assertServiceException(() -> promptService.savePrompt(duplicated), PROMPT_VARIABLE_INVALID,
                "变量名重复：styleNo");
        assertEquals(0L, promptMapper.selectCount());
    }

    @Test
    public void testSavePrompt_create_withVariablesNegativePromptAndMetadata() {
        Long categoryId = insertCategory("图片生成");
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setNegativePrompt("blurry, low quality");
        req.setTargetNode("IMAGE_GENERATION");
        req.setModelCapability("IMAGE_EDIT");
        req.setVariables(List.of(PromptVariableDTO.builder().name("styleNo").label("款号")
                .required(true).build()));

        Long id = promptService.savePrompt(req);

        PromptDO saved = promptMapper.selectById(id);
        assertEquals("blurry, low quality", saved.getNegativePrompt());
        assertEquals("IMAGE_GENERATION", saved.getTargetNode());
        assertEquals("IMAGE_EDIT", saved.getModelCapability());
        assertEquals(1, saved.getVariables().size());
        assertEquals("styleNo", saved.getVariables().get(0).getName());
        assertEquals("款号", saved.getVariables().get(0).getLabel());
        assertTrue(saved.getVariables().get(0).getRequired());
    }

    @Test
    public void testGetPromptVersions_descOrder() {
        Long categoryId = insertCategory("图片生成");
        Long v1Id = promptService.savePrompt(buildSaveReq(categoryId));
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(v1Id);
        req.setTemplateCode("WHITE_BG");
        Long v2Id = promptService.savePrompt(req);

        List<PromptDO> versions = promptService.getPromptVersions("WHITE_BG");

        assertEquals(2, versions.size());
        assertEquals(v2Id, versions.get(0).getId());
        assertEquals(2, versions.get(0).getVersion());
        assertEquals(v1Id, versions.get(1).getId());
        assertEquals(1, versions.get(1).getVersion());
        // 其它模板/空编码不串版本
        assertTrue(promptService.getPromptVersions("").isEmpty());
        assertTrue(promptService.getPromptVersions("NO_SUCH").isEmpty());
    }

    @Test
    public void testSavePrompt_update_notExists() {
        Long categoryId = insertCategory("图片生成");
        PromptSaveReqDTO req = buildSaveReq(categoryId);
        req.setId(999L);

        assertServiceException(() -> promptService.savePrompt(req), PROMPT_NOT_EXISTS);
    }

    // ========== updatePromptStatus ==========

    @Test
    public void testUpdatePromptStatus_success() {
        Long categoryId = insertCategory("图片生成");
        PromptDO prompt = insertPrompt(categoryId, "白底图生成", 0);

        // 启用 -> 停用
        promptService.updatePromptStatus(prompt.getId(), 1);
        assertEquals(1, promptMapper.selectById(prompt.getId()).getStatus());
        // 停用 -> 启用（幂等往返）
        promptService.updatePromptStatus(prompt.getId(), 0);
        assertEquals(0, promptMapper.selectById(prompt.getId()).getStatus());
    }

    @Test
    public void testUpdatePromptStatus_notExists() {
        assertServiceException(() -> promptService.updatePromptStatus(999L, 1), PROMPT_NOT_EXISTS);
    }

    // ========== deletePrompt ==========

    @Test
    public void testDeletePrompt_success() {
        Long categoryId = insertCategory("图片生成");
        PromptDO prompt = insertPrompt(categoryId, "白底图生成", 0);

        promptService.deletePrompt(prompt.getId());

        // 逻辑删除后查不到，且分页不再返回
        assertNull(promptMapper.selectById(prompt.getId()));
        PageResult<PromptDO> page = promptService.getPromptPage(new PromptPageReqDTO());
        assertEquals(0L, page.getTotal());
        assertEquals(0, page.getList().size());
    }

    @Test
    public void testDeletePrompt_notExists() {
        assertServiceException(() -> promptService.deletePrompt(999L), PROMPT_NOT_EXISTS);
    }

    // ========== getPromptPage ==========

    @Test
    public void testGetPromptPage_filterByCategoryId() {
        Long category1 = insertCategory("图片生成");
        Long category2 = insertCategory("视频生成");
        PromptDO prompt1 = insertPrompt(category1, "白底图", 0);
        insertPrompt(category2, "口播视频", 0);

        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setCategoryId(category1);
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(prompt1.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetPromptPage_filterByNameLike() {
        Long categoryId = insertCategory("图片生成");
        PromptDO prompt1 = insertPrompt(categoryId, "白底图生成", 0);
        insertPrompt(categoryId, "模特上身图", 0);

        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setName("白底"); // 模糊匹配
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(prompt1.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetPromptPage_filterByStatus_enabledOnly() {
        Long categoryId = insertCategory("图片生成");
        PromptDO enabled = insertPrompt(categoryId, "启用项", 0);
        insertPrompt(categoryId, "停用项", 1);

        // 选择器口径：status=0 只取启用项
        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setStatus(0);
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(enabled.getId(), page.getList().get(0).getId());
        assertEquals(0, page.getList().get(0).getStatus());
    }

    @Test
    public void testGetPromptPage_combinedFilters() {
        Long category1 = insertCategory("图片生成");
        Long category2 = insertCategory("视频生成");
        PromptDO target = insertPrompt(category1, "白底图生成", 0);
        insertPrompt(category1, "白底图生成-停用", 1);
        insertPrompt(category2, "白底图视频", 0);

        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setCategoryId(category1);
        req.setName("白底");
        req.setStatus(0);
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        assertEquals(1L, page.getTotal());
        assertEquals(target.getId(), page.getList().get(0).getId());
    }

    @Test
    public void testGetPromptPage_blankFiltersIgnored() {
        Long categoryId = insertCategory("图片生成");
        insertPrompt(categoryId, "白底图", 0);
        insertPrompt(categoryId, "模特图", 1);

        // 前端空搜索框传 ""：不能当成真实过滤值（工单 002 同款回归）
        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setCategoryId(null);
        req.setName("");
        req.setStatus(null);
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        assertEquals(2L, page.getTotal());
        assertEquals(2, page.getList().size());
    }

    @Test
    public void testGetPromptPage_pagination() {
        Long categoryId = insertCategory("图片生成");
        PromptDO prompt1 = insertPrompt(categoryId, "提示词1", 0);
        PromptDO prompt2 = insertPrompt(categoryId, "提示词2", 0);
        PromptDO prompt3 = insertPrompt(categoryId, "提示词3", 0);

        PromptPageReqDTO req = new PromptPageReqDTO();
        req.setPageNo(1);
        req.setPageSize(2);
        PageResult<PromptDO> page = promptService.getPromptPage(req);

        // 按 id 倒序：最新两条在第一页
        assertEquals(3L, page.getTotal());
        assertEquals(2, page.getList().size());
        assertEquals(prompt3.getId(), page.getList().get(0).getId());
        assertEquals(prompt2.getId(), page.getList().get(1).getId());

        req.setPageNo(2);
        PageResult<PromptDO> page2 = promptService.getPromptPage(req);
        assertEquals(3L, page2.getTotal());
        assertEquals(1, page2.getList().size());
        assertEquals(prompt1.getId(), page2.getList().get(0).getId());
    }

}
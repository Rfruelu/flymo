package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.REQUIREMENT_FIELD_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LaunchRequirementServiceImpl} 的单元测试（H2）：需求单解析/校验/变量暴露
 */
@Import(LaunchRequirementServiceImpl.class)
public class LaunchRequirementServiceImplTest extends BaseDbUnitTest {

    private static final Long PROCESS_ID = 100L;

    @Resource
    private LaunchRequirementServiceImpl requirementService;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Test
    public void testGetPromptVariables_fromFormDataAndTextOutput_latestWins() {
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(PROCESS_ID).nodeCode("STYLING_PLAN_OUTPUT").taskId("t1")
                .formData(Map.of(
                        "personaRole", "25岁女性",
                        "sceneDesc", "纯白影棚",
                        "actionDesc", "侧身回眸",
                        "colorList", "红色、蓝色"))
                .build());
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(PROCESS_ID).nodeCode("IMAGE_GENERATION_ASSIGN").taskId("t2")
                .formData(Map.of("colorList", "红色、蓝色、白色"))
                .build());
        nodeOutputMapper.insert(LaunchNodeOutputDO.builder()
                .processId(PROCESS_ID).nodeCode("STYLING_PLAN_OUTPUT").styleId(0L)
                .outputCode("compositionDesc").dataType("Text")
                .content("居中构图").taskId("t1").build());

        Map<String, String> variables = requirementService.getPromptVariables(PROCESS_ID);

        assertEquals("25岁女性", variables.get("persona_role"));
        assertEquals("25岁女性", variables.get("personaRole"));
        assertEquals("纯白影棚", variables.get("scene"));
        assertEquals("纯白影棚", variables.get("sceneDesc"));
        assertEquals("侧身回眸", variables.get("action"));
        assertEquals("侧身回眸", variables.get("actionDesc"));
        assertEquals("居中构图", variables.get("composition"));
        assertEquals("居中构图", variables.get("compositionDesc"));
        assertEquals("红色、蓝色、白色", variables.get("color_list"));
        assertEquals("红色、蓝色、白色", variables.get("colorList"));
    }

    @Test
    public void testGetPromptVariables_oldInstanceWithoutStructuredFields_returnsEmpty() {
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(PROCESS_ID).nodeCode("SAMPLE_DELIVERY").taskId("old-task")
                .formData(Map.of("remark", "旧实例备注")).build());

        assertTrue(requirementService.getPromptVariables(PROCESS_ID).isEmpty());
        assertTrue(requirementService.getPromptVariables(999L).isEmpty());
        assertDoesNotThrow(() -> requirementService.validateFormData(Map.<String, Object>of("remark", "旧实例备注")));
        assertDoesNotThrow(() -> requirementService.validateFormData(null));
    }

    @Test
    public void testResolveWithDefaults_explicitNonBlankOverrides() {
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(PROCESS_ID).nodeCode("STYLING_PLAN_OUTPUT").taskId("t1")
                .formData(Map.of("sceneDesc", "纯白影棚", "actionDesc", "侧身回眸"))
                .build());

        Map<String, String> resolved = requirementService.resolveWithDefaults(PROCESS_ID,
                Map.of("action", "正面站立", "scene", " "));

        assertEquals("正面站立", resolved.get("action"));
        assertEquals("纯白影棚", resolved.get("scene"));
        assertEquals("纯白影棚", resolved.get("sceneDesc"));
    }

    @Test
    public void testValidateFormData_rejectsNonStringAndOversize() {
        assertServiceException(
                () -> requirementService.validateFormData(Map.<String, Object>of("colorList", 123)),
                REQUIREMENT_FIELD_INVALID, "colorList 必须为文本");
        assertServiceException(
                () -> requirementService.validateFormData(Map.<String, Object>of("sceneDesc", "场".repeat(2001))),
                REQUIREMENT_FIELD_INVALID, "sceneDesc 不能超过 2000 字");
        assertDoesNotThrow(() -> requirementService.validateFormData(
                Map.<String, Object>of("sceneDesc", "场".repeat(2000))));
    }

}

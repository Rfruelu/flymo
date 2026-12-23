package cn.iocoder.flymo.module.flymoo.service.aigeneration.capability;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNDECLARED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 模型能力矩阵与前置校验测试（工单 030）：覆盖万相文生图 / imageedit / Seedance 2.5+2.0 / 百炼 wan2.7，
 * 校验合法与非法参数、条件必填与互斥、参考图角色组合及未声明字段拒绝；全部离线，不调用付费接口。
 */
public class ModelCapabilityMatrixTest {

    private final ModelCapabilityMatrix matrix = new ModelCapabilityMatrix();
    private final ModelCapabilityValidator validator = new ModelCapabilityValidator();

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return values;
    }

    private void ok(ModelCapability capability, Map<String, Object> values, String prompt, List<String> roles) {
        assertDoesNotThrow(() -> validator.validate(capability, values, prompt, roles));
    }

    private void unsupported(ModelCapability capability, Map<String, Object> values, String prompt, List<String> roles) {
        assertServiceException(() -> validator.validate(capability, values, prompt, roles), AI_PARAM_UNSUPPORTED);
    }

    // ========== 元数据基线 ==========

    @Test
    public void testMatrix_coversAllRequiredModels_withDocSourceAndVerifiedDate() {
        List<String> requiredIds = List.of(
                "WANX_21_T2I", "WANX_21_IMAGE_EDIT",
                "SEEDANCE_25_T2V", "SEEDANCE_25_FIRST_FRAME", "SEEDANCE_25_FIRST_LAST_FRAME", "SEEDANCE_25_REFERENCE",
                "SEEDANCE_20_T2V", "SEEDANCE_20_FIRST_FRAME", "SEEDANCE_20_FIRST_LAST_FRAME", "SEEDANCE_20_REFERENCE",
                "BAILIAN_WAN27_T2V", "BAILIAN_WAN27_I2V");
        for (String id : requiredIds) {
            ModelCapability capability = matrix.byId(id);
            assertNotNull(capability, "missing capability " + id);
            assertNotNull(capability.docUrl(), id);
            assertTrue(capability.docUrl().startsWith("https://"), id);
            assertEquals("2026-12-18", capability.verifiedDate(), id);
            assertFalse(capability.requestParams().isEmpty(), id);
            assertFalse(capability.providerParams().isEmpty(), id);
        }
        assertEquals(requiredIds.size(), matrix.all().size());
    }

    @Test
    public void testMatrix_resolveModelCodes() {
        assertEquals("WANX_21_T2I", matrix.resolveImageGeneration("wanx2.1-t2i-plus").id());
        assertEquals("WANX_21_T2I", matrix.resolveImageGeneration("wanx2.1-t2i-turbo").id());
        assertEquals("WANX_21_T2I", matrix.resolveImageGeneration("wanx2.1-t2i").id());
        assertNull(matrix.resolveImageGeneration("wanx2.1-imageedit"));
        assertEquals("WANX_21_IMAGE_EDIT", matrix.resolveImageEdit("wanx2.1-imageedit").id());

        assertEquals("SEEDANCE_25_T2V", matrix.resolveVideoGeneration("doubao-seedance-2-5-260628", 0).id());
        assertEquals("SEEDANCE_25_FIRST_FRAME", matrix.resolveVideoGeneration("doubao-seedance-2-5-260628", 1).id());
        assertEquals("SEEDANCE_25_FIRST_LAST_FRAME", matrix.resolveVideoGeneration("doubao-seedance-2-5-260628", 2).id());
        assertNull(matrix.resolveVideoGeneration("doubao-seedance-2-5-260628", 3));

        assertEquals("SEEDANCE_20_T2V", matrix.resolveVideoGeneration("doubao-seedance-2-0-260128", 0).id());
        assertEquals("SEEDANCE_20_FIRST_FRAME", matrix.resolveVideoGeneration("doubao-seedance-2-0-260128", 1).id());
        assertEquals("SEEDANCE_20_FIRST_LAST_FRAME", matrix.resolveVideoGeneration("doubao-seedance-2-0-260128", 2).id());
        assertNull(matrix.resolveVideoGeneration("doubao-seedance-2-0-260128", 3));

        assertEquals("BAILIAN_WAN27_T2V", matrix.resolveVideoGeneration("wan2.7-t2v-2026-06-12", 0).id());
        assertEquals("BAILIAN_WAN27_I2V", matrix.resolveVideoGeneration("wan2.7-i2v-2026-04-25", 1).id());
        assertNull(matrix.resolveVideoGeneration("wan2.1-i2v", 1));
        assertNull(matrix.resolveVideoGeneration("doubao-seedance-1-0", 0));

        assertEquals("SEEDANCE_25_REFERENCE", matrix.resolveVideoReference("doubao-seedance-2-5-260628").id());
        assertEquals("SEEDANCE_20_REFERENCE", matrix.resolveVideoReference("doubao-seedance-2-0-260128").id());
        assertNull(matrix.resolveVideoReference("wan2.7-i2v-2026-04-25"));
    }

    // ========== 万相文生图 ==========

    @Test
    public void testWanxT2I_legalAndIllegalParams() {
        ModelCapability cap = matrix.byId("WANX_21_T2I");
        ok(cap, map("sizeTier", "2K", "ratio", "16:9", "count", 4), "a dress", List.of());
        ok(cap, map("sizeTier", "4K", "ratio", "3:4", "count", 1), "a dress", List.of());

        unsupported(cap, map("count", 5), "a dress", List.of());
        unsupported(cap, map("count", 0), "a dress", List.of());
        unsupported(cap, map("ratio", "2:1"), "a dress", List.of());
        unsupported(cap, map("sizeTier", "8K"), "a dress", List.of());
        // 官方文生图无参考图角色
        unsupported(cap, map("ratio", "1:1"), "a dress", List.of("reference_image"));
    }

    @Test
    public void testWanxT2I_promptRequiredAndMaxLength500() {
        ModelCapability cap = matrix.byId("WANX_21_T2I");
        unsupported(cap, map(), "   ", List.of());
        unsupported(cap, map(), "x".repeat(501), List.of());
        ok(cap, map(), "x".repeat(500), List.of());
    }

    @Test
    public void testUndeclaredField_rejectedWithExplicitErrorAndFieldNames() {
        ModelCapability cap = matrix.byId("WANX_21_T2I");
        assertServiceException(() -> validator.validate(cap, map("sizeTier", "1K", "durationSeconds", 5, "foo", "bar"),
                "a dress", List.of()), AI_PARAM_UNDECLARED, "durationSeconds, foo");
    }

    // ========== 万相 imageedit ==========

    @Test
    public void testImageEdit_superResolutionAndMutex() {
        ModelCapability cap = matrix.byId("WANX_21_IMAGE_EDIT");
        Map<String, Object> base = map("function", "super_resolution", "baseImageUrl", "https://x/a.png",
                "upscaleFactor", 4, "n", 1);
        ok(cap, base, "超分", List.of());

        unsupported(cap, map("function", "super_resolution", "baseImageUrl", "https://x/a.png",
                "upscaleFactor", 5), "超分", List.of());
        // upscaleFactor 仅 super_resolution 可用
        unsupported(cap, map("function", "description_edit", "baseImageUrl", "https://x/a.png",
                "upscaleFactor", 2), "换色", List.of());
        // 必填校验
        unsupported(cap, map("baseImageUrl", "https://x/a.png"), "换色", List.of());
        unsupported(cap, map("function", "description_edit"), "换色", List.of());
        unsupported(cap, map("function", "unknown_fn", "baseImageUrl", "https://x/a.png"), "换色", List.of());
    }

    @Test
    public void testImageEdit_maskLocalRedrawConditionalRequired() {
        ModelCapability cap = matrix.byId("WANX_21_IMAGE_EDIT");
        Map<String, Object> withMask = map("function", "description_edit_with_mask",
                "baseImageUrl", "https://x/a.png", "maskImageUrl", "https://x/m.png");
        ok(cap, withMask, "局部重绘", List.of());
        unsupported(cap, map("function", "description_edit_with_mask", "baseImageUrl", "https://x/a.png"),
                "局部重绘", List.of());
        // mask 仅 description_edit_with_mask 允许
        unsupported(cap, map("function", "stylization_all", "baseImageUrl", "https://x/a.png",
                "maskImageUrl", "https://x/m.png"), "换色", List.of());
    }

    @Test
    public void testImageEdit_strengthExpandDoodleRanges() {
        ModelCapability cap = matrix.byId("WANX_21_IMAGE_EDIT");
        ok(cap, map("function", "stylization_all", "baseImageUrl", "https://x/a.png", "strength", 0.5), "换色", List.of());
        ok(cap, map("function", "description_edit", "baseImageUrl", "https://x/a.png", "strength", 1.0), "换色", List.of());
        unsupported(cap, map("function", "description_edit", "baseImageUrl", "https://x/a.png", "strength", 1.5),
                "换色", List.of());
        unsupported(cap, map("function", "expand", "baseImageUrl", "https://x/a.png", "strength", 0.7),
                "扩图", List.of());

        ok(cap, map("function", "expand", "baseImageUrl", "https://x/a.png",
                "topScale", 2.0, "bottomScale", 1.0, "leftScale", 1.5, "rightScale", 2.0), "扩图", List.of());
        unsupported(cap, map("function", "expand", "baseImageUrl", "https://x/a.png", "topScale", 2.5),
                "扩图", List.of());
        unsupported(cap, map("function", "super_resolution", "baseImageUrl", "https://x/a.png", "topScale", 2.0),
                "超分", List.of());

        ok(cap, map("function", "doodle", "baseImageUrl", "https://x/a.png", "isSketch", true), "涂鸦", List.of());
        unsupported(cap, map("function", "doodle", "baseImageUrl", "https://x/a.png", "isSketch", false,
                "strength", 0.5), "涂鸦", List.of());
    }

    @Test
    public void testImageEdit_promptMax800() {
        ModelCapability cap = matrix.byId("WANX_21_IMAGE_EDIT");
        Map<String, Object> base = map("function", "description_edit", "baseImageUrl", "https://x/a.png");
        ok(cap, base, "x".repeat(800), List.of());
        unsupported(cap, base, "x".repeat(801), List.of());
    }

    // ========== Seedance ==========

    @Test
    public void testSeedance20_rangesAndFirstLastRoles() {
        ModelCapability t2v = matrix.byId("SEEDANCE_20_T2V");
        ok(t2v, map("ratio", "adaptive", "durationSeconds", -1, "audioEnabled", true), "dress", List.of());
        ok(t2v, map("ratio", "16:9", "durationSeconds", 15, "audioEnabled", false), "dress", List.of());
        unsupported(t2v, map("ratio", "16:9", "durationSeconds", 3), "dress", List.of());
        unsupported(t2v, map("ratio", "16:9", "durationSeconds", 16), "dress", List.of());
        unsupported(t2v, map("ratio", "2:1", "durationSeconds", 5), "dress", List.of());
        unsupported(t2v, map("ratio", "16:9", "durationSeconds", 5), "dress", List.of("first_frame"));

        ModelCapability firstLast = matrix.byId("SEEDANCE_20_FIRST_LAST_FRAME");
        ok(firstLast, map("ratio", "9:16", "durationSeconds", 5), "dress",
                List.of("first_frame", "last_frame"));
        unsupported(firstLast, map("ratio", "9:16", "durationSeconds", 5), "dress", List.of("first_frame"));
        unsupported(firstLast, map("ratio", "9:16", "durationSeconds", 5), "dress",
                List.of("first_frame", "first_frame"));
        unsupported(firstLast, map("ratio", "9:16", "durationSeconds", 5), "dress", List.of("last_frame"));
        unsupported(firstLast, map("ratio", "9:16", "durationSeconds", 5), "dress", List.of("unknown_role"));
    }

    @Test
    public void testSeedance25_firstFrameRatioMustBeAdaptive() {
        ModelCapability firstFrame = matrix.byId("SEEDANCE_25_FIRST_FRAME");
        ok(firstFrame, map("ratio", "adaptive", "durationSeconds", 5), "dress", List.of("first_frame"));
        unsupported(firstFrame, map("ratio", "16:9", "durationSeconds", 5), "dress", List.of("first_frame"));
        ok(matrix.byId("SEEDANCE_25_T2V"), map("ratio", "16:9", "durationSeconds", 30), "dress", List.of());
        unsupported(matrix.byId("SEEDANCE_25_T2V"), map("ratio", "16:9", "durationSeconds", 31), "dress", List.of());
    }

    @Test
    public void testSeedanceReference_roleLimitsAndAudioOnlyRule() {
        ModelCapability ref25 = matrix.byId("SEEDANCE_25_REFERENCE");
        // 2.5 支持纯音频输入
        ok(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress", List.of("reference_audio"));
        ok(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                List.of("reference_image", "reference_video", "reference_audio"));
        ok(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(30, "reference_image"));
        unsupported(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(31, "reference_image"));
        unsupported(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(11, "reference_video"));
        unsupported(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(11, "reference_audio"));
        unsupported(ref25, map("ratio", "adaptive", "durationSeconds", 5), "dress", List.of());

        ModelCapability ref20 = matrix.byId("SEEDANCE_20_REFERENCE");
        // 2.0 不允许纯音频，必须含至少 1 个参考图或参考视频
        unsupported(ref20, map("ratio", "adaptive", "durationSeconds", 5), "dress", List.of("reference_audio"));
        ok(ref20, map("ratio", "adaptive", "durationSeconds", 5), "dress", List.of("reference_video", "reference_audio"));
        ok(ref20, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(9, "reference_image"));
        unsupported(ref20, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(10, "reference_image"));
        unsupported(ref20, map("ratio", "adaptive", "durationSeconds", 5), "dress",
                java.util.Collections.nCopies(4, "reference_video"));
    }

    // ========== 百炼 wan2.7 视频 ==========

    @Test
    public void testBailianT2V_rangesAudioAndNoRefs() {
        ModelCapability cap = matrix.byId("BAILIAN_WAN27_T2V");
        ok(cap, map("ratio", "16:9", "durationSeconds", 5, "audioEnabled", false), "dress", List.of());
        ok(cap, map("ratio", "3:4", "durationSeconds", 2), "dress", List.of());
        ok(cap, map("ratio", "9:16", "durationSeconds", 15), "dress", List.of());
        unsupported(cap, map("ratio", "2:1", "durationSeconds", 5), "dress", List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 1), "dress", List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 16), "dress", List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5, "audioEnabled", true), "dress", List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5), "dress", List.of("first_frame"));
        unsupported(cap, map("durationSeconds", 5), "dress", List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5), "x".repeat(5001), List.of());
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5), "   ", List.of());
    }

    @Test
    public void testBailianI2V_mediaCombosAndRatioPlaceholder() {
        ModelCapability cap = matrix.byId("BAILIAN_WAN27_I2V");
        Map<String, Object> req = map("ratio", "16:9", "durationSeconds", 5, "audioEnabled", false);
        ok(cap, req, "dress", List.of("first_frame"));
        ok(cap, req, "dress", List.of("first_frame", "last_frame"));
        ok(cap, req, "dress", List.of("first_frame", "driving_audio"));
        ok(cap, req, "dress", List.of("first_frame", "last_frame", "driving_audio"));
        ok(cap, req, "dress", List.of("first_clip"));
        ok(cap, req, "dress", List.of("first_clip", "last_frame"));
        // ratio 官方无，可缺省；缺省时仍合法
        ok(cap, map("durationSeconds", 5), "dress", List.of("first_frame"));
        // 官方非法组合
        unsupported(cap, req, "dress", List.of());
        unsupported(cap, req, "dress", List.of("last_frame"));
        unsupported(cap, req, "dress", List.of("first_frame", "first_clip"));
        unsupported(cap, req, "dress", List.of("first_clip", "first_frame"));
        unsupported(cap, req, "dress", List.of("first_frame", "first_frame"));
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5, "audioEnabled", true), "dress", List.of("first_frame"));
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 16), "dress", List.of("first_frame"));
        unsupported(cap, map("ratio", "2:1", "durationSeconds", 5), "dress", List.of("first_frame"));
        unsupported(cap, map("ratio", "16:9", "durationSeconds", 5), "x".repeat(5001), List.of("first_frame"));
    }


    // ========== 035 参考图角色 / 参数真实下发 ==========

    @Test
    public void testResolveVideoGeneration_roleAware() {
        String s25 = "doubao-seedance-2-5-260628";
        assertEquals("SEEDANCE_25_REFERENCE",
                matrix.resolveVideoGeneration(s25, 1, List.of("reference_image")).id());
        assertEquals("SEEDANCE_25_REFERENCE",
                matrix.resolveVideoGeneration(s25, 2, List.of("reference_video", "reference_audio")).id());
        assertEquals("SEEDANCE_25_FIRST_FRAME",
                matrix.resolveVideoGeneration(s25, 1, List.of("first_frame")).id());
        assertEquals("SEEDANCE_25_FIRST_LAST_FRAME",
                matrix.resolveVideoGeneration(s25, 2, List.of("first_frame", "last_frame")).id());
        assertEquals("BAILIAN_WAN27_I2V",
                matrix.resolveVideoGeneration("wan2.7-i2v-2026-04-25", 2,
                        List.of("first_frame", "driving_audio")).id());
    }

    @Test
    public void testSupportedRefRoles_unionByModel() {
        List<String> seedanceRoles = matrix.supportedRefRoles("doubao-seedance-2-5-260628").stream()
                .map(ModelCapability.RefRoleSpec::role).toList();
        assertTrue(seedanceRoles.containsAll(List.of(
                "first_frame", "last_frame", "reference_image", "reference_video", "reference_audio")));

        List<String> wanRoles = matrix.supportedRefRoles("wan2.7-i2v-2026-04-25").stream()
                .map(ModelCapability.RefRoleSpec::role).toList();
        assertEquals(List.of("first_frame", "last_frame", "driving_audio", "first_clip"), wanRoles);
        assertTrue(matrix.supportedRefRoles((String) null).isEmpty());
    }

    @Test
    public void testForwardedMetadataMatchesVerifiedFields() {
        assertTrue(matrix.byId("WANX_21_T2I").requestParam("negativePrompt").forwarded());
        assertTrue(matrix.byId("WANX_21_T2I").requestParam("seed").forwarded());
        assertTrue(matrix.byId("WANX_21_IMAGE_EDIT").requestParam("seed").forwarded());
        assertFalse(matrix.byId("SEEDANCE_25_T2V").requestParam("negativePrompt") != null);
        assertFalse(matrix.byId("SEEDANCE_25_T2V").requestParam("seed") != null);
        assertTrue(matrix.byId("BAILIAN_WAN27_T2V").requestParam("negativePrompt").forwarded());
        assertTrue(matrix.byId("BAILIAN_WAN27_T2V").requestParam("seed").forwarded());
        assertTrue(matrix.byId("BAILIAN_WAN27_I2V").requestParam("refRoles") != null);
    }

    @Test
    public void testSeedanceAndWan27_negativeSeedAndRefRolesValidation() {
        ModelCapability wanT2v = matrix.byId("BAILIAN_WAN27_T2V");
        ok(wanT2v, map("ratio", "16:9", "durationSeconds", 5, "negativePrompt", "blurry", "seed", 12),
                "dress", List.of());
        unsupported(wanT2v, map("ratio", "16:9", "durationSeconds", 5, "seed", -1), "dress", List.of());
        unsupported(wanT2v, map("ratio", "16:9", "durationSeconds", 5, "negativePrompt", "x".repeat(501)),
                "dress", List.of());

        ModelCapability wanI2v = matrix.byId("BAILIAN_WAN27_I2V");
        ok(wanI2v, map("durationSeconds", 5, "refRoles", List.of("first_frame", "driving_audio"),
                "negativePrompt", "blurry", "seed", 3), "dress", List.of("first_frame", "driving_audio"));
        unsupported(wanI2v, map("durationSeconds", 5, "refRoles", List.of("reference_image")),
                "dress", List.of("reference_image"));

        ModelCapability seedanceRef = matrix.byId("SEEDANCE_25_REFERENCE");
        ok(seedanceRef, map("ratio", "adaptive", "durationSeconds", 5,
                "refRoles", List.of("reference_image", "reference_audio")),
                "dress", List.of("reference_image", "reference_audio"));
    }
}

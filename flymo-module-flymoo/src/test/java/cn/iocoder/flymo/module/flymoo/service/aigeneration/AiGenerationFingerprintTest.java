package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiGenerationFingerprint} 的单元测试：同参稳定、异参区分。
 */
public class AiGenerationFingerprintTest {

    private AiGenParamsDTO imageParams() {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(2);
        return params;
    }

    @Test
    public void testSameRequest_producesSameSha256() {
        String first = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 7L, 1, 66L, imageParams(),
                List.of(11L, 12L), "a white dress");
        String second = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 7L, 1, 66L, imageParams(),
                List.of(11L, 12L), "a white dress");

        assertEquals(first, second);
        assertEquals(64, first.length());
    }

    @Test
    public void testNullStyleIdEqualsZeroStyleId() {
        String nullStyle = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", null, 1, 66L, imageParams(),
                null, "p");
        String zeroStyle = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                null, "p");

        assertEquals(nullStyle, zeroStyle);
    }

    @Test
    public void testRefsOrderMatters() {
        String ordered = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                List.of(11L, 12L), "p");
        String reversed = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                List.of(12L, 11L), "p");

        assertNotEquals(ordered, reversed);
    }

    @Test
    public void testPromptMatters() {
        String first = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                null, "prompt a");
        String second = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                null, "prompt b");

        assertNotEquals(first, second);
    }

    @Test
    public void testParamsModelAndScopeMatter() {
        String base = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(), null, "p");

        AiGenParamsDTO otherCount = imageParams();
        otherCount.setCount(3);
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, otherCount,
                null, "p"));

        AiGenParamsDTO otherTier = imageParams();
        otherTier.setSizeTier("2K");
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, otherTier,
                null, "p"));

        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 67L, imageParams(),
                null, "p"));
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 1L, 1, 66L, imageParams(),
                null, "p"));
        assertNotEquals(base, AiGenerationFingerprint.of(101L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                null, "p"));
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "RETOUCH", 0L, 1, 66L, imageParams(),
                null, "p"));
    }

    @Test
    public void testVideoDurationAndAudioMatter() {
        AiGenParamsDTO base = new AiGenParamsDTO();
        base.setRatio("16:9");
        base.setDurationSeconds(5);
        base.setAudioEnabled(false);
        AiGenParamsDTO audio = new AiGenParamsDTO();
        audio.setRatio("16:9");
        audio.setDurationSeconds(5);
        audio.setAudioEnabled(true);
        AiGenParamsDTO duration = new AiGenParamsDTO();
        duration.setRatio("16:9");
        duration.setDurationSeconds(10);
        duration.setAudioEnabled(false);

        String baseFp = AiGenerationFingerprint.of(100L, "VIDEO_PRODUCTION", 0L, 2, 77L, base, null, "v");
        assertNotEquals(baseFp, AiGenerationFingerprint.of(100L, "VIDEO_PRODUCTION", 0L, 2, 77L, audio, null, "v"));
        assertNotEquals(baseFp, AiGenerationFingerprint.of(100L, "VIDEO_PRODUCTION", 0L, 2, 77L, duration,
                null, "v"));
    }


    @Test
    public void testNewParamsAndRefRolesDifferentiateFingerprint() {
        String base = AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, imageParams(),
                List.of(11L), "p");

        AiGenParamsDTO neg = imageParams();
        neg.setNegativePrompt("blurry");
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, neg,
                List.of(11L), "p"));

        AiGenParamsDTO seed = imageParams();
        seed.setSeed(1);
        assertNotEquals(base, AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, seed,
                List.of(11L), "p"));

        AiGenParamsDTO edit = imageParams();
        edit.setFunction("description_edit");
        edit.setBaseImageUrl("https://x/a.png");
        AiGenParamsDTO editOther = imageParams();
        editOther.setFunction("stylization_all");
        editOther.setBaseImageUrl("https://x/a.png");
        assertNotEquals(AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, edit, null, "p"),
                AiGenerationFingerprint.of(100L, "IMAGE_GENERATION", 0L, 1, 66L, editOther, null, "p"));

        AiGenParamsDTO rolesA = new AiGenParamsDTO();
        rolesA.setRefRoles(List.of("first_frame"));
        AiGenParamsDTO rolesB = new AiGenParamsDTO();
        rolesB.setRefRoles(List.of("reference_image"));
        assertNotEquals(AiGenerationFingerprint.of(100L, "VIDEO_PRODUCTION", 0L, 1, 77L, rolesA,
                List.of(11L), "p"),
                AiGenerationFingerprint.of(100L, "VIDEO_PRODUCTION", 0L, 1, 77L, rolesB, List.of(11L), "p"));
    }
}

package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link AiImageSizeCalculator} 的单元测试：009 原生尺寸 + 超分倍数（4K→3，钳制到 maxFactor）。
 *
 * <p>008 契约变更：原 {@code testCalculate_4kRejectedUntil009}（4K 拒绝）改为 4K 返回 factor=3 的 Plan，
 * 因为 009 用「原生最高尺寸 + 超分」替代「默认拒绝」（详设 §5.8.2）。</p>
 */
public class AiImageSizeCalculatorTest extends BaseMockitoUnitTest {

    private AiImageSizeCalculator calculator;

    @BeforeEach
    public void setUp() {
        calculator = new AiImageSizeCalculator();
        ReflectionTestUtils.setField(calculator, "properties", new FlymooProperties());
    }

    private AiImageSizeCalculator calculatorWith(FlymooProperties properties) {
        AiImageSizeCalculator custom = new AiImageSizeCalculator();
        ReflectionTestUtils.setField(custom, "properties", properties);
        return custom;
    }

    private AiGenParamsDTO params(String sizeTier, String ratio) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier(sizeTier);
        params.setRatio(ratio);
        return params;
    }

    @Test
    public void testCalculate_square1k() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("1K", "1:1"));

        assertEquals(1024, plan.width());
        assertEquals(1024, plan.height());
        assertEquals(1, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_landscape4_3() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("1K", "4:3"));

        assertEquals(1024, plan.width());
        assertEquals(768, plan.height());
    }

    @Test
    public void testCalculate_portrait3_4_longEdgeIsHeight() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("1K", "3:4"));

        assertEquals(768, plan.width());
        assertEquals(1024, plan.height());
    }

    @Test
    public void testCalculate_portrait9_16() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("2K", "9:16"));

        assertEquals(808, plan.width());
        assertEquals(1440, plan.height());
        assertEquals(1, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_landscape16_9() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("2K", "16:9"));

        assertEquals(1440, plan.width());
        assertEquals(808, plan.height());
    }

    @Test
    public void testCalculate_2kCappedByMaxSide() {
        // 档位长边 1440 == maxSide，不超分
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("2K", "1:1"));

        assertEquals(1440, plan.width());
        assertEquals(1440, plan.height());
        assertEquals(1, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_defaultsWhenBlank() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params(null, null));

        assertEquals(1024, plan.width());
        assertEquals(1024, plan.height());
    }

    @Test
    public void testCalculate_shortEdgeRoundedTo8AndClamped() {
        // 极端比例下短边不低于 512
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("1K", "16:9"));

        assertEquals(1024, plan.width());
        assertEquals(576, plan.height());
    }

    @Test
    public void testCalculate_2kPortrait3_4_gen1080x1440Factor1() {
        // 验收：2K + 3:4 → 1080*1440，无需超分
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("2K", "3:4"));

        assertEquals(1080, plan.width());
        assertEquals(1440, plan.height());
        assertEquals(1, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_4kSquare_gen1440Factor3() {
        // 009：4K 不再拒绝，原生 1440 生成 + ×3 超分（ceil(3840/1440)=3）
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("4K", "1:1"));

        assertEquals(1440, plan.width());
        assertEquals(1440, plan.height());
        assertEquals(3, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_4kLandscape16_9_gen1440Factor3() {
        AiImageSizeCalculator.Plan plan = calculator.calculate(params("4K", "16:9"));

        assertEquals(1440, plan.width());
        assertEquals(808, plan.height());
        assertEquals(3, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_factorClampedToMaxFactor() {
        // 8K=7680 → required=ceil(7680/1440)=6，钳制到 maxFactor=4
        FlymooProperties properties = new FlymooProperties();
        properties.getAi().getImage().setTierLongEdge(java.util.Map.of("8K", 7680));
        AiImageSizeCalculator.Plan plan = calculatorWith(properties).calculate(params("8K", "1:1"));

        assertEquals(1440, plan.width());
        assertEquals(4, plan.upscaleFactor());
    }

    @Test
    public void testCalculate_requiredExceedsMaxFactor_planStillClamped() {
        // 口径调和：maxFactor=2 时 4K 执行倍数钳制为 2，但所需倍数仍为 3（create 据此拒绝）
        FlymooProperties properties = new FlymooProperties();
        properties.getAi().getUpscale().setMaxFactor(2);
        AiImageSizeCalculator.Plan plan = calculatorWith(properties).calculate(params("4K", "1:1"));

        assertEquals(2, plan.upscaleFactor());
        assertEquals(3, AiImageSizeCalculator.requiredFactor(3840, 1440));
    }

    @Test
    public void testFactorHelpers_requiredUnclamped_clampedCapped() {
        assertEquals(1, AiImageSizeCalculator.requiredFactor(1024, 1440));
        assertEquals(1, AiImageSizeCalculator.requiredFactor(1440, 1440));
        assertEquals(3, AiImageSizeCalculator.requiredFactor(3840, 1440));
        assertEquals(6, AiImageSizeCalculator.requiredFactor(7680, 1440));
        assertEquals(3, AiImageSizeCalculator.clampedFactor(3840, 1440, 4));
        assertEquals(4, AiImageSizeCalculator.clampedFactor(7680, 1440, 4));
        assertEquals(2, AiImageSizeCalculator.clampedFactor(3840, 1440, 2));
    }

    @Test
    public void testCalculate_unknownTierRejected() {
        assertServiceException(() -> calculator.calculate(params("8K", "1:1")), AI_PARAM_UNSUPPORTED);
    }

    @Test
    public void testCalculate_unknownRatioRejected() {
        assertServiceException(() -> calculator.calculate(params("1K", "21:9")), AI_PARAM_UNSUPPORTED);
    }

}
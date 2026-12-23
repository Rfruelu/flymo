package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Set;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;

/**
 * 图片生成尺寸计算（详设 §5.8.2）：原生生成尺寸 + 超分倍数
 *
 * <p>009：超出模型原生上限的档位（如 4K）不再拒绝，改为「原生最高尺寸生成 + 超分」。
 * 生成长边 {@code min(target, maxSide)}，超分倍数 {@code min(ceil(target/maxSide), maxFactor)}（执行用，已钳制）。
 * 创建校验用「未钳制的所需倍数」{@link #requiredFactor}，二者经 {@link #clampedFactor} 统一口径。</p>
 */
@Component
public class AiImageSizeCalculator {

    private static final String DEFAULT_TIER = "1K";
    private static final String DEFAULT_RATIO = "1:1";
    private static final Set<String> SUPPORTED_RATIOS = Set.of("1:1", "3:4", "4:3", "16:9", "9:16");
    private static final int MIN_SHORT_SIDE = 512;
    private static final int SIZE_STEP = 8;

    @Resource
    private FlymooProperties properties;

    /**
     * 生成尺寸计划：原生尺寸 + 超分倍数（factor=1 表示无需超分）
     */
    public Plan calculate(AiGenParamsDTO params) {
        FlymooProperties.Image config = properties.getAi().getImage();
        String tier = StrUtil.blankToDefault(params == null ? null : params.getSizeTier(), DEFAULT_TIER);
        String ratio = StrUtil.blankToDefault(params == null ? null : params.getRatio(), DEFAULT_RATIO);
        Integer target = config.getTierLongEdge().get(tier);
        if (target == null || !SUPPORTED_RATIOS.contains(ratio)) {
            throw exception(AI_PARAM_UNSUPPORTED);
        }
        int maxSide = config.getMaxSide();
        int maxFactor = properties.getAi().getUpscale().getMaxFactor();
        int[] sides = parseRatio(ratio);
        int longEdge = Math.min(target, maxSide);
        int shortEdge = clamp(roundToStep(longEdge * (double) Math.min(sides[0], sides[1])
                / Math.max(sides[0], sides[1])), MIN_SHORT_SIDE, maxSide);
        int factor = clampedFactor(target, maxSide, maxFactor);
        // 长边落在比例中较大的一侧：横图 width 为长边，竖图 height 为长边
        return sides[0] >= sides[1]
                ? new Plan(longEdge, shortEdge, factor)
                : new Plan(shortEdge, longEdge, factor);
    }

    /**
     * 所需超分倍数（未钳制）：target&lt;=maxSide 时为 1，否则 ceil(target/maxSide)。
     * 创建/重试校验与 capability 可用性判定用此值——超界档位（required&gt;maxFactor）必须拒绝，
     * 不能因执行倍数被钳制到 maxFactor 而误判为可用。
     */
    public static int requiredFactor(int target, int maxSide) {
        return target <= maxSide ? 1 : (int) Math.ceil((double) target / maxSide);
    }

    /**
     * 执行超分倍数（钳制到 maxFactor）：Plan.upscaleFactor 与 capability 展示用此值。
     */
    public static int clampedFactor(int target, int maxSide, int maxFactor) {
        return Math.min(requiredFactor(target, maxSide), maxFactor);
    }

    private int[] parseRatio(String ratio) {
        String[] parts = StrUtil.splitToArray(ratio, ':');
        return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
    }

    private static int roundToStep(double value) {
        return (int) (Math.round(value / SIZE_STEP) * SIZE_STEP);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * 生成尺寸 + 超分倍数（factor=1 无需超分；4K→3，钳制到 maxFactor）
     */
    public record Plan(int width, int height, int upscaleFactor) {
    }

}
package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Schema(description = "管理后台 - AI 生成参数 DTO")
@Data
public class AiGenParamsDTO {

    @Schema(description = "尺寸档位 1K/2K/4K（图片；需模型能力矩阵声明）")
    private String sizeTier;

    @Schema(description = "比例（图片/视频；需模型能力矩阵声明）")
    private String ratio;

    @Schema(description = "数量（图片；按模型能力矩阵取范围，万相文生图 1-4）")
    private Integer count;

    @Schema(description = "时长秒（视频；按模型能力矩阵取范围）")
    private Integer durationSeconds;

    @Schema(description = "音频开关（视频）")
    private Boolean audioEnabled;

    @Schema(description = "负面词（模型能力矩阵开放时下发）")
    private String negativePrompt;

    @Schema(description = "随机种子（模型能力矩阵开放时下发）")
    private Integer seed;

    @Schema(description = "参考素材角色（与 refMaterialIds 顺序一一对应）")
    private List<String> refRoles;

    @Schema(description = "万相通用图像编辑功能")
    private String function;

    @Schema(description = "图像编辑原图 URL")
    private String baseImageUrl;

    @Schema(description = "图像编辑蒙版 URL")
    private String maskImageUrl;

    @Schema(description = "图像编辑生成张数 1-4")
    private Integer n;

    @Schema(description = "图像编辑重绘强度 0.0-1.0")
    private Double strength;

    @Schema(description = "图像编辑顶部扩图比例")
    private Double topScale;

    @Schema(description = "图像编辑底部扩图比例")
    private Double bottomScale;

    @Schema(description = "图像编辑左侧扩图比例")
    private Double leftScale;

    @Schema(description = "图像编辑右侧扩图比例")
    private Double rightScale;

    @Schema(description = "图像编辑超分倍数 1-4")
    private Integer upscaleFactor;

    @Schema(description = "图像编辑涂鸦开关")
    private Boolean isSketch;

    /**
     * 请求中显式携带的已声明字段（用于区分字段缺省与显式传值，避免默认值被误判为携带）。
     */
    @JsonIgnore
    private final Set<String> providedFields = new LinkedHashSet<>();

    /**
     * 请求中无法映射到 DTO 字段的 JSON 属性：不静默丢弃，交由能力矩阵统一拒绝。
     */
    @JsonIgnore
    private final Map<String, Object> undeclaredFields = new LinkedHashMap<>();

    public void setSizeTier(String sizeTier) {
        this.sizeTier = sizeTier;
        markIfPresent("sizeTier", sizeTier);
    }

    public void setRatio(String ratio) {
        this.ratio = ratio;
        markIfPresent("ratio", ratio);
    }

    public void setCount(Integer count) {
        this.count = count;
        markIfPresent("count", count);
    }

    public void setDurationSeconds(Integer durationSeconds) {
        this.durationSeconds = durationSeconds;
        markIfPresent("durationSeconds", durationSeconds);
    }

    public void setAudioEnabled(Boolean audioEnabled) {
        this.audioEnabled = audioEnabled;
        markIfPresent("audioEnabled", audioEnabled);
    }

    public void setNegativePrompt(String negativePrompt) {
        this.negativePrompt = negativePrompt;
        markIfPresent("negativePrompt", negativePrompt);
    }

    public void setSeed(Integer seed) {
        this.seed = seed;
        markIfPresent("seed", seed);
    }

    public void setRefRoles(List<String> refRoles) {
        this.refRoles = refRoles == null ? null : new ArrayList<>(refRoles);
        markIfPresent("refRoles", refRoles);
    }

    public void setFunction(String function) {
        this.function = function;
        markIfPresent("function", function);
    }

    public void setBaseImageUrl(String baseImageUrl) {
        this.baseImageUrl = baseImageUrl;
        markIfPresent("baseImageUrl", baseImageUrl);
    }

    public void setMaskImageUrl(String maskImageUrl) {
        this.maskImageUrl = maskImageUrl;
        markIfPresent("maskImageUrl", maskImageUrl);
    }

    public void setN(Integer n) {
        this.n = n;
        markIfPresent("n", n);
    }

    public void setStrength(Double strength) {
        this.strength = strength;
        markIfPresent("strength", strength);
    }

    public void setTopScale(Double topScale) {
        this.topScale = topScale;
        markIfPresent("topScale", topScale);
    }

    public void setBottomScale(Double bottomScale) {
        this.bottomScale = bottomScale;
        markIfPresent("bottomScale", bottomScale);
    }

    public void setLeftScale(Double leftScale) {
        this.leftScale = leftScale;
        markIfPresent("leftScale", leftScale);
    }

    public void setRightScale(Double rightScale) {
        this.rightScale = rightScale;
        markIfPresent("rightScale", rightScale);
    }

    public void setUpscaleFactor(Integer upscaleFactor) {
        this.upscaleFactor = upscaleFactor;
        markIfPresent("upscaleFactor", upscaleFactor);
    }

    public void setIsSketch(Boolean isSketch) {
        this.isSketch = isSketch;
        markIfPresent("isSketch", isSketch);
    }

    private void markIfPresent(String field, Object value) {
        if (value != null) {
            markProvided(field);
        }
    }

    private void markProvided(String field) {
        providedFields.add(field);
    }

    /**
     * 服务端归一化数量（如缺省补 1）不视为请求携带字段。
     */
    public void normalizeCount(Integer count) {
        this.count = count;
    }

    @JsonIgnore
    public Set<String> getProvidedFields() {
        return providedFields;
    }

    @JsonIgnore
    public Map<String, Object> getUndeclaredFields() {
        return undeclaredFields;
    }

    @JsonAnySetter
    public void putUndeclaredField(String name, Object value) {
        undeclaredFields.put(name, value);
    }

    /**
     * 收集请求实际携带的参数（含未声明字段），供能力矩阵前置校验。
     */
    public Map<String, Object> collectProvidedValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfProvided(values, "sizeTier", sizeTier);
        putIfProvided(values, "ratio", ratio);
        putIfProvided(values, "count", count);
        putIfProvided(values, "durationSeconds", durationSeconds);
        putIfProvided(values, "audioEnabled", audioEnabled);
        putIfProvided(values, "negativePrompt", negativePrompt);
        putIfProvided(values, "seed", seed);
        putIfProvided(values, "refRoles", refRoles);
        putIfProvided(values, "function", function);
        putIfProvided(values, "baseImageUrl", baseImageUrl);
        putIfProvided(values, "maskImageUrl", maskImageUrl);
        putIfProvided(values, "n", n);
        putIfProvided(values, "strength", strength);
        putIfProvided(values, "topScale", topScale);
        putIfProvided(values, "bottomScale", bottomScale);
        putIfProvided(values, "leftScale", leftScale);
        putIfProvided(values, "rightScale", rightScale);
        putIfProvided(values, "upscaleFactor", upscaleFactor);
        putIfProvided(values, "isSketch", isSketch);
        values.putAll(undeclaredFields);
        return values;
    }

    private void putIfProvided(Map<String, Object> values, String field, Object value) {
        if (providedFields.contains(field)) {
            values.put(field, value);
        }
    }

    /**
     * 计划项复制参数时保留原请求的字段携带信息与未声明字段。
     */
    public void copyTrackingFrom(AiGenParamsDTO source) {
        if (source == null) {
            return;
        }
        providedFields.clear();
        providedFields.addAll(source.providedFields);
        undeclaredFields.clear();
        undeclaredFields.putAll(source.undeclaredFields);
    }

}

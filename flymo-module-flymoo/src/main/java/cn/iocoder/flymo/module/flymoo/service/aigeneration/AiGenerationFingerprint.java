package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;

import java.util.List;
import java.util.Objects;

/**
 * 规范请求指纹：相同业务请求（忽略 requestId）得到同一 SHA-256，用于防重复计费。
 */
public final class AiGenerationFingerprint {

    private AiGenerationFingerprint() {
    }

    public static String of(Long processId, String nodeCode, Long styleId, Integer genType, Long modelId,
                            AiGenParamsDTO params, List<Long> refMaterialIds, String promptSnapshot) {
        StringBuilder sb = new StringBuilder();
        append(sb, "processId", processId);
        append(sb, "nodeCode", nodeCode);
        append(sb, "styleId", styleId == null ? 0L : styleId);
        append(sb, "genType", genType == null ? AiGenTypeEnum.IMAGE.getType() : genType);
        append(sb, "modelId", modelId);
        append(sb, "sizeTier", params == null ? null : params.getSizeTier());
        append(sb, "ratio", params == null ? null : params.getRatio());
        append(sb, "count", params == null || params.getCount() == null ? 1 : params.getCount());
        append(sb, "durationSeconds", params == null ? null : params.getDurationSeconds());
        append(sb, "audioEnabled", params == null ? null : params.getAudioEnabled());
        append(sb, "negativePrompt", params == null ? null : params.getNegativePrompt());
        append(sb, "seed", params == null ? null : params.getSeed());
        append(sb, "function", params == null ? null : params.getFunction());
        append(sb, "baseImageUrl", params == null ? null : params.getBaseImageUrl());
        append(sb, "maskImageUrl", params == null ? null : params.getMaskImageUrl());
        append(sb, "n", params == null ? null : params.getN());
        append(sb, "strength", params == null ? null : params.getStrength());
        append(sb, "topScale", params == null ? null : params.getTopScale());
        append(sb, "bottomScale", params == null ? null : params.getBottomScale());
        append(sb, "leftScale", params == null ? null : params.getLeftScale());
        append(sb, "rightScale", params == null ? null : params.getRightScale());
        append(sb, "upscaleFactor", params == null ? null : params.getUpscaleFactor());
        append(sb, "isSketch", params == null ? null : params.getIsSketch());
        sb.append("|refRoles=");
        List<String> refRoles = params == null ? null : params.getRefRoles();
        if (refRoles != null) {
            for (String role : refRoles) {
                sb.append(role == null ? "null" : role).append(',');
            }
        }
        sb.append("|refs=");
        if (refMaterialIds != null) {
            for (Long id : refMaterialIds) {
                sb.append(id == null ? "null" : id).append(',');
            }
        }
        append(sb, "prompt", promptSnapshot);
        return DigestUtil.sha256Hex(sb.toString());
    }

    private static void append(StringBuilder sb, String key, Object value) {
        sb.append('|').append(key).append('=').append(value == null ? "<null>" : value.toString());
    }

    public static boolean sameParams(AiGenParamsDTO a, AiGenParamsDTO b) {
        if (a == null || b == null) {
            return a == b;
        }
        return Objects.equals(a.getSizeTier(), b.getSizeTier())
                && Objects.equals(a.getRatio(), b.getRatio())
                && Objects.equals(a.getCount(), b.getCount())
                && Objects.equals(a.getDurationSeconds(), b.getDurationSeconds())
                && Objects.equals(a.getAudioEnabled(), b.getAudioEnabled())
                && Objects.equals(a.getNegativePrompt(), b.getNegativePrompt())
                && Objects.equals(a.getSeed(), b.getSeed())
                && Objects.equals(a.getRefRoles(), b.getRefRoles())
                && Objects.equals(a.getFunction(), b.getFunction())
                && Objects.equals(a.getBaseImageUrl(), b.getBaseImageUrl())
                && Objects.equals(a.getMaskImageUrl(), b.getMaskImageUrl())
                && Objects.equals(a.getN(), b.getN())
                && Objects.equals(a.getStrength(), b.getStrength())
                && Objects.equals(a.getTopScale(), b.getTopScale())
                && Objects.equals(a.getBottomScale(), b.getBottomScale())
                && Objects.equals(a.getLeftScale(), b.getLeftScale())
                && Objects.equals(a.getRightScale(), b.getRightScale())
                && Objects.equals(a.getUpscaleFactor(), b.getUpscaleFactor())
                && Objects.equals(a.getIsSketch(), b.getIsSketch());
    }

}

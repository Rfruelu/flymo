package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 视频提交上下文：模型配置 + 参数 + 参考素材（URL + 角色）+ 提示词快照（详设 §5.8）
 */
@Data
@Builder
public class GenerationContext {

    private Long modelId;

    /**
     * ai_model.model（服务商真实模型 ID）
     */
    private String model;

    /**
     * ai_api_key.apiKey（鉴权，禁止落日志）
     */
    private String apiKey;

    /**
     * ai_api_key.url
     */
    private String baseUrl;

    private AiGenParamsDTO params;

    /**
     * 参考素材 URL + 角色（视频首帧/尾帧/参考图/参考视频/参考音频等）
     */
    private List<RefMedia> refMedias;

    private String promptSnapshot;

    /**
     * 一条实际下发到上游的参考素材：URL + 能力矩阵角色。
     */
    public record RefMedia(String url, String role) {
    }

}

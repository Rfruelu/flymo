package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 提示词快照：提交/计划预览时固化，记录模板版本与变量值，供任务与计划项不可变保存
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiPromptSnapshot {

    /**
     * 提示词版本行 id；0 = 手填
     */
    private Long promptId;

    /**
     * 模板编码；手填为空串
     */
    private String templateCode;

    /**
     * 模板版本号；手填为 0
     */
    private Integer version;

    /**
     * 变量值快照（已声明的有效值）
     */
    private Map<String, String> variables;

    /**
     * 负面提示词
     */
    private String negativePrompt;

    /**
     * 渲染后的提示词文本（发送给模型/参与指纹）
     */
    private String promptSnapshot;

    public static AiPromptSnapshot manual(String promptText) {
        return AiPromptSnapshot.builder()
                .promptId(0L)
                .templateCode("")
                .version(0)
                .variables(new LinkedHashMap<>())
                .negativePrompt("")
                .promptSnapshot(promptText)
                .build();
    }

}

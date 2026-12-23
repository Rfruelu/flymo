package cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 提示词模板 DO（每行 = 不可变版本；template_code + version 唯一标识版本）
 */
@TableName(value = "flymoo_prompt", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromptDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * 提示词类别 ID
     */
    private Long categoryId;

    /**
     * 模板编码（同一编码多版本）
     */
    private String templateCode;

    /**
     * 版本号（同模板编码从 1 递增）
     */
    private Integer version;

    /**
     * 提示词名称
     */
    private String name;

    /**
     * 系统提示词
     */
    private String systemPrompt;

    /**
     * 用户提示词
     */
    private String userPrompt;

    /**
     * 负面提示词
     */
    private String negativePrompt;

    /**
     * 变量定义
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<PromptVariableDTO> variables;

    /**
     * 目标节点编码（展示元数据）
     */
    private String targetNode;

    /**
     * 模型能力标签（展示元数据）
     */
    private String modelCapability;

    /**
     * 描述
     */
    private String description;

    /**
     * 状态：0 启用 1 停用（工单 007 启停 + 选择器只返回启用项）
     */
    private Integer status;

}

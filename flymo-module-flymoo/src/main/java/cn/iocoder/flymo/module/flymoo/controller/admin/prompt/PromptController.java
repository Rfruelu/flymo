package cn.iocoder.flymo.module.flymoo.controller.admin.prompt;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptUpdateStatusReqDTO;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptAssistService;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 提示词")
@RestController
@RequestMapping("/flymoo/prompt")
@Validated
public class PromptController {

    @Resource
    private PromptService promptService;

    @Resource
    private PromptAssistService promptAssistService;

    @PostMapping("/save")
    @Operation(summary = "保存提示词（id 空=新增 v1，非空=基于原模板生成新版本）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:prompt:create', 'flymoo:prompt:update')")
    public CommonResult<Long> savePrompt(@Valid @RequestBody PromptSaveReqDTO req) {
        return success(promptService.savePrompt(req));
    }

    @PutMapping("/update-status")
    @Operation(summary = "提示词版本启停（0 启用 1 停用）")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt:update')")
    public CommonResult<Boolean> updatePromptStatus(@Valid @RequestBody PromptUpdateStatusReqDTO req) {
        promptService.updatePromptStatus(req.getId(), req.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除提示词版本（逻辑删除）")
    @Parameter(name = "id", description = "提示词版本编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt:delete')")
    public CommonResult<Boolean> deletePrompt(@RequestParam("id") Long id) {
        promptService.deletePrompt(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得提示词版本分页（选择器传 status=0 只取启用项）")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt:query')")
    public CommonResult<PageResult<PromptRespDTO>> getPromptPage(@Valid PromptPageReqDTO req) {
        return success(BeanUtils.toBean(promptService.getPromptPage(req), PromptRespDTO.class));
    }

    @GetMapping("/versions")
    @Operation(summary = "获得某模板编码的全部不可变版本（版本倒序）")
    @Parameter(name = "templateCode", description = "模板编码", required = true, example = "WHITE_BG")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt:query')")
    public CommonResult<List<PromptRespDTO>> getPromptVersions(@RequestParam("templateCode") String templateCode) {
        return success(BeanUtils.toBean(promptService.getPromptVersions(templateCode), PromptRespDTO.class));
    }

    @PostMapping("/assist")
    @Operation(summary = "AI 辅助扩写提示词（仅返回建议，人工确认后才使用）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:prompt:update', 'flymoo:ai-generation:create')")
    public CommonResult<PromptAssistRespDTO> assistPrompt(@Valid @RequestBody PromptAssistReqDTO req) {
        return success(promptAssistService.assist(req));
    }

}

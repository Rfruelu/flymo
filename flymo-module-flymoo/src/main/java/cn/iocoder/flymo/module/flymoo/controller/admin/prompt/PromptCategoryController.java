package cn.iocoder.flymo.module.flymoo.controller.admin.prompt;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptCategoryService;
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

@Tag(name = "管理后台 - 提示词类别")
@RestController
@RequestMapping("/flymoo/prompt-category")
@Validated
public class PromptCategoryController {

    @Resource
    private PromptCategoryService promptCategoryService;

    @PostMapping("/save")
    @Operation(summary = "保存提示词类别（id 空=新增，非空=更新）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:prompt-category:create', 'flymoo:prompt-category:update')")
    public CommonResult<Long> saveCategory(@Valid @RequestBody PromptCategorySaveReqDTO req) {
        return success(promptCategoryService.saveCategory(req));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除提示词类别（类别下存在提示词时拒删）")
    @Parameter(name = "id", description = "类别编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt-category:delete')")
    public CommonResult<Boolean> deleteCategory(@RequestParam("id") Long id) {
        promptCategoryService.deleteCategory(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得提示词类别列表")
    @PreAuthorize("@ss.hasPermission('flymoo:prompt-category:query')")
    public CommonResult<List<PromptCategoryRespDTO>> getCategoryList() {
        return success(BeanUtils.toBean(promptCategoryService.getCategoryList(), PromptCategoryRespDTO.class));
    }

}
package cn.iocoder.flymo.module.flymoo.controller.admin.material;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialCategoryService;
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

@Tag(name = "管理后台 - 素材分类")
@RestController
@RequestMapping("/flymoo/material-category")
@Validated
public class MaterialCategoryController {

    @Resource
    private MaterialCategoryService materialCategoryService;

    @PostMapping("/save")
    @Operation(summary = "保存素材分类（id 空=新增，非空=更新）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:material-category:create', 'flymoo:material-category:update')")
    public CommonResult<Long> saveCategory(@Valid @RequestBody MaterialCategorySaveReqDTO req) {
        return success(materialCategoryService.saveCategory(req));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除素材分类（分类下存在素材时拒删）")
    @Parameter(name = "id", description = "分类编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:material-category:delete')")
    public CommonResult<Boolean> deleteCategory(@RequestParam("id") Long id) {
        materialCategoryService.deleteCategory(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得素材分类列表")
    @Parameter(name = "type", description = "素材类型：1 图片 2 视频", example = "1")
    @PreAuthorize("@ss.hasPermission('flymoo:material-category:query')")
    public CommonResult<List<MaterialCategoryRespDTO>> getCategoryList(
            @RequestParam(value = "type", required = false) Integer type) {
        return success(BeanUtils.toBean(materialCategoryService.getCategoryList(type), MaterialCategoryRespDTO.class));
    }

}
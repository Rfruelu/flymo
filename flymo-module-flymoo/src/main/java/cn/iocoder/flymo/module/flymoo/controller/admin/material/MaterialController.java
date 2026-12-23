package cn.iocoder.flymo.module.flymoo.controller.admin.material;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.flymo.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 素材")
@RestController
@RequestMapping("/flymoo/material")
@Validated
public class MaterialController {

    @Resource
    private MaterialService materialService;

    @PostMapping("/save")
    @Operation(summary = "保存素材（id 空=新增，非空=更新；materialType 冗余自分类）")
    @PreAuthorize("@ss.hasAnyPermissions('flymoo:material:create', 'flymoo:material:update')")
    public CommonResult<Long> saveMaterial(@Valid @RequestBody MaterialSaveReqDTO req) {
        return success(materialService.saveMaterial(req));
    }

    @PostMapping("/update-category")
    @Operation(summary = "素材改分类（同步冗余 materialType）")
    @Parameters({
            @Parameter(name = "id", description = "素材编号", required = true, example = "1024"),
            @Parameter(name = "categoryId", description = "新分类编号", required = true, example = "2048")
    })
    @PreAuthorize("@ss.hasPermission('flymoo:material:update')")
    public CommonResult<Boolean> updateMaterialCategory(@RequestParam("id") Long id,
                                                        @RequestParam("categoryId") Long categoryId) {
        materialService.updateMaterialCategory(id, categoryId);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除素材（逻辑删除）")
    @Parameter(name = "id", description = "素材编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('flymoo:material:delete')")
    public CommonResult<Boolean> deleteMaterial(@RequestParam("id") Long id) {
        materialService.deleteMaterial(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得素材分页")
    @PreAuthorize("@ss.hasPermission('flymoo:material:query')")
    public CommonResult<PageResult<MaterialRespDTO>> getMaterialPage(@Valid MaterialPageReqDTO req) {
        return success(BeanUtils.toBean(materialService.getMaterialPage(req), MaterialRespDTO.class));
    }

}
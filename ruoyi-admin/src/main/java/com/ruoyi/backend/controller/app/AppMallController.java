package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "AppMall", description = "App 商城配件接口")
@RestController
@RequestMapping("/app/mall")
@RequiredArgsConstructor
public class AppMallController {

    private final IDistAccessoryService distAccessoryService;

    @Operation(summary = "查询商城配件列表", description = "分页查询已上架配件商品，可按商品名称和分类过滤。")
    @GetMapping("/list")
    public AjaxResult list(
            @Parameter(description = "页码", example = "1")
            @RequestParam(defaultValue = "1") Integer pageNum,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") Integer pageSize,
            @Parameter(description = "配件名称，支持模糊查询", example = "充电")
            @RequestParam(required = false) String accessoryName,
            @Parameter(description = "配件分类编码", example = "1")
            @RequestParam(required = false) Integer categoryType) {
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setAccessoryName(accessoryName);
        pageDTO.setStatus("0");
        if (categoryType != null) {
            pageDTO.setCategoryType(CategoryType.getByCode(categoryType));
        }
        IPage<DistAccessory> result = distAccessoryService.listPage(pageDTO);

        List<MallAccessoryVo> voList = result.getRecords().stream()
                .map(this::toVo)
                .collect(Collectors.toList());

        MallAccessoryPageVO data = new MallAccessoryPageVO();
        data.setTotal(result.getTotal());
        data.setPages(result.getPages());
        data.setCurrent(result.getCurrent());
        data.setSize(result.getSize());
        data.setRecords(voList);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询商城配件详情", description = "根据配件商品 ID 查询已上架商品详情。")
    @GetMapping("/{id}")
    public AjaxResult detail(
            @Parameter(description = "配件商品 ID", required = true, example = "1001")
            @PathVariable Long id) {
        DistAccessory accessory = distAccessoryService.getById(id);
        if (accessory == null || !"0".equals(accessory.getStatus())) {
            return AjaxResult.error("商品不存在");
        }
        return AjaxResult.success(toVo(accessory));
    }

    private MallAccessoryVo toVo(DistAccessory entity) {
        MallAccessoryVo vo = new MallAccessoryVo();
        vo.setId(entity.getId());
        vo.setCategoryType(entity.getCategoryType() != null ? entity.getCategoryType().getCode() : null);
        vo.setCategoryTypeName(entity.getCategoryType() != null ? entity.getCategoryType().getName() : null);
        vo.setAccessoryName(entity.getAccessoryName());
        vo.setAccessoryImage(entity.getAccessoryImage());
        vo.setApplicableModel(entity.getApplicableModel());
        vo.setSpecification(entity.getSpecification());
        vo.setWarrantyDesc(entity.getWarrantyDesc());
        vo.setPrice(entity.getPrice());
        vo.setMarketPrice(entity.getMarketPrice());
        vo.setStock(entity.getStock());
        vo.setUnit(entity.getUnit());
        vo.setTags(entity.getTags());
        return vo;
    }
}

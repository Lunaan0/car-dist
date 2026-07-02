package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.common.core.domain.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/app/mall")
@RequiredArgsConstructor
public class AppMallController {

    private final IDistAccessoryService distAccessoryService;

    @GetMapping("/list")
    public AjaxResult list(@RequestParam(defaultValue = "1") Integer pageNum,
                           @RequestParam(defaultValue = "10") Integer pageSize,
                           @RequestParam(required = false) String accessoryName,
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

        Map<String, Object> data = new HashMap<>();
        data.put("total", result.getTotal());
        data.put("pages", result.getPages());
        data.put("current", result.getCurrent());
        data.put("size", result.getSize());
        data.put("records", voList);
        return AjaxResult.success(data);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        DistAccessory accessory = distAccessoryService.getById(id);
        if (accessory == null) {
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
        vo.setPrice(entity.getPrice());
        vo.setMarketPrice(entity.getMarketPrice());
        vo.setStock(entity.getStock());
        vo.setUnit(entity.getUnit());
        vo.setTags(entity.getTags());
        return vo;
    }
}
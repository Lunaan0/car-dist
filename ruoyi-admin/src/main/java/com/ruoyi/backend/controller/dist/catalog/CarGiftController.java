package com.ruoyi.backend.controller.dist.catalog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarGift;
import com.ruoyi.backend.entity.dto.CarGiftQueryDTO;
import com.ruoyi.backend.entity.dto.CarGiftSaveDTO;
import com.ruoyi.backend.entity.vo.CarGiftOptionVO;
import com.ruoyi.backend.service.CarGiftService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 汽车配套礼品库管理入口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/car-gift")
public class CarGiftController {

    private final CarGiftService carGiftService;

    @PreAuthorize("@ss.hasPermi('dist:gift-catalog:list')")
    @GetMapping("/list")
    public Result<IPage<CarGift>> list(@Valid CarGiftQueryDTO queryDTO) {
        return Result.success(carGiftService.listPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:gift-catalog:query')")
    @GetMapping("/{id}")
    public Result<CarGift> getInfo(@PathVariable Long id) {
        return Result.success(carGiftService.getInfo(id));
    }

    @PreAuthorize("@ss.hasAnyPermi('dist:gift-catalog:list,dist:car-gift:add,dist:car-gift:edit')")
    @GetMapping("/options")
    public Result<List<CarGiftOptionVO>> options() {
        return Result.success(carGiftService.listEnabledOptions());
    }

    @PreAuthorize("@ss.hasPermi('dist:gift-catalog:add')")
    @Log(title = "汽车礼品库", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Valid @RequestBody CarGiftSaveDTO saveDTO) {
        carGiftService.add(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:gift-catalog:edit')")
    @Log(title = "汽车礼品库", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody CarGiftSaveDTO saveDTO) {
        carGiftService.edit(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:gift-catalog:remove')")
    @Log(title = "汽车礼品库", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        carGiftService.remove(ids);
        return Result.success();
    }
}

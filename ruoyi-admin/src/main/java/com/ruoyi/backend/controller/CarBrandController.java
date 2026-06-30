package com.ruoyi.backend.controller;

import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.backend.entity.domain.CarBrand;
import com.ruoyi.backend.entity.dto.CarBrandPageDTO;
import com.ruoyi.backend.service.ICarBrandService;

@RestController
@RequestMapping("/brand")
public class CarBrandController
{
    @Autowired
    private ICarBrandService carBrandService;

    @PreAuthorize("@ss.hasPermi('brand:list')")
    @PostMapping("/list")
    public Result<IPage<CarBrand>> list(@RequestBody CarBrandPageDTO pageDTO)
    {
        IPage<CarBrand> result = carBrandService.listPage(pageDTO);
        return Result.success(result);
    }

    @Log(title = "品牌管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('brand:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, CarBrand carBrand)
    {
        List<CarBrand> list = carBrandService.list();
        ExcelUtil<CarBrand> util = new ExcelUtil<CarBrand>(CarBrand.class);
        util.exportExcel(response, list, "品牌数据");
    }

    @PreAuthorize("@ss.hasPermi('brand:query')")
    @GetMapping(value = "/{id}")
    public Result<CarBrand> getInfo(@PathVariable Long id)
    {
        return Result.success(carBrandService.getById(id));
    }

    @PreAuthorize("@ss.hasPermi('brand:add')")
    @Log(title = "品牌管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody CarBrand carBrand)
    {
        carBrandService.addCarBrand(carBrand);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('brand:edit')")
    @Log(title = "品牌管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody CarBrand carBrand)
    {
        carBrandService.editCarBrand(carBrand);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('brand:remove')")
    @Log(title = "品牌管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids)
    {
        carBrandService.removeCarBrand(ids);
        return Result.success();
    }
}
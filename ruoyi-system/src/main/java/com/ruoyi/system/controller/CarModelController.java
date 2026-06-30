package com.ruoyi.system.controller;


import com.ruoyi.common.core.domain.Result;
import com.ruoyi.system.domain.CarModel;
import com.ruoyi.system.domain.dto.CalculatePriceDto;
import com.ruoyi.system.domain.vo.CalculatePriceVo;
import com.ruoyi.system.domain.vo.CarModelVo;
import com.ruoyi.system.service.ICarModelService;
import com.ruoyi.system.service.PriceCalculateService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;
import java.util.Collections;
import java.util.List;

/**
 * <p>
 * 车型主数据 前端控制器
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@RestController
@RequestMapping("/car-model")
@RequiredArgsConstructor
public class CarModelController {

    private final ICarModelService carModelService;
    private final PriceCalculateService priceCalculateService;
    @PostMapping("/calculatePrice")
    public Result<CalculatePriceVo> calculatePrice(@RequestBody @Valid CalculatePriceDto dto) {
        CalculatePriceVo vo = priceCalculateService.calculate(dto);
        return Result.success(vo);
    }

    @GetMapping("/{id}")
//    @PreAuthorize("@ss.hasPermi('brand:query')")
    public Result<CarModelVo> getInfoById(@PathVariable("id") Long id){
        CarModelVo vo = carModelService.getInfoById(id);
        if(vo == null){
            return Result.error("未找到该数据");
        }
        return Result.success(vo);
    }

    @GetMapping("/list")
//    @PreAuthorize("@ss.hasPermi('brand:list')")   // 或你模块对应的权限标识
    public Result<List<CarModelVo>> getList(@RequestParam(required = false) Integer statusCode){
        List<CarModelVo> list = carModelService.getList(statusCode);
        if(CollectionUtils.isEmpty(list)){
            return Result.success(Collections.emptyList());
        }
        return Result.success(list);
    }



}

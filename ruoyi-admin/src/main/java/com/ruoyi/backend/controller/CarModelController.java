package com.ruoyi.backend.controller;

import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.enums.CarStatus;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.core.domain.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * <p>
 * 车型主数据前端控制器
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@RestController
@RequestMapping("/car-model")
@RequiredArgsConstructor
public class CarModelController {

    /**
     * 旧列表协议没有分页元数据，保留足够大的兼容上限以覆盖车型目录，
     * 同时避免错误的超大页参数被下推为数据库的近乎全表读取。
     */
    private static final int LEGACY_LIST_LIMIT = 1000;

    private final ICarModelService carModelService;
    private final PriceCalculateService priceCalculateService;

    @PostMapping("/calculatePrice")
    public Result<CalculatePriceVo> calculatePrice(@RequestBody @Valid CalculatePriceDto dto) {
        CalculatePriceVo vo = priceCalculateService.calculate(dto);
        return Result.success(vo);
    }

    @GetMapping("/{id}")
    public Result<CarModelDetailVo> getInfoById(@PathVariable("id") Long id){
        CarModelDetailVo vo = carModelService.getInfoById(id);
        if(vo == null){
            return Result.error("未找到该数据");
        }
        return Result.success(vo);
    }

    @GetMapping("/list")
    public Result<List<CarModelVo>> getList(@RequestParam(required = false) Integer statusCode){
        // This legacy management endpoint keeps its list-shaped response. The App
        // endpoint owns normal pagination; use one bounded service page here only
        // to preserve existing back-office consumers during that migration.
        List<CarModelVo> list = carModelService.getList(statusCode, 1, LEGACY_LIST_LIMIT).getRecords();
        if(CollectionUtils.isEmpty(list)){
            return Result.success(Collections.emptyList());
        }
        return Result.success(list);
    }
}

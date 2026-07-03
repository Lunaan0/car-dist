package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.core.domain.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * @author Liuwl
 * @since 2026/7/3
 */
@RestController
@RequestMapping("/app/car")
@RequiredArgsConstructor
public class AppCarController {
    private final ICarModelService carModelService;
    private final PriceCalculateService priceCalculateService;

    @PostMapping("/calculatePrice")
    public Result<CalculatePriceVo> calculatePrice(@RequestBody @Valid CalculatePriceDto dto) {
        CalculatePriceVo vo = priceCalculateService.calculate(dto);
        return Result.success(vo);
    }

    @GetMapping("/list")
    public Result<List<CarModelVo>> getList(@RequestParam(required = false) Integer statusCode){
        List<CarModelVo> list = carModelService.getList(statusCode);
        return Result.success(list);
    }

    @GetMapping("/{id}")
    public Result<CarModelDetailVo> getInfoById(@PathVariable("id") Long id){
        CarModelDetailVo vo = carModelService.getInfoById(id);
        if(vo == null){
            return Result.error("未找到该数据");
        }
        return Result.success(vo);
    }
}

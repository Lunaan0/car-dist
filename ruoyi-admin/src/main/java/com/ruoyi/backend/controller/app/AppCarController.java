package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "AppCar", description = "App 车型列表、车型详情和价格试算接口")
@RestController
@RequestMapping("/app/car")
@RequiredArgsConstructor
public class AppCarController {

    private final ICarModelService carModelService;
    private final PriceCalculateService priceCalculateService;

    @Operation(summary = "车辆价格试算", description = "根据车型、配置版本、首付比例和分期年限计算首付、贷款、月供等价格信息。")
    @PostMapping("/calculatePrice")
    public Result<CalculatePriceVo> calculatePrice(@RequestBody @Valid CalculatePriceDto dto) {
        CalculatePriceVo vo = priceCalculateService.calculate(dto);
        return Result.success(vo);
    }

    @Operation(summary = "查询车型列表", description = "查询 App 展示用车型列表，可通过 statusCode 过滤车型状态。")
    @GetMapping("/list")
    public Result<List<CarModelVo>> getList(
            @Parameter(description = "车型状态编码，非必填", example = "0")
            @RequestParam(required = false) Integer statusCode) {
        List<CarModelVo> list = carModelService.getList(statusCode);
        return Result.success(list);
    }

    @Operation(summary = "查询车型详情", description = "根据车型 ID 查询车型详情、默认配置和配置版本列表。")
    @GetMapping("/{id}")
    public Result<CarModelDetailVo> getInfoById(
            @Parameter(description = "车型 ID", required = true, example = "1")
            @PathVariable("id") Long id) {
        CarModelDetailVo vo = carModelService.getInfoById(id);
        if (vo == null) {
            return Result.error("未找到该数据");
        }
        return Result.success(vo);
    }
}

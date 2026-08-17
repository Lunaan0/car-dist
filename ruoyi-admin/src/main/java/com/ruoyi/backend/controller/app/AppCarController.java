package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.entity.vo.CarPurchaseOptionsVo;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarVehicleService;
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
    private final ICarVehicleService carVehicleService;
    private final PriceCalculateService priceCalculateService;

    @Operation(summary = "车辆价格试算", description = "根据车型、配置版本、首付比例和分期年限计算首付、贷款、月供等价格信息。")
    @PostMapping("/calculatePrice")
    public Result<CalculatePriceVo> calculatePrice(@RequestBody @Valid CalculatePriceDto dto) {
        CalculatePriceVo vo = priceCalculateService.calculate(dto);
        return Result.success(vo);
    }

    @Operation(summary = "查询车型列表", description = "查询 App 展示用车型列表，可通过 statusCode 过滤车型状态。")
    @GetMapping("/list")
    public Result<IPage<CarModelVo>> getList(
            @Parameter(description = "车型状态编码，非必填", example = "0")
            @RequestParam(required = false) Integer statusCode,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") Integer pageNum,
            @Parameter(description = "每页条数", example = "5")
            @RequestParam(defaultValue = "5") Integer pageSize) {
        return Result.success(carModelService.getList(statusCode, pageNum, pageSize));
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

    @Operation(summary = "查询车型可售门店（兼容）", description = "兼容旧客户端，返回全部正常提车门店；数量和颜色均为全国库存口径，具体 VIN 在后续配车时确定。")
    @GetMapping("/{id}/available-stores")
    public Result<List<CarAvailableStoreVo>> getAvailableStores(
            @Parameter(description = "车型 ID", required = true, example = "1")
            @PathVariable("id") Long id,
            @Parameter(description = "配置版本 ID，不传时使用该车型默认配置", example = "1")
            @RequestParam(required = false) Long variantId) {
        return Result.success(carVehicleService.listAvailableStores(id, variantId));
    }

    @Operation(summary = "查询购车库存与提车门店选项", description = "按车型配置返回全国可售数量、全国有现车的颜色和全部正常提车门店；车辆当前所在门店不限制用户选择。")
    @GetMapping("/{id}/purchase-options")
    public Result<CarPurchaseOptionsVo> getPurchaseOptions(
            @Parameter(description = "车型 ID", required = true, example = "1")
            @PathVariable("id") Long id,
            @Parameter(description = "配置版本 ID，不传时使用该车型默认配置", example = "1")
            @RequestParam(required = false) Long variantId) {
        return Result.success(carVehicleService.getPurchaseOptions(id, variantId));
    }
}

package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;
import com.ruoyi.backend.service.ITencentMapService;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppMap", description = "App 地图地理编码接口")
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/map")
public class AppMapController {

    private final ITencentMapService appMapService;

    @Operation(summary = "逆地理编码", description = "根据经纬度查询地址信息。location 格式为 经度,纬度。")
    @GetMapping("/regeo")
    public Result<AppMapLocationVo> reverseGeocoding(
            @Parameter(description = "经纬度，格式为 经度,纬度", required = true, example = "116.397428,39.90923")
            @RequestParam @NotBlank(message = "location 不能为空") String location,
            @Parameter(description = "坐标系类型，支持 gcj02、gps", example = "gcj02")
            @RequestParam(required = false) String coordinateType) {
        return Result.success(appMapService.reverseGeocoding(location, coordinateType));
    }

    @Operation(summary = "地理编码", description = "根据完整地址查询经纬度信息。")
    @GetMapping("/geo")
    public R<AppMapGeoCodeVo> geocoding(
            @Parameter(description = "地址全文", required = true, example = "北京市东城区东长安街")
            @RequestParam @NotBlank(message = "address 不能为空") String address,
            @Parameter(description = "城市名称、城市电话区号或行政区划 adcode", example = "北京")
            @RequestParam(required = false) String city) {
        return R.ok(appMapService.geocoding(address, city));
    }
}

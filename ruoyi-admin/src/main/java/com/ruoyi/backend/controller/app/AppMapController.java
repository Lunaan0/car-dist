package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;
import com.ruoyi.backend.service.ITencentMapService;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.domain.Result;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Liuwl
 * @since 2026/7/2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/map")
public class AppMapController {

    private final ITencentMapService appMapService;

    /**
     * 根据经纬度反查地址信息。
     *
     * @param location 经纬度，格式为“经度,纬度”
     * @param coordinateType 坐标系类型，支持 gcj02、gps
     * @return 地址信息
     */
    @GetMapping("/regeo")
    public Result<AppMapLocationVo> reverseGeocoding(@RequestParam @NotBlank(message = "location 不能为空") String location,
                                                     @RequestParam(required = false) String coordinateType) {
        return Result.success(appMapService.reverseGeocoding(location, coordinateType));
    }

    /**
     * 根据地址查询经纬度。
     *
     * @param address 地址全文
     * @param city 城市名称、城市电话区号或行政区 adcode
     * @return 经纬度信息
     */
    @GetMapping("/geo")
    public R<AppMapGeoCodeVo> geocoding(@RequestParam @NotBlank(message = "address 不能为空") String address,
                                        @RequestParam(required = false) String city) {
        return R.ok(appMapService.geocoding(address, city));
    }
}

package com.ruoyi.extend.controller;

import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapDistanceVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;
import com.ruoyi.extend.service.MapService;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "AppMap", description = "App 地图地理编码接口")
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/map")
public class AppMapController {

    private final MapService tencentMapService;
    private final MapService gaodeMapService;

    /**
     * 获取静态地图的本地访问URL。
     *
     * @param location 地图中心点
     * @param zoom     缩放级别
     * @param size     图片尺寸
     * @param scale    清晰度
     * @param markers  标注
     * @param labels   标签
     * @param paths    折线/多边形
     * @param traffic  是否显示实时路况
     * @return 本地图片URL
     */
    @Operation(summary = "生成静态地图")
    @GetMapping("/static")
    public Result<String> staticMap(
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Integer zoom,
            @RequestParam(required = false, defaultValue = "400*400") String size,
            @RequestParam(required = false, defaultValue = "1") Integer scale,
            @RequestParam(required = false) String markers,
            @RequestParam(required = false) String labels,
            @RequestParam(required = false) String paths,
            @RequestParam(required = false, defaultValue = "0") Integer traffic) {
        String url = gaodeMapService.staticMap(location, zoom, size, scale, markers, labels, paths, traffic);
        return Result.success(url);
    }

    @Operation(summary = "IP地址定位",description = "通过当前请求 IP 或指定 ip 地址获取用户的当前地址")
    @GetMapping("/ip")
    public Result<GaodeIpLocationVo> getIPLocation(
            @Parameter(description = "ip地址；为空时自动读取当前请求的客户端 IP", example = "192.168.127.12")
            @RequestParam(required = false) String ip,
            HttpServletRequest request
    ){
        String lookupIp = resolveLookupIp(ip, request);
        return Result.success(gaodeMapService.ipLocation(lookupIp));
    }

    /**
     * 解析高德 IP 定位使用的 IP。
     *
     * <p>App 端通常不会主动传 IP，而是直接调用 /app/map/ip。这里优先使用入参，
     * 入参为空时从请求头和 remoteAddr 中解析客户端 IP。开发环境经常会得到
     * 127.0.0.1、192.168.x.x 等内网地址，高德无法用这些地址定位，因此这类地址
     * 回退为空，让高德按服务端出口公网 IP 尝试定位，避免把无效内网 IP 传给高德。</p>
     */
    private String resolveLookupIp(String ip, HttpServletRequest request) {
        String lookupIp = StringUtils.isNotBlank(ip) ? StringUtils.trim(ip) : IpUtils.getIpAddr(request);
        if (IpUtils.isUnknown(lookupIp) || IpUtils.internalIp(lookupIp)) {
            return null;
        }
        return lookupIp;
    }



    @Operation(summary = "逆地理编码", description = "根据经纬度查询地址信息。location 格式为 经度,纬度。")
    @GetMapping("/tencent/regeo")
    public Result<AppMapLocationVo> reverseTencentcoding(
            @Parameter(description = "经纬度，格式为 经度,纬度", required = true, example = "116.397428,39.90923")
            @RequestParam @NotBlank(message = "location 不能为空") String location,
            @Parameter(description = "坐标系类型，支持 gcj02、gps", example = "gcj02")
            @RequestParam(required = false) String coordinateType) {
        return Result.success(tencentMapService.reverseGeocoding(location, coordinateType));
    }

    @Operation(summary = "地理编码", description = "根据完整地址查询经纬度信息。")
    @GetMapping("/tencent/geo")
    public R<AppMapGeoCodeVo> geoTencentCoding(
            @Parameter(description = "地址全文", required = true, example = "北京市东城区东长安街")
            @RequestParam @NotBlank(message = "address 不能为空") String address,
            @Parameter(description = "城市名称、城市电话区号或行政区划 adcode", example = "北京")
            @RequestParam(required = false) String city) {
        return R.ok(tencentMapService.geocoding(address, city));
    }

    @Operation(summary = "逆地理编码", description = "根据经纬度查询地址信息。location 格式为 经度,纬度。")
    @GetMapping("/gaode/regeo")
    public Result<AppMapLocationVo> reverseGaodeGeocoding(
            @Parameter(description = "经纬度，格式为 经度,纬度", required = true, example = "116.397428,39.90923")
            @RequestParam @NotBlank(message = "location 不能为空") String location,
            @Parameter(description = "坐标系类型，支持 gcj02、gps", example = "gcj02")
            @RequestParam(required = false) String coordinateType) {
        return Result.success(gaodeMapService.reverseGeocoding(location, coordinateType));
    }

    @Operation(summary = "地理编码", description = "根据完整地址查询经纬度信息。")
    @GetMapping("/gaode/geo")
    public R<AppMapGeoCodeVo> geoGaodeCoding(
            @Parameter(description = "地址全文", required = true, example = "北京市东城区东长安街")
            @RequestParam @NotBlank(message = "address 不能为空") String address,
            @Parameter(description = "城市名称、城市电话区号或行政区划 adcode", example = "北京")
            @RequestParam(required = false) String city) {
        return R.ok(gaodeMapService.geocoding(address, city));
    }

    @Operation(summary = "高德距离测量", description = "根据起点和终点坐标测量距离。origins 和 destination 格式为 经度,纬度；origins 支持多个坐标用英文竖线分隔。")
    @GetMapping("/gaode/distance")
    public Result<List<AppMapDistanceVo>> gaodeDistance(
            @Parameter(description = "起点坐标，多个坐标用英文竖线分隔", required = true, example = "116.481028,39.989643")
            @RequestParam @NotBlank(message = "origins 不能为空") String origins,
            @Parameter(description = "终点坐标", required = true, example = "116.434446,39.90816")
            @RequestParam @NotBlank(message = "destination 不能为空") String destination,
            @Parameter(description = "距离类型：0 直线距离，1 驾车距离，3 步行距离；默认 1", example = "1")
            @RequestParam(required = false, defaultValue = "1") Integer type) {
        return Result.success(gaodeMapService.distance(origins, destination, type));
    }
}

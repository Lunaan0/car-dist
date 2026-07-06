package com.ruoyi.extend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.backend.entity.vo.AppMapLocationVo;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;
import com.ruoyi.extend.service.MapService;
import com.ruoyi.extend.support.AppMapCacheSupport;
import com.ruoyi.extend.config.TencentMapProperties;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.RedisUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service("tencentMapService")
@Slf4j
@RequiredArgsConstructor
public class TencentMapServiceImpl implements MapService {

    private final TencentMapProperties tencentMapProperties;
    private final ObjectMapper objectMapper;

    @Override
    public AppMapLocationVo reverseGeocoding(String location, String coordinateType) {
        validateLocation(location);
        ensureMapServiceEnabled();

        String cacheKey = AppMapCacheSupport.buildReverseGeocodeCacheKey(location, coordinateType);
        AppMapLocationVo cachedLocation = RedisUtils.getCacheObject(cacheKey);
        if (cachedLocation != null) {
            return cachedLocation;
        }

        HttpRequest request = HttpRequest.newBuilder(buildReverseGeocodeUri(location, coordinateType))
                .timeout(Duration.ofMillis(tencentMapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        AppMapLocationVo locationVo = parseReverseGeocodeResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, locationVo, Duration.ofSeconds(tencentMapProperties.getCacheSeconds()));
        return locationVo;
    }

    @Override
    public AppMapGeoCodeVo geocoding(String address, String city) {
        validateAddress(address);
        ensureMapServiceEnabled();

        String cacheKey = AppMapCacheSupport.buildGeocodeCacheKey(address, city);
        AppMapGeoCodeVo cachedGeoCode = RedisUtils.getCacheObject(cacheKey);
        if (cachedGeoCode != null) {
            return cachedGeoCode;
        }

        HttpRequest request = HttpRequest.newBuilder(buildGeocodeUri(address, city))
                .timeout(Duration.ofMillis(tencentMapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        AppMapGeoCodeVo geoCodeVo = parseGeocodeResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, geoCodeVo, Duration.ofSeconds(tencentMapProperties.getCacheSeconds()));
        return geoCodeVo;
    }

    @Override
    public GaodeIpLocationVo ipLocation(String ip) {
        return null;
    }

    private void ensureMapServiceEnabled() {
        if (!tencentMapProperties.isEnabled()) {
            throw new ServiceException("地图服务未启用");
        }
        if (StringUtils.isBlank(tencentMapProperties.getKey())) {
            throw new ServiceException("地图服务 Key 未配置");
        }
    }

    private void validateLocation(String location) {
        if (StringUtils.isBlank(location)) {
            throw new ServiceException("location 不能为空");
        }
        String[] coordinateValues = location.split(",");
        if (coordinateValues.length != 2
                || StringUtils.isBlank(coordinateValues[0])
                || StringUtils.isBlank(coordinateValues[1])) {
            throw new ServiceException("location 格式不正确，应为 经度,纬度");
        }
    }

    private void validateAddress(String address) {
        if (StringUtils.isBlank(address)) {
            throw new ServiceException("address 不能为空");
        }
    }

    /**
     * 构建腾讯逆地理编码请求地址。
     *
     * <p>客户端传入 location 格式为 "经度,纬度"，腾讯 API 要求 "纬度,经度"，此处自动交换。</p>
     */
    private URI buildReverseGeocodeUri(String location, String coordinateType) {
        // 腾讯地图要求 lat,lng 格式，客户端传入的是 lng,lat，此处自动交换
        String[] parts = location.split(",");
        String tencentLocation = parts[1].trim() + "," + parts[0].trim();

        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(tencentMapProperties.getReverseGeocodeUrl())
                .queryParam("key", tencentMapProperties.getKey())
                .queryParam("location", tencentLocation);
        if (StringUtils.isNotBlank(coordinateType)) {
            builder.queryParam("coord_type", coordinateType);
        }
        return URI.create(builder.build().toUriString());
    }

    private URI buildGeocodeUri(String address, String city) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(tencentMapProperties.getGeocodeUrl())
                .queryParam("key", tencentMapProperties.getKey())
                .queryParam("address", address);
        if (StringUtils.isNotBlank(city)) {
            builder.queryParam("region", city);
        }
        return URI.create(builder.build().toUriString());
    }

    private HttpClient newHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(tencentMapProperties.getTimeoutMs()))
                .build();
    }

    private HttpResponse<String> send(HttpRequest request) {
        HttpClient client = newHttpClient();
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException exception) {
            throw new ServiceException("地图服务请求失败");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ServiceException("地图服务请求被中断");
        }
    }

    private AppMapLocationVo parseReverseGeocodeResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (rootNode.path("status").asInt() != 0) {
                throw new ServiceException("地图服务返回失败: " + rootNode.path("message").asText("未知错误"));
            }
            JsonNode addressComponentNode = rootNode.path("result").path("address_component");
            JsonNode adInfoNode = rootNode.path("result").path("ad_info");

            AppMapLocationVo locationVo = new AppMapLocationVo();
            locationVo.setCityCode("");
            locationVo.setAdcode(adInfoNode.path("adcode").asText(""));
            locationVo.setProvince(addressComponentNode.path("province").asText(""));
            String cityName = addressComponentNode.path("city").asText("");
            locationVo.setCity(StringUtils.isNotBlank(cityName) ? cityName : locationVo.getProvince());
            locationVo.setDistrict(addressComponentNode.path("district").asText(""));
            locationVo.setFullAddress(rootNode.path("result").path("formatted_addresses").path("recommend").asText(""));
            return locationVo;
        } catch (IOException exception) {
            throw new ServiceException("地图服务响应解析失败");
        }
    }

    private AppMapGeoCodeVo parseGeocodeResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (rootNode.path("status").asInt() != 0) {
                throw new ServiceException("地图服务返回失败: " + rootNode.path("message").asText("未知错误"));
            }
            JsonNode resultNode = rootNode.path("result");
            if (resultNode.isMissingNode()) {
                throw new ServiceException("未查询到匹配的地址坐标");
            }

            JsonNode locationNode = resultNode.path("location");
            String latitude = locationNode.path("lat").asText("");
            String longitude = locationNode.path("lng").asText("");
            if (StringUtils.isBlank(longitude) || StringUtils.isBlank(latitude)) {
                throw new ServiceException("地图服务返回的坐标格式不正确");
            }

            JsonNode addressComponentsNode = resultNode.path("address_components");
            JsonNode adInfoNode = resultNode.path("ad_info");

            AppMapGeoCodeVo geoCodeVo = new AppMapGeoCodeVo();
            geoCodeVo.setLongitude(longitude);
            geoCodeVo.setLatitude(latitude);
            geoCodeVo.setLocation(longitude + "," + latitude);
            geoCodeVo.setAdcode(adInfoNode.path("adcode").asText(""));
            geoCodeVo.setCityCode("");
            geoCodeVo.setProvince(addressComponentsNode.path("province").asText(""));
            geoCodeVo.setCity(addressComponentsNode.path("city").asText(""));
            geoCodeVo.setDistrict(addressComponentsNode.path("district").asText(""));
            geoCodeVo.setFullAddress(resultNode.path("title").asText(""));
            return geoCodeVo;
        } catch (IOException exception) {
            throw new ServiceException("地图服务响应解析失败");
        }
    }
}
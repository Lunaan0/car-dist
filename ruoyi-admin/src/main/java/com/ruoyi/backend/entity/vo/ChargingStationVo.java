package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.enums.ChargingBillingMode;
import lombok.Data;

import java.math.BigDecimal;

/**
 * @author Liuwl
 * @since 2026/7/1
 */
@Data
public class ChargingStationVo {
    private Long id;

    /**
     * 站点名称，如：开迈斯超充站
     */
    private String stationName;

    /**
     * 站点编号，如：CP-20231205-001
     */
    private String stationCode;

    /**
     * 运营类型：0自营 1加盟 2第三方
     */
    private ChargingOperatorType operatorType;

    /**
     * 省
     */
    private String province;

    /**
     * 市
     */
    private String city;

    /**
     * 区/县
     */
    private String district;

    /**
     * 详细地址
     */
    private String address;

    /**
     * 经度。App 侧站点卡片、详情静态地图、后续导航都需要直接使用原始坐标。
     */
    private BigDecimal longitude;

    /**
     * 纬度。与 longitude 一起保持后端原始数据返回，前端负责展示和导航转换。
     */
    private BigDecimal latitude;

    /**
     * 当前 IP 定位点到充电站的直线距离，单位 km。
     *
     * <p>高德 IP 定位只能给出大致矩形范围，这里使用矩形中心点计算球面直线距离；如果 IP 定位失败、
     * 站点缺少经纬度或坐标格式异常，则该字段返回 null，前端可按无距离信息处理。</p>
     */
    private BigDecimal ipDistance;

    /**
     * 营业时间
     */
    private String businessHours;

    /**
     * 站点图片
     */
    private String imageUrl;

    /**
     * 评分，如4.8
     */
    private BigDecimal rating;

    /**
     * 总桩数
     */
    private Integer totalPiles;

    /**
     * 可用桩数
     */
    private Integer availablePiles;

    /** 电费和服务费共用的计费模式，由前端决定显示元/度或元/时。 */
    private ChargingBillingMode billingMode;

    private ChargingBillingMode electricityFeeBillingMode;

    private ChargingBillingMode serviceFeeBillingMode;

    /**
     * 服务费（元/度）
     */
    private BigDecimal serviceFee;

    /**
     * 电费（元/度）
     */
    private BigDecimal electricityFee;

    /**
     * 停车费（元/小时）
     */
    private BigDecimal parkingFee;

    /**
     * 标签，如：超快充,免停车费
     */
    private String tags;

    /**
     * 状态：0正常 1停用
     */
    private String status;
}

package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 门店服务订单详情中可返回的技师原始业务字段。
 *
 * <p>技师审核意见、证书文件地址和历史迁移来源属于审核或内部档案数据，不能随订单详情下发。
 * 本对象不生成展示文案，仅收敛 App 页面确实需要读取的档案列。</p>
 */
@Data
public class StoreServiceTechnicianRaw {

    private Long id;

    private Long userId;

    private String name;

    private String phone;

    private String avatar;

    private String serviceTypes;

    private String serviceArea;

    private String skillSummary;

    private BigDecimal rating;

    private Integer serviceCount;

    private Integer rescueCount;

    private Integer maintenanceCount;
}

package com.ruoyi.server.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 订单交付时可选择的门店交车人。
 *
 * <p>管理端只需要提交员工 ID 并展示姓名，因此不复用包含组织、联系方式等信息的用户管理视图，
 * 避免在交付弹窗中暴露无关字段。</p>
 */
@Data
@AllArgsConstructor
public class OrderDeliveryEmployeeOptionVO {

    private Long id;

    private String name;

    private String personType;
}

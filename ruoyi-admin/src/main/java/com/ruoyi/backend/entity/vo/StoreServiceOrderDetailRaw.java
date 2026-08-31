package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import lombok.Data;

import java.util.List;

/**
 * 门店服务订单详情的原始关联记录。
 *
 * <p>该对象只将详情页需要的已存储记录按关系归集，不计算展示状态、不拼接车辆文案、
 * 不格式化时间，也不对手机号做脱敏。页面应根据订单类型读取对应的主记录和明细集合。</p>
 *
 * <p>救援和上门服务订单表当前没有购车订单或车辆主键，因此相关字段不存在时保持为 null，
 * 不以客户历史订单推断车辆，避免将不确定的车辆信息展示到服务工单。</p>
 */
@Data
public class StoreServiceOrderDetailRaw {

    /** 当前服务订单的业务类型，例如 maintenance、rescue 或 after_sale_case。 */
    private String orderType;

    /** 订单所属门店名称，仅用于详情展示，不下发门店联系人或合同等运营信息。 */
    private String storeName;

    /** 订单取消时保存的业务原因；未取消订单为空。 */
    private String cancelReason;

    private DistRescueOrder rescueOrder;

    private List<DistRescueOrderProgress> rescueOrderProgresses;

    private DistMaintenanceOrder maintenanceOrder;

    private List<DistMaintenanceOrderItem> maintenanceOrderItems;

    private DistAfterSaleCase afterSaleCase;

    private List<DistAfterSaleCaseEvent> afterSaleCaseEvents;

    private CarOrder carOrder;

    private CarOrderInfo carOrderInfo;

    /** 仅包含详情页必要的客户业务字段，排除登录凭证、身份证号和推广归属等敏感数据。 */
    private SalesmanAfterSaleCustomerRaw customer;

    private StoreServiceTechnicianRaw technician;
}

package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 门店端导出的道路救援工单行。
 *
 * <p>只保存门店履约、客户沟通和对账所需字段；接口在服务层完成门店归属校验，
 * 不能通过导出接口读取其他门店的救援订单。</p>
 */
@Data
@AllArgsConstructor
public class StoreRescueWorkOrderExportVO {

    @Excel(name = "工单号", width = 24)
    private String orderNo;

    @Excel(name = "工单状态", width = 14)
    private String orderStatus;

    @Excel(name = "支付状态", width = 14)
    private String payStatus;

    @Excel(name = "客户姓名", width = 16)
    private String customerName;

    @Excel(name = "联系电话", width = 16)
    private String contactPhone;

    @Excel(name = "服务门店", width = 24)
    private String storeName;

    @Excel(name = "救援服务", width = 24)
    private String serviceName;

    @Excel(name = "故障描述", width = 36)
    private String faultDescription;

    @Excel(name = "服务地址", width = 36)
    private String serviceAddress;

    @Excel(name = "服务技师", width = 18)
    private String technician;

    @Excel(name = "预计到达分钟", width = 18)
    private Integer estimatedArrivalMin;

    @Excel(name = "订单金额", width = 14)
    private String totalAmount;

    @Excel(name = "创建时间", width = 20)
    private String createTime;

    @Excel(name = "完成时间", width = 20)
    private String finishTime;

    @Excel(name = "完成说明", width = 36)
    private String completionRemark;
}

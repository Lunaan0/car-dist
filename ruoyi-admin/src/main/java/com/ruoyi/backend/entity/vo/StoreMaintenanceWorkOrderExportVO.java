package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 门店端导出的保养工单行。
 *
 * <p>导出接口只返回当前门店可见的订单，并且只保留门店履约和对账实际需要的客户、预约、服务项与技师字段，
 * 不包含身份证、登录凭证等非必要信息。</p>
 */
@Data
@AllArgsConstructor
public class StoreMaintenanceWorkOrderExportVO {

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

    @Excel(name = "预约时间", width = 20)
    private String appointmentTime;

    @Excel(name = "服务地址", width = 34)
    private String serviceAddress;

    @Excel(name = "服务技师", width = 18)
    private String technician;

    @Excel(name = "服务项目", width = 42)
    private String serviceItems;

    @Excel(name = "订单金额", width = 14)
    private String totalAmount;

    @Excel(name = "创建时间", width = 20)
    private String createTime;

    @Excel(name = "完成时间", width = 20)
    private String finishTime;

    @Excel(name = "完成说明", width = 36)
    private String completionRemark;
}

package com.ruoyi.server.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 门店端导出的单张购车订单。
 *
 * <p>只包含门店订单详情页可见的订单、车辆和费用信息，不包含贷款审批材料、证件号码或附件地址。</p>
 */
@Data
@AllArgsConstructor
public class StoreCarOrderExportVO {

    @Excel(name = "订单号", width = 24)
    private String orderNo;

    @Excel(name = "订单状态", width = 14)
    private String orderStatus;

    @Excel(name = "当前流程节点", width = 16)
    private String currentStep;

    @Excel(name = "客户姓名", width = 16)
    private String customerName;

    @Excel(name = "客户电话", width = 16)
    private String customerPhone;

    @Excel(name = "交付门店", width = 24)
    private String storeName;

    @Excel(name = "车型", width = 24)
    private String modelName;

    @Excel(name = "车辆版本", width = 28)
    private String variantName;

    @Excel(name = "销售套餐", width = 24)
    private String packageName;

    @Excel(name = "车辆颜色", width = 14)
    private String vehicleColor;

    @Excel(name = "VIN码", width = 24)
    private String vin;

    @Excel(name = "支付方式", width = 14)
    private String paymentType;

    @Excel(name = "裸车价（元）", width = 16)
    private String carPrice;

    @Excel(name = "首付金额（元）", width = 16)
    private String downPayment;

    @Excel(name = "订单定金（元）", width = 16)
    private String depositAmount;

    @Excel(name = "实际自付合计（元）", width = 20)
    private String upfrontPayment;

    @Excel(name = "贷款金额（元）", width = 16)
    private String loanAmount;

    @Excel(name = "月供（元）", width = 14)
    private String monthlyPayment;

    @Excel(name = "购置税（元）", width = 16)
    private String purchaseTax;

    @Excel(name = "保险费（元）", width = 16)
    private String insuranceFee;

    @Excel(name = "上牌服务费（元）", width = 18)
    private String licenseFee;

    @Excel(name = "订单总金额（元）", width = 18)
    private String totalAmount;

    @Excel(name = "下单时间", width = 20)
    private String createTime;

    @Excel(name = "支付时间", width = 20)
    private String orderPaidTime;

    @Excel(name = "定金支付时间", width = 20)
    private String depositPaidTime;

    @Excel(name = "合同签署时间", width = 20)
    private String contractSignedTime;

    @Excel(name = "尾款支付时间", width = 20)
    private String finalPaymentPaidTime;

    @Excel(name = "交付时间", width = 20)
    private String deliveredTime;
}

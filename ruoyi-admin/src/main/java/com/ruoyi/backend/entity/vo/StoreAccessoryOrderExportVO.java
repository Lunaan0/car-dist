package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 门店端导出的单张配件订单。
 *
 * <p>每一行对应一个商品明细，订单公共字段会重复展示，便于门店在 Excel 中筛选、汇总及核对配送信息。</p>
 */
@Data
@AllArgsConstructor
public class StoreAccessoryOrderExportVO {

    @Excel(name = "订单号", width = 24)
    private String orderNo;

    @Excel(name = "订单状态", width = 14)
    private String orderStatus;

    @Excel(name = "下单时间", width = 20)
    private String createTime;

    @Excel(name = "收货人", width = 16)
    private String receiverName;

    @Excel(name = "联系电话", width = 16)
    private String receiverPhone;

    @Excel(name = "收货地址", width = 36)
    private String receiverAddress;

    @Excel(name = "配送方式", width = 16)
    private String deliveryMethod;

    @Excel(name = "配件名称", width = 28)
    private String accessoryName;

    @Excel(name = "配件分类", width = 16)
    private String categoryName;

    @Excel(name = "单价", width = 14)
    private String unitPrice;

    @Excel(name = "数量", width = 10)
    private Integer quantity;

    @Excel(name = "小计", width = 14)
    private String itemTotalAmount;

    @Excel(name = "订单实付金额", width = 16)
    private String payAmount;
}

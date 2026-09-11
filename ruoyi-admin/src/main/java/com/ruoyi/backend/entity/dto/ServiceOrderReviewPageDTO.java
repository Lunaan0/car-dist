package com.ruoyi.backend.entity.dto;

import lombok.Data;

/**
 * 后台服务订单评论列表查询条件。
 *
 * <p>图片暂不参与后台检索；保留评论原始图片字段由详情接口原样返回，便于后续扩展。</p>
 */
@Data
public class ServiceOrderReviewPageDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 后台评价显示状态：0 正常显示，1 已隐藏；为空时查询全部状态。 */
    private String adminReviewDeleted = "0";

    /** 订单类型：MAINTENANCE（上门维保）、RESCUE（道路救援）或 CHARGING（充电订单）。 */
    private String orderType;

    /** 订单号模糊查询。 */
    private String orderNo;

    /** 评分精确查询，范围由前端下拉框限定为 1 到 5。 */
    private Integer score;

    /** 客户或师傅姓名、手机号的统一模糊查询。 */
    private String keyword;
}

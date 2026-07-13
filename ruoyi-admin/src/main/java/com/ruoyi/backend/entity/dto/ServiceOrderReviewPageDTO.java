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

    /** 订单类型：MAINTENANCE（上门维保）或 RESCUE（道路救援）。 */
    private String orderType;

    /** 订单号模糊查询。 */
    private String orderNo;

    /** 评分精确查询，范围由前端下拉框限定为 1 到 5。 */
    private Integer score;

    /** 客户或师傅姓名、手机号的统一模糊查询。 */
    private String keyword;
}

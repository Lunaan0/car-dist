package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.Date;

/** App 服务订单评价返回对象。图片字段暂不对外提供。 */
@Data
public class ServiceOrderReviewVO {

    private Long id;

    private String orderType;

    private Long orderId;

    private Integer score;

    private String content;

    private Date createTime;
}

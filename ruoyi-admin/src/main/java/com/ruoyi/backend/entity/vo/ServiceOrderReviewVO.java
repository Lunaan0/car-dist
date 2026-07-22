package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.sql.Timestamp;
import java.time.LocalDateTime;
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

    /**
     * 从维修、救援订单共用的评价列构造返回对象，未评价或已删除时保持原有 {@code null} 语义。
     */
    public static ServiceOrderReviewVO fromOrder(String orderType,
                                                 Long orderId,
                                                 String reviewed,
                                                 String reviewDeleted,
                                                 Integer score,
                                                 String content,
                                                 LocalDateTime reviewTime) {
        if (!"1".equals(reviewed) || "1".equals(reviewDeleted)) {
            return null;
        }
        ServiceOrderReviewVO review = new ServiceOrderReviewVO();
        review.setId(orderId);
        review.setOrderType(orderType);
        review.setOrderId(orderId);
        review.setScore(score);
        review.setContent(content);
        review.setCreateTime(reviewTime == null ? null : Timestamp.valueOf(reviewTime));
        return review;
    }
}

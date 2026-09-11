package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/** 后台服务订单评论列表展示数据。 */
@Data
public class DistServiceOrderReviewPageVO {

    private Long id;
    private String orderType;
    private Long orderId;
    private String orderNo;
    private Long userId;
    private String userName;
    private String userPhone;
    private Long technicianId;
    private String technicianName;
    private String technicianPhone;
    private Integer score;
    private String content;
    /** 评价是否已经累计进入技师评分，供后台审计查看。 */
    private String ratingApplied;
    /** 评价累计时的评分代次。 */
    private Integer ratingApplyEpoch;
    /** 后台评价中心隐藏标记：0 显示，1 已隐藏。 */
    private String adminReviewDeleted;

    private String fullAddress;

    /** 维保预约时间；道路救援订单没有预约时间时返回空。 */
    private String appointmentTime;

    /** 服务项目名称汇总；维保为多个项目拼接，救援为服务名称快照。 */
    private String serviceSummary;

    private String orderStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date orderCreateTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date reviewTime;
}

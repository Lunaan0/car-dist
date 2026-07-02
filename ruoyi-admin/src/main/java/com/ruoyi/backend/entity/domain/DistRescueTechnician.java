package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 救援技师
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_rescue_technician")
public class DistRescueTechnician extends BaseEntity {


    /**
     * 技师ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 姓名
     */
    private String name;

    /**
     * 手机号
     */
    private String phone;

    /**
     * 头像
     */
    private String avatar;

    /**
     * 从业年限
     */
    private Integer workYears;

    /**
     * 评分
     */
    private BigDecimal rating;

    /**
     * 救援次数
     */
    private Integer rescueCount;

    /**
     * 服务区域
     */
    private String serviceArea;

    /**
     * 0在职 1休息 2停用
     */
    private String status;

    private String delFlag;
}

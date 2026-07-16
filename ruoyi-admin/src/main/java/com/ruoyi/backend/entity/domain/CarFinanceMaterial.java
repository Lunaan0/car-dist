package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 金融档案资料；仅持久化 OSS 对象键，访问地址由前端按需预签名。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_finance_material")
public class CarFinanceMaterial extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long financeCaseId;
    private String materialType;
    private String fileName;
    private String objectKey;
    private String reviewStatus;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
}

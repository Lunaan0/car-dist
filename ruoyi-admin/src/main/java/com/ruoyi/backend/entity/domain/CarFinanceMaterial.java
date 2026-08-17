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
    /** 仅用于 other 类型，保存车主填写并归一化后的证明名称。 */
    private String materialName;
    private String fileName;
    private String objectKey;
    private String reviewStatus;
    /** 当前附件参与完整性和审批判断；历史附件只用于追溯。 */
    private Boolean isCurrent;
    /** 指向本版本直接替代的旧附件，数据库唯一约束用于阻止并发重复补传。 */
    private Long replacesMaterialId;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
}

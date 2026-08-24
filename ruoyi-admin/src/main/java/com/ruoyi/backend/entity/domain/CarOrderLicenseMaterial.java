package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 牌证工单资料明细。
 *
 * <p>只保存私有 OSS 对象键，不能保存会过期的预签名 URL。已核验资料不可覆盖；
 * 需要补件时新增一条资料记录，保证审核过程可追溯。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_license_material")
public class CarOrderLicenseMaterial extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long licenseId;
    private String materialType;
    private String fileName;
    private String objectKey;
    /** 新上传资料的 MIME 类型；历史记录允许为空。 */
    private String contentType;
    /** 新上传资料的字节数；历史记录允许为空。 */
    private Long fileSize;
    private String reviewStatus;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
}

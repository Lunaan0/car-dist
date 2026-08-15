package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 原生 App 发布版本。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_app_version")
public class DistAppVersion extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private String platform;
    private String versionName;
    private Long versionCode;
    private String releaseNotes;
    private String packageObjectKey;
    private String storeUrl;
    private Long packageSize;
    private String sha256;
    private Boolean forceUpdate;
    private String status;
}

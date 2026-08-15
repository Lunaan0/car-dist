package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

/** 原生 App 版本检查结果。 */
@Data
@Builder
public class AppVersionCheckVO {
    private Boolean updateAvailable;
    private String platform;
    private String versionName;
    private Long versionCode;
    private String releaseNotes;
    private String downloadUrl;
    private Long packageSize;
    private String sha256;
    private Boolean forceUpdate;
}

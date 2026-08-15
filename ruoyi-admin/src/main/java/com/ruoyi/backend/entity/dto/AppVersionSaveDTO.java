package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** App 版本后台维护参数。 */
@Data
public class AppVersionSaveDTO {
    private Long id;
    @NotBlank(message = "平台不能为空") private String platform;
    @NotBlank(message = "版本名称不能为空") @Size(max = 32) private String versionName;
    @NotNull(message = "版本号不能为空") @Min(value = 1, message = "版本号必须大于0") private Long versionCode;
    @Size(max = 2000, message = "更新说明不能超过2000个字符") private String releaseNotes;
    private String packageObjectKey;
    private String storeUrl;
    private Long packageSize;
    private String sha256;
    private Boolean forceUpdate;
    /** draft/published/offline */
    private String status;
}

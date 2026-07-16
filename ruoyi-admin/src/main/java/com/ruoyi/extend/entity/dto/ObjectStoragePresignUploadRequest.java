package com.ruoyi.extend.entity.dto;

import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** 前端直传申请参数。 */
@Data
public class ObjectStoragePresignUploadRequest {

    /** 原始文件名，仅用于扩展名校验和生成对象键。 */
    @NotBlank(message = "filename 不能为空")
    private String filename;

    /** 客户端准备上传的 MIME 类型。 */
    @NotBlank(message = "contentType 不能为空")
    private String contentType;

    /** 客户端准备上传的文件大小，单位字节。 */
    @NotNull(message = "size 不能为空")
    @Positive(message = "size 必须大于 0")
    private Long size;

    /** 业务目录前缀，例如 avatar、contract、store-qrcode。 */
    private String folder;

    /** 未传时保持历史行为，上传到公开桶。 */
    private ObjectStorageAccessPolicy accessPolicy = ObjectStorageAccessPolicy.PUBLIC;
}

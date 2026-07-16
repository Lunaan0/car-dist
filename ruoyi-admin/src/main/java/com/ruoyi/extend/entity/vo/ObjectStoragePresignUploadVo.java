package com.ruoyi.extend.entity.vo;

import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/** 前端直传所需的预签名信息。 */
@Data
public class ObjectStoragePresignUploadVo {

    /** 实际目标桶名，业务表应与 objectKey 一并持久化。 */
    private String bucket;

    /** 服务端生成的对象键，客户端不得自行替换。 */
    private String objectKey;

    /** 对象访问策略。 */
    private ObjectStorageAccessPolicy accessPolicy;

    /** 服务端完成规范化后的预期内容类型，确认阶段必须与远端对象一致。 */
    private String contentType;

    /** 申请时声明的文件大小，确认阶段必须与远端对象一致。 */
    private long size;

    /** 供客户端 PUT 文件的短时签名地址。 */
    private String uploadUrl;

    /** PUT 请求必须携带的签名请求头。 */
    private Map<String, String> headers = new LinkedHashMap<>();
}

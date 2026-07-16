package com.ruoyi.extend.enums;

/**
 * 业务侧文件访问策略。
 *
 * <p>该值用于选择公共桶或私有桶，不会向 RustFS 发送 ACL 请求。
 * RustFS 的实际读写权限仍由 Bucket Policy 和项目专用密钥控制。</p>
 */
public enum ObjectStorageAccessPolicy {

    /** 可使用稳定直链访问的公开文件。 */
    PUBLIC,

    /** 仅通过临时签名地址或后端鉴权下载的私有文件。 */
    PRIVATE
}

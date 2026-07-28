package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.HomeContentType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 首页运营内容读取对象。
 *
 * <p>数据库仅保存 OSS 对象键；URL 是读取时临时生成的展示信息，严禁作为保存参数回写。</p>
 */
@Data
public class DistHomeContentVO {

    private Long id;
    private String title;
    private HomeContentType contentType;
    private String coverObjectKey;
    private String contentObjectKey;
    private String targetUrl;
    private String coverUrl;
    private String contentUrl;
    private Integer sortOrder;
    private String status;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
    private String remark;
}

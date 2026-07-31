package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.Date;

/**
 * 业务员本人创建的售后跟进事件。
 *
 * <p>事件查询已在服务层限定为当前业务员的 {@code salesman_follow} 记录，
 * 因而无需向客户端暴露操作账号 ID 或后台案件流转状态。</p>
 */
@Data
public class SalesmanAfterSaleCaseEventVO {

    private Long id;
    private String eventType;
    private String followMethod;
    private String eventContent;
    private String operatorName;
    private Date createTime;
}

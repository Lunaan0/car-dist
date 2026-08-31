package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * App 端门店详情。
 *
 * <p>门店负责人可见门店经营资料和自身合同快照，但不暴露推荐关系、代理链、管理账号和审计字段。</p>
 */
@Data
@Builder
public class AppStoreDetailVO {

    private String storeName;
    private String location;
    private String contractStatus;
    /** 合同状态中文文案；contractStatus 保留编码供客户端状态判断使用。 */
    private String contractStatusText;
    private String contractNo;
    private String contractUrl;
    private LocalDateTime signedTime;
    private String status;
    private String remark;
}

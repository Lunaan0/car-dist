package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 管理端合同详情使用的冻结快照展示模型，不暴露原始 content_snapshot。 */
@Data
public class ContractSnapshotViewVO {
    /** normal / empty / invalid。 */
    private String parseStatus;
    private String message;
    private List<ContractSnapshotSectionVO> sections = new ArrayList<>();
}

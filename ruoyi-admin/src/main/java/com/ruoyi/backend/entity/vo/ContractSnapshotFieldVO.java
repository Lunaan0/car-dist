package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 合同冻结快照中的一个可阅读字段。值已在服务端完成脱敏、枚举和金额文案转换。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContractSnapshotFieldVO {
    private String label;
    private String value;
}

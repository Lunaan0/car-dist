package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 已签约门店续传合作合同证明的请求参数。
 *
 * <p>续传只追加证明附件，不重新发起审核，也不允许通过该请求修改门店的签约状态或审核事实。</p>
 */
@Data
public class DistStoreContractProofAppendDTO {

    /** 一个或多个新增文件地址，使用英文逗号分隔。 */
    @NotBlank(message = "请先上传续传证明")
    @Size(max = 2000, message = "续传证明地址不能超过2000个字符")
    @Pattern(regexp = "(?i)^(?:https?://|/(?!/))[^\\r\\n]+$",
        message = "续传证明地址必须是HTTP、HTTPS或站内文件地址")
    private String contractUrl;
}

package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * App 端门店基本资料更新请求。
 *
 * <p>只允许店长维护名称、地址和备注；归属关系、合同、启停状态等管理字段不在请求模型中，
 * 从输入层消除越权写入的可能。</p>
 */
@Data
@Schema(description = "门店基本资料更新参数")
public class AppStoreDetailUpdateDTO {

    @Schema(description = "门店名称")
    private String storeName;

    @Schema(description = "门店地址")
    private String location;

    @Schema(description = "备注")
    private String remark;
}

package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 业务员注册时可选择的门店信息。
 *
 * <p>公开注册页只需要门店的识别和展示字段；合同、推荐关系及代理归属属于后台经营数据，不能随公开接口返回。</p>
 */
@Data
@Schema(description = "业务员注册可选择的启用门店")
public class AppRegistrationStoreVO {

    @Schema(description = "门店 ID")
    private Long id;

    @Schema(description = "门店名称")
    private String storeName;

    @Schema(description = "门店地址")
    private String location;
}

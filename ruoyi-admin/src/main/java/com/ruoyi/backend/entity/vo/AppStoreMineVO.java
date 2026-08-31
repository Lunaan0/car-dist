package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 门店端个人中心数据。
 *
 * <p>聚合店长个人信息和门店信息；状态字段同时提供稳定编码和中文展示文案。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "门店端个人中心数据")
public class AppStoreMineVO {

    @Schema(description = "分销用户 ID", example = "8")
    private Long userId;

    @Schema(description = "用户昵称", example = "张三")
    private String username;

    @Schema(description = "真实姓名", example = "张三")
    private String realName;

    @Schema(description = "头像对象键；客户端展示前需通过对象存储读取接口获取地址")
    private String avatar;

    @Schema(description = "手机号", example = "13800138000")
    private String phone;

    @Schema(description = "角色类型", example = "store")
    private String roleType;

    @Schema(description = "用户等级", example = "1")
    private Integer level;

    @Schema(description = "在职状态", example = "active")
    private String jobStatus;

    @Schema(description = "门店 ID", example = "1")
    private Long storeId;

    @Schema(description = "门店名称", example = "灵创汽车门店")
    private String storeName;

    @Schema(description = "门店地址")
    private String storeLocation;

    @Schema(description = "门店合同状态", example = "signed")
    private String storeContractStatus;

    @Schema(description = "门店合同状态中文文案", example = "已签署")
    private String storeContractStatusText;

    @Schema(description = "门店状态", example = "0")
    private String storeStatus;
}

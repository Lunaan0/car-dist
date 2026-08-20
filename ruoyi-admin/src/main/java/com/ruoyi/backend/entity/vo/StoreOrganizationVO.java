package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 财务中心门店组织页直接使用的原始组织数据。 */
@Data
public class StoreOrganizationVO {
    private Long storeId;
    private String storeName;
    private Long storeManagerUserId;
    private String storeManagerName;
    private List<MemberVO> marketingManagers;
    private List<MemberVO> salesmen;

    @Data
    public static class MemberVO {
        private Long userId;
        private String username;
        private String realName;
        private String employmentType;
    }
}

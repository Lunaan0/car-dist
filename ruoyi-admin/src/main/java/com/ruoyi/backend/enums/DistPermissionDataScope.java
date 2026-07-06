package com.ruoyi.backend.enums;

import lombok.Getter;

@Getter
public enum DistPermissionDataScope {

    SELF("self", "仅本人"),
    DIRECT_CHILDREN("direct_children", "直属下级"),
    SELF_AND_DIRECT_CHILDREN("self_and_direct_children", "本人及直属下级"),
    CUSTOM_ORG("custom_org", "自定义组织"),
    CUSTOM_REGION("custom_region", "自定义区域");

    private final String code;
    private final String message;

    DistPermissionDataScope(String code, String message) {
        this.code = code;
        this.message = message;
    }
}

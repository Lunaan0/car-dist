package com.ruoyi.server.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/** 合同法律状态之外的签署进度；PART 不会使合同生效或推进购车订单。 */
public enum ContractSignatureProgressStatus {
    WAITING_OWNER("waiting_owner"),
    WAITING_PARTY_A("waiting_party_a"),
    PARTIALLY_SIGNED("partially_signed"),
    COMPLETED("completed"),
    TERMINAL("terminal"),
    UNKNOWN("unknown"),
    CONFLICT("conflict");

    @EnumValue
    private final String code;

    ContractSignatureProgressStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}

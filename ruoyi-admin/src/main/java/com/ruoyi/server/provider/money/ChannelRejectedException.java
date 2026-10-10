package com.ruoyi.server.provider.money;

import lombok.Getter;

/** 仅表示当前请求被拒绝；是否可释放资金仍由原单查询结果裁决。 */
@Getter
public class ChannelRejectedException extends RuntimeException {
    private final String errorCode;
    public ChannelRejectedException(String errorCode) {
        super("渠道请求未受理，请核对配置或查询原交易");
        this.errorCode = errorCode;
    }
}

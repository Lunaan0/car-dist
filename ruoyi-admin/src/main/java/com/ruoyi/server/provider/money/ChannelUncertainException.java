package com.ruoyi.server.provider.money;

/** 超时、验签失败或未识别响应均不能证明资金未发生；编排层须保留原请求号及冻结金额。 */
public class ChannelUncertainException extends RuntimeException {
    public ChannelUncertainException() { super("渠道结果暂未确认，请查询原交易状态"); }
}

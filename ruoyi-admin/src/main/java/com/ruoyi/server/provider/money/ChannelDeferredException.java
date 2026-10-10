package com.ruoyi.server.provider.money;

/** 请求未取得共享额度；沿用未知结果恢复路径，不误判扣款失败或释放冻结资金。 */
public class ChannelDeferredException extends ChannelUncertainException { }

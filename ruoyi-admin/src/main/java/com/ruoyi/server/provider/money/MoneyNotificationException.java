package com.ruoyi.server.provider.money;

/** 固定审计分类，不保留账户、报文或底层异常信息。 */
public class MoneyNotificationException extends ChannelUncertainException {
    public enum Code { SIGNATURE_INVALID, IDENTITY_MISMATCH, AMOUNT_MISMATCH, TARGET_NOT_FOUND, EVENT_INVALID, EVENT_COLLISION, INPUT_INVALID }
    private final Code code;
    public MoneyNotificationException(Code code) { this.code = code; }
    public Code code() { return code; }
}

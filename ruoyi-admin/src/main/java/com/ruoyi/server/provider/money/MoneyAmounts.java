package com.ruoyi.server.provider.money;

import java.math.BigDecimal;

public final class MoneyAmounts {
    private MoneyAmounts() { }
    public static String yuan(long cents) {
        if (cents <= 0) throw new IllegalArgumentException("渠道金额必须大于零");
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }
    public static long cents(String yuan) {
        try {
            long cents = new BigDecimal(yuan).movePointRight(2).longValueExact();
            if (cents < 0) throw new ArithmeticException();
            return cents;
        } catch (RuntimeException e) {
            throw new ChannelUncertainException();
        }
    }
}

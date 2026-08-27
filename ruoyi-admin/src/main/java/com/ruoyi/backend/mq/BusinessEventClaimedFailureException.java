package com.ruoyi.backend.mq;

/** Handler 失败时保留当前租约 token，防止过期实例覆盖后续接管实例的状态。 */
public class BusinessEventClaimedFailureException extends RuntimeException {
    private final String claimToken;

    public BusinessEventClaimedFailureException(String claimToken, Exception cause) {
        super(cause.getMessage(), cause);
        this.claimToken = claimToken;
    }

    public String getClaimToken() {
        return claimToken;
    }
}

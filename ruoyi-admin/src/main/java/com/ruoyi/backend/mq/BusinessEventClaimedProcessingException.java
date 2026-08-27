package com.ruoyi.backend.mq;

/**
 * Handler 已取得当前消费者租约，但业务处理需要稍后再执行。
 *
 * <p>该异常与 {@link BusinessEventProcessingException} 不同：后者表示本实例没有取得消费租约，
 * 前者必须携带当前 token，才能安全地将本实例的 processing 台账转换为延后重试状态。</p>
 */
public class BusinessEventClaimedProcessingException extends RuntimeException {
    private final String claimToken;

    public BusinessEventClaimedProcessingException(String claimToken, RuntimeException cause) {
        super(cause.getMessage(), cause);
        this.claimToken = claimToken;
    }

    public String getClaimToken() {
        return claimToken;
    }
}

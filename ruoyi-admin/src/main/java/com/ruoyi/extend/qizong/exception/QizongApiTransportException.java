package com.ruoyi.extend.qizong.exception;

import com.ruoyi.extend.qizong.service.QizongApiClient;

/**
 * 企宗请求在得到确定业务结果前失败。
 *
 * <p>网络超时、连接中断和供应商 5xx 都不能证明远端没有创建流程；创建接口遇到这类
 * 异常时必须进入人工核对，查询类接口则可以由 {@link QizongApiClient} 做有限重试。</p>
 */
public class QizongApiTransportException extends RuntimeException {
    public QizongApiTransportException(String message) {
        super(message);
    }

    public QizongApiTransportException(String message, Throwable cause) {
        super(message, cause);
    }
}

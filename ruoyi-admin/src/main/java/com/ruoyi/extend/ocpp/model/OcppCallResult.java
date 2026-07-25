package com.ruoyi.extend.ocpp.model;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 桩端对平台下发 CALL 的成功回执。
 *
 * <p>该帧只能关联此前由平台生成的 uniqueId，不能作为新的业务请求再次回复。</p>
 */
public record OcppCallResult(String uniqueId, JsonNode payload) {
}

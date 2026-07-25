package com.ruoyi.extend.ocpp.model;

import com.fasterxml.jackson.databind.JsonNode;

/** 桩端对平台下发 CALL 的失败回执。 */
public record OcppCallError(String uniqueId, String errorCode, String errorDescription, JsonNode errorDetails) {
}

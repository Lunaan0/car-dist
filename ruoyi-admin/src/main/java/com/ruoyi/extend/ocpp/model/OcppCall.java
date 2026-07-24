package com.ruoyi.extend.ocpp.model;

import com.fasterxml.jackson.databind.JsonNode;

/** OCPP 1.6J 的 CALL 报文。 */
public record OcppCall(String uniqueId, String action, JsonNode payload) {
}

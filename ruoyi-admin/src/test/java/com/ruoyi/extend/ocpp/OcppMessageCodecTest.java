package com.ruoyi.extend.ocpp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.extend.ocpp.exceptions.OcppProtocolException;
import com.ruoyi.extend.ocpp.model.OcppCall;
import com.ruoyi.extend.ocpp.model.OcppMessageCodec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OcppMessageCodecTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final OcppMessageCodec codec = new OcppMessageCodec(objectMapper);

    @Test
    void shouldParseValidCallFrame() {
        OcppCall call = codec.parseCall("[2,\"boot-1\",\"BootNotification\",{\"chargePointModel\":\"demo\"}]");

        assertEquals("boot-1", call.uniqueId());
        assertEquals("BootNotification", call.action());
        assertEquals("demo", call.payload().path("chargePointModel").asText());
    }

    @Test
    void shouldRejectNonCallFrame() {
        assertThrows(OcppProtocolException.class,
            () -> codec.parseCall("[3,\"boot-1\",{}]"));
    }

    @Test
    void shouldEncodeCallResultFrame() throws Exception {
        String response = codec.callResult("heartbeat-1", codec.objectNode().put("currentTime", "2026-07-24T00:00:00Z"));
        JsonNode frame = objectMapper.readTree(response);

        assertEquals(3, frame.get(0).asInt());
        assertEquals("heartbeat-1", frame.get(1).asText());
        assertEquals("2026-07-24T00:00:00Z", frame.get(2).path("currentTime").asText());
    }
}

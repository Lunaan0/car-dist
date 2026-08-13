package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistAgentSnapshot;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAgentSnapshotMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistAgentSnapshotServiceTest {

    @Test
    void shouldSerializeRoleUsingEnumPersistenceCode() throws Exception {
        DistAgentSnapshotMapper mapper = mock(DistAgentSnapshotMapper.class);
        ObjectMapper objectMapper = new ObjectMapper();
        DistAgentSnapshotService service = new DistAgentSnapshotService(objectMapper);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.insert(any(DistAgentSnapshot.class))).thenReturn(1);

        DistUser salesman = new DistUser()
            .setId(7L)
            .setLevel(DistUserLevel.SALESMAN)
            .setRoleType(DistUserRoleType.SALESMAN);
        service.createSnapshot(10L, 20L, List.of(salesman));

        ArgumentCaptor<DistAgentSnapshot> captor = ArgumentCaptor.forClass(DistAgentSnapshot.class);
        verify(mapper).insert(captor.capture());
        JsonNode chain = objectMapper.readTree(captor.getValue().getChainOfSix());
        assertEquals("salesman", chain.get(0).get("role").asText());
    }
}

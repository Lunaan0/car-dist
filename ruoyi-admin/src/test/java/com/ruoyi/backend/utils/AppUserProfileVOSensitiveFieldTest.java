package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;

class AppUserProfileVOSensitiveFieldTest {

    @Test
    void shouldNotExposeRawIdentityAndContactFields() {
        Set<String> fieldNames = Stream.of(AppUserProfileVO.class.getDeclaredFields())
            .map(field -> field.getName())
            .collect(Collectors.toSet());

        assertFalse(fieldNames.contains("realNameRaw"));
        assertFalse(fieldNames.contains("idCardNoRaw"));
        assertFalse(fieldNames.contains("phoneRaw"));
        assertFalse(fieldNames.contains("emailRaw"));
    }
}

package com.ruoyi.backend.utils;

import com.ruoyi.common.utils.PageUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageUtilsTest {

    @Test
    void shouldNormalizePageNumber() {
        assertEquals(1, PageUtils.normalizePageNum(null));
        assertEquals(1, PageUtils.normalizePageNum(0));
        assertEquals(3, PageUtils.normalizePageNum(3));
    }

    @Test
    void shouldApplyDefaultAndMaximumPageSize() {
        assertEquals(10, PageUtils.normalizePageSize(null, 10, 50));
        assertEquals(10, PageUtils.normalizePageSize(-1, 10, 50));
        assertEquals(25, PageUtils.normalizePageSize(25, 10, 50));
        assertEquals(50, PageUtils.normalizePageSize(100, 10, 50));
    }
}

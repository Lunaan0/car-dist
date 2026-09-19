package com.ruoyi.backend.constants;

import java.util.Set;

/**
 * 车主学习中心的稳定业务编码。
 *
 * <p>数据库保留字符串编码，便于后台筛选和后续数据迁移；所有写接口仍统一通过这里校验，
 * 避免控制器、服务和前端各自维护一套不一致的可选值。</p>
 */
public final class LearningCenterConstant {

    public static final String CATEGORY_POLICY = "POLICY";
    public static final String CATEGORY_PRESALE = "PRESALE";
    public static final String CATEGORY_AFTERSALE = "AFTERSALE";
    public static final Set<String> CATEGORY_CODES = Set.of(CATEGORY_POLICY, CATEGORY_PRESALE, CATEGORY_AFTERSALE);

    public static final String CONTENT_RICH_TEXT = "RICH_TEXT";
    public static final String CONTENT_VIDEO = "VIDEO";
    public static final String CONTENT_PDF = "PDF";
    public static final Set<String> CONTENT_TYPES = Set.of(CONTENT_RICH_TEXT, CONTENT_VIDEO, CONTENT_PDF);

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_OFFLINE = "OFFLINE";
    public static final Set<String> PUBLISH_STATUSES = Set.of(STATUS_DRAFT, STATUS_PUBLISHED, STATUS_OFFLINE);

    public static final String PROGRESS_LEARNING = "LEARNING";
    public static final String PROGRESS_COMPLETED = "COMPLETED";

    private LearningCenterConstant() {
    }
}


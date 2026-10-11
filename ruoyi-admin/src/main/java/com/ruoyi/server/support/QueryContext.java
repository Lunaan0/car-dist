package com.ruoyi.server.support;

import com.ruoyi.common.utils.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 分销报表聚合流程共享的只读查询上下文。 */
public final class QueryContext {

    private static final String BUSINESS_NEW_CAR = "new_car";
    private static final String BUSINESS_INSURANCE = "insurance";
    private static final String BUSINESS_ACCESSORY = "accessory";
    private static final String BUSINESS_CHARGING = "charging";
    private static final String BUSINESS_AFTER_SALE = "after_sale";
    private static final String BUSINESS_REFERRAL = "referral";
    private static final String BUSINESS_COMMISSION = "commission";
    private static final String BUSINESS_EQUITY = "equity";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public final LocalDate beginDate;
    public final LocalDate endDate;
    public final Date beginTime;
    public final Date endTimeExclusive;
    public final String provinceName;
    public final String cityName;
    public final String districtName;
    public final Integer level;
    public final Set<String> businessTypes;
    public final List<Long> scopedUserIds;
    public final Set<Long> scopedOwnerUserIds;
    private final boolean noDataScope;

    public QueryContext(LocalDate beginDate, LocalDate endDate, Date beginTime, Date endTimeExclusive,
                 String provinceName, String cityName, String districtName, Integer level,
                 Set<String> businessTypes, List<Long> scopedUserIds, Set<Long> scopedOwnerUserIds, boolean noDataScope) {
        this.beginDate = beginDate;
        this.endDate = endDate;
        this.beginTime = beginTime;
        this.endTimeExclusive = endTimeExclusive;
        this.provinceName = provinceName;
        this.cityName = cityName;
        this.districtName = districtName;
        this.level = level;
        this.businessTypes = businessTypes;
        this.scopedUserIds = scopedUserIds;
        this.scopedOwnerUserIds = scopedOwnerUserIds;
        this.noDataScope = noDataScope;
    }

    public boolean includes(String businessType) {
        return businessTypes.contains(businessType);
    }

    public boolean noDataScope() {
        return noDataScope;
    }

    public String filterSummary() {
        List<String> parts = new ArrayList<>();
        parts.add(beginDate.format(DATE_FORMATTER) + " 至 " + endDate.format(DATE_FORMATTER));
        if (StringUtils.isNotEmpty(provinceName) || StringUtils.isNotEmpty(cityName)
            || StringUtils.isNotEmpty(districtName)) {
            StringBuilder region = new StringBuilder();
            appendRegion(region, provinceName);
            appendRegion(region, cityName);
            appendRegion(region, districtName);
            parts.add("区域:" + region);
        } else {
            parts.add("区域:全网");
        }
        parts.add(level == null ? "层级:全部" : "层级:" + level);
        parts.add("业务:" + businessTypes.stream().map(this::resolveBusinessName)
            .collect(Collectors.joining("、")));
        return String.join(" | ", parts);
    }

    private void appendRegion(StringBuilder region, String value) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        if (region.length() > 0) {
            region.append("/");
        }
        region.append(value);
    }

    private String resolveBusinessName(String businessType) {
        return switch (businessType) {
            case BUSINESS_NEW_CAR -> "新车";
            case BUSINESS_INSURANCE -> "保险";
            case BUSINESS_ACCESSORY -> "配件";
            case BUSINESS_CHARGING -> "充电";
            case BUSINESS_AFTER_SALE -> "售后";
            case BUSINESS_REFERRAL -> "转介绍";
            case BUSINESS_COMMISSION -> "佣金";
            case BUSINESS_EQUITY -> "股权期权";
            default -> businessType;
        };
    }
}

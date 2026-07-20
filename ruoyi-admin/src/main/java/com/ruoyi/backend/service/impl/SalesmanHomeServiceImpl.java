package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.vo.SalesmanHomeRawVO;
import com.ruoyi.backend.service.CarOrderInfoService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.SalesmanHomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 业务员首页原始数据查询实现。
 */
@Service
@RequiredArgsConstructor
public class SalesmanHomeServiceImpl implements SalesmanHomeService {

    private final IDistUserService distUserService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoService carOrderInfoService;
    private final DistReferralRecordService referralRecordService;
    private final IDistUserReminderSettingService reminderSettingService;

    /**
     * 只查询具有明确业务员归属字段的购车订单和推荐线索。配件、保养、救援订单当前仅记录
     * 下单用户，不能以当前业务员 ID 过滤，否则会把业务员本人的消费错误返回为业务数据。
     * 接口不进行待办统计、状态翻译、金额换算、时间格式化或固定入口组装，页面自行展示和计算。
     */
    @Override
    public SalesmanHomeRawVO getHomeRawData(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }

        List<CarOrder> carOrders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getReferrerUserId, distUserId));
        List<Long> carOrderIds = carOrders.stream()
            .map(CarOrder::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
        List<CarOrderInfo> carOrderInfos = carOrderIds.isEmpty()
            ? Collections.emptyList()
            : carOrderInfoService.list(new LambdaQueryWrapper<CarOrderInfo>()
                .in(CarOrderInfo::getOrderId, carOrderIds));

        return SalesmanHomeRawVO.builder()
            .carOrders(carOrders)
            .carOrderInfos(carOrderInfos)
            .referralRecords(referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getReferrerId, distUserId)))
            .reminderSetting(reminderSettingService.getOne(new LambdaQueryWrapper<DistUserReminderSetting>()
                .eq(DistUserReminderSetting::getUserId, distUserId)
                .last("limit 1")))
            .build();
    }
}

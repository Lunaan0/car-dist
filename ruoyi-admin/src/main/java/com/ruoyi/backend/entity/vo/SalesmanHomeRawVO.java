package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 业务员首页原始业务数据。
 *
 * <p>仅承载当前业务员归属的业务记录及提醒配置。页面按钮、标题、状态文案和数值格式
 * 都由客户端处理，避免页面展示规则进入接口契约。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "业务员首页原始业务数据")
public class SalesmanHomeRawVO {

    @Schema(description = "当前业务员归属的购车订单原始记录")
    private List<CarOrder> carOrders;

    @Schema(description = "上述购车订单关联的订单信息原始记录")
    private List<CarOrderInfo> carOrderInfos;

    @Schema(description = "当前业务员归属的推荐线索原始记录")
    private List<DistReferralRecord> referralRecords;

    @Schema(description = "当前业务员的提醒阈值原始配置，未配置时为 null")
    private DistUserReminderSetting reminderSetting;
}

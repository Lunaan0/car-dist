package com.ruoyi.backend.entity.vo;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import lombok.Data;

/**
 * 业务员端待跟进来源的原始数据集合。
 *
 * <p>各列表中的日期和金额均来自原表；客户端可自行决定是否、何时以及如何呈现提醒。</p>
 */
@Data
public class SalesmanAfterSaleReminderRaw {

    private IPage<SalesmanFinanceReminderRaw> financeCases;

    private IPage<SalesmanInsuranceReminderRaw> insurancePolicies;

    private IPage<DistAfterSaleCase> afterSaleCases;
}

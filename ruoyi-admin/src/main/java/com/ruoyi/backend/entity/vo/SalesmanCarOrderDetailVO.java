package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/**
 * 业务员端 / 门店端购车订单详情。
 *
 * <p>这里同时保留聚合后的订单展示字段和原始业务实体：</p>
 * <p>1. {@link #order} 继续兼容现有页面已经依赖的基础展示结构；</p>
 * <p>2. {@link #orderInfo}、{@link #financeCase}、{@link #insurancePolicy}、{@link #orderLicense}
 *    直接返回数据库原始记录，前端按自身页面口径拼装节点、文案和预计时间。</p>
 * <p>这样可以避免后端为了单一页面效果继续加工流程数据，符合“后端返回原始数据，前端负责展示转换”的约定。</p>
 */
@Data
public class SalesmanCarOrderDetailVO {
    private SalesmanCarOrderVO order;
    /** 购车订单扩展信息原始记录，包含当前步骤、预计完成天数、跟进人等事实字段。 */
    private CarOrderInfo orderInfo;
    /** 金融节点原始记录；订单未走贷款流程或尚未建档时返回空。 */
    private CarFinanceCase financeCase;
    /** 保险节点原始记录；页面如需展示保单状态，应直接消费该实体原始字段。 */
    private CarInsurancePolicy insurancePolicy;
    /** 上牌节点原始记录；预计办结时间等字段直接来自该实体。 */
    private CarOrderLicense orderLicense;
    private List<CarOrderFlowLog> flowLogs = Collections.emptyList();
    /** 订单礼品快照；门店和车主端仅展示名称、数量和发放状态。 */
    private List<CarOrderGiftPublicVO> gifts = Collections.emptyList();
}

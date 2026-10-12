package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.fasterxml.jackson.core.JsonProcessingException;

import com.fasterxml.jackson.core.type.TypeReference;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;

import com.ruoyi.server.entity.domain.DistAgentActivation;

import com.ruoyi.server.entity.domain.DistOpsWarningRecord;

import com.ruoyi.server.entity.domain.DistStore;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.entity.domain.DistUserRole;

import com.ruoyi.server.entity.dto.CommissionBusinessRuleDTO;

import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;

import com.ruoyi.server.enums.DistUserRoleType;

import com.ruoyi.server.enums.UserRoleDistributorStatus;

import com.ruoyi.server.mapper.DistBusinessAttributionSnapshotMapper;

import com.ruoyi.server.mapper.DistOpsWarningRecordMapper;

import com.ruoyi.common.exception.ServiceException;

import com.ruoyi.common.utils.StringUtils;

import lombok.Data;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import java.util.ArrayList;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.service.impl.DistBusinessAttributionSnapshotServiceImpl;

/** DistBusinessAttributionSnapshot 表的 MyBatis-Plus 服务契约。 */
public interface IDistBusinessAttributionSnapshotService extends IService<DistBusinessAttributionSnapshot> {
    String LEVEL_PROVINCE = "province";
    String LEVEL_CITY = "city";
    String LEVEL_DISTRICT = "district";
    String LEVEL_STORE = "store";
    String LEVEL_SALESMAN = "salesman";
    String LEVEL_DISTRIBUTOR = "distributor";
    String LEVEL_MANAGER_SCOPE = "manager_scope";
    String MODE_ORDINARY = "ordinary";
    String MODE_OWNER_DIRECT = "owner_direct";
    String MODE_SALESMAN_DIRECT = "salesman_direct";
    String MODE_STORE_DIRECT = "store_direct";
    String MODE_AGENT_DIRECT = "agent_direct";
    OwnerSalesmanAttributionService.ResolvedAttribution resolveOwnerOrderAttribution(Long ownerUserId, Long selectedStoreId);
    void requireOwnerCarOrder(Long ownerUserId);
    OwnerSalesmanAttributionService.ResolvedAttribution findOwnerSalesmanAttribution(Long ownerUserId);
    DistBusinessAttributionSnapshot capture(String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId, Long storeId, Long salesmanId);
    DistBusinessAttributionSnapshot captureOwnerAttribution(String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId, OwnerSalesmanAttributionService.ResolvedAttribution attribution);
    DistBusinessAttributionSnapshot captureOwnerAttribution(String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId, OwnerSalesmanAttributionService.ResolvedAttribution attribution, Long fulfillmentStoreId);
    /** 订单门店继续表示实际履约门店；指定归属门店仅用于门店和省市区代理分佣节点，null 表示推荐业务员未绑定门店。 */
    DistBusinessAttributionSnapshot captureOwnerAttributionWithStoreOverride(String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId, OwnerSalesmanAttributionService.ResolvedAttribution attribution, Long fulfillmentStoreId, Long storeAndRegionAttributionStoreId);
    DistBusinessAttributionSnapshot captureIndependentDirectAttribution(String businessType, String sourceType, Long sourceId, String sourceNo, Long buyerUserId, Long fulfillmentStoreId, Long promoterUserId, String promoterRole, String attributionMode);
    DistBusinessAttributionSnapshot tagDirectPromoter(String sourceType, Long sourceId, Long promoterUserId, String promoterRole, String attributionMode);
    DistBusinessAttributionSnapshot find(String sourceType, Long sourceId);
    void excludeAll(String sourceType, Long sourceId, String reason);
    DistBusinessAttributionSnapshot refreshEligibility(String sourceType, Long sourceId);
    List<DistBusinessAttributionSnapshotServiceImpl.AttributionNode> readNodes(DistBusinessAttributionSnapshot snapshot);
    FixedNewCarCommissionRuleDTO readFixedCommissionRule(DistBusinessAttributionSnapshot snapshot);
    FixedNewCarCommissionRuleDTO ensureFixedCommissionRule(DistBusinessAttributionSnapshot snapshot);
}

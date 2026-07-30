package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.backend.service.DistReferralRecordService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.DistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * App 合同签署编排服务。
 *
 * <p>合同记录是用户确认动作的审计事实；经理资格、门店签约和订单进度等业务摘要由合同类型决定，
 * 在签署事务中同步更新，避免出现合同已签而业务状态仍停留在待签的短暂不一致。</p>
 */
@Service
@RequiredArgsConstructor
public class DistContractSignRecordServiceImpl extends ServiceImpl<DistContractSignRecordMapper, DistContractSignRecord> implements IDistContractSignRecordService {

    private static final String CONFIRM_SOURCE_APP_MANUAL = "app_manual_confirm";
    private static final String SIGN_CHANNEL_MINIAPP = "miniapp";
    private static final String MANAGER_STATUS_EFFECTIVE = "effective";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final IDistUserService distUserService;
    private final DistUserRoleService distUserRoleService;
    private final IDistStoreService distStoreService;
    private final DistReferralRecordService distReferralRecordService;
    private final ICarOrderService carOrderService;

    /**
     * 签约中心首页按合同类型和签约状态排序，聚合出待签数量、已签数量和合同卡片列表。
     */
    @Override
    public AppContractSignCenterVO getSignCenter(Long distUserId) {
        DistUser user = requireCurrentUser(distUserId);
        List<DistContractSignRecord> records = listUserRecords(user.getId());
        records.sort(buildRecordComparator());

        int pendingCount = 0;
        int signedCount = 0;
        List<AppContractSignCenterVO.ContractCardVO> contractList = new ArrayList<>();
        for (DistContractSignRecord record : records) {
            if (record.getContractStatus() == ContractStatus.PENDING_SIGN) {
                pendingCount++;
            }
            if (record.getContractStatus() == ContractStatus.SIGNED) {
                signedCount++;
            }
            contractList.add(toCardVo(record));
        }

        return AppContractSignCenterVO.builder()
            .pendingCount(pendingCount)
            .signedCount(signedCount)
            .contractList(contractList)
            .build();
    }

    /**
     * 合同详情只允许当前用户查看自己的签约记录。
     */
    @Override
    public AppContractDetailVO getContractDetail(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        return toDetailVo(record);
    }

    /**
     * 首次打开合同详情时记录查看时间，后续重复进入不覆盖原始查看时刻。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO markViewed(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getViewedAt() == null) {
            record.setViewedAt(LocalDateTime.now());
            updateById(record);
        }
        return toDetailVo(record);
    }

    /**
     * 用户在小程序端确认签约后，除了更新合同状态，还要同步回各业务域摘要字段。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppContractDetailVO confirmSigned(Long distUserId, Long recordId) {
        DistContractSignRecord record = requireAccessibleRecord(distUserId, recordId);
        if (record.getContractStatus() == ContractStatus.CANCELLED) {
            throw new ServiceException("该合同已取消，无法确认签署");
        }
        if (record.getContractStatus() == ContractStatus.SIGNED) {
            return toDetailVo(record);
        }

        // 历史上如果已经带了签署时间，就沿用原值，避免二次确认把真实签约时刻覆盖掉。
        LocalDateTime signedAt = record.getSignedAt() != null ? record.getSignedAt() : LocalDateTime.now();
        LocalDateTime viewedAt = record.getViewedAt() != null ? record.getViewedAt() : signedAt;
        String confirmSource = isNotBlank(record.getConfirmSource()) ? record.getConfirmSource() : CONFIRM_SOURCE_APP_MANUAL;
        String signChannel = isNotBlank(record.getSignChannel()) ? record.getSignChannel() : SIGN_CHANNEL_MINIAPP;
        if (baseMapper.update(null, new LambdaUpdateWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getId, record.getId())
            .eq(DistContractSignRecord::getUserId, distUserId)
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .set(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)
            .set(DistContractSignRecord::getViewedAt, viewedAt)
            .set(DistContractSignRecord::getSignedAt, signedAt)
            .set(DistContractSignRecord::getConfirmSource, confirmSource)
            .set(DistContractSignRecord::getSignChannel, signChannel)) != 1) {
            DistContractSignRecord latest = requireAccessibleRecord(distUserId, recordId);
            if (latest.getContractStatus() == ContractStatus.CANCELLED) {
                throw new ServiceException("该合同已取消，无法确认签署");
            }
            if (latest.getContractStatus() == ContractStatus.SIGNED) {
                return toDetailVo(latest);
            }
            throw new ServiceException("合同状态已变更，请刷新后重试");
        }

        record.setViewedAt(viewedAt);
        record.setContractStatus(ContractStatus.SIGNED);
        record.setSignedAt(signedAt);
        record.setConfirmSource(confirmSource);
        record.setSignChannel(signChannel);

        // 合同签署只是入口动作，真正的业务状态还要同步到经理、门店或订单等摘要表。
        syncBusinessSummary(record);
        return toDetailVo(record);
    }

    /**
     * 校验当前用户存在，作为所有签约操作的统一前置条件。
     */
    private DistUser requireCurrentUser(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("用户未登录");
        }
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        return user;
    }

    /**
     * 合同记录既要存在，也必须属于当前用户本人，防止跨账号查看或确认。
     */
    private DistContractSignRecord requireAccessibleRecord(Long distUserId, Long recordId) {
        requireCurrentUser(distUserId);
        DistContractSignRecord record = getById(recordId);
        if (record == null) {
            throw new ServiceException("合同记录不存在");
        }
        if (record.getUserId() == null || !record.getUserId().equals(distUserId)) {
            throw new ServiceException("无权查看该合同");
        }
        return record;
    }

    /**
     * 签约中心按用户拉取全部记录，再由内存排序决定展示优先级。
     */
    private List<DistContractSignRecord> listUserRecords(Long userId) {
        List<DistContractSignRecord> records = list(
            new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getUserId, userId)
        );
        return records != null ? records : new ArrayList<>();
    }

    /**
     * 合同展示优先级先看合同类型，再看待签/已签/已取消状态，最后按主键稳定排序。
     */
    private Comparator<DistContractSignRecord> buildRecordComparator() {
        return Comparator
            .comparingInt((DistContractSignRecord record) -> getContractTypeOrder(record.getContractType()))
            .thenComparingInt(record -> record.getContractStatus() == ContractStatus.PENDING_SIGN ? 0 : record.getContractStatus() == ContractStatus.SIGNED ? 1 : 2)
            .thenComparing(DistContractSignRecord::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    /**
     * 卡片视图保留签约中心列表最关心的摘要信息。
     */
    private AppContractSignCenterVO.ContractCardVO toCardVo(DistContractSignRecord record) {
        return AppContractSignCenterVO.ContractCardVO.builder()
            .id(record.getId())
            .contractNo(defaultString(record.getContractNo()))
            .contractType(getContractTypeCode(record.getContractType()))
            .contractTypeText(resolveContractTypeText(record.getContractType()))
            .contractTitle(defaultDisplay(record.getContractTitle()))
            .contractStatus(getContractStatusCode(record.getContractStatus()))
            .contractStatusText(resolveContractStatusText(record.getContractStatus()))
            .contractUrl(defaultString(record.getContractUrl()))
            .bizType(record.getBizType() != null ? record.getBizType().getValue() : "")
            .bizId(record.getBizId())
            .partyAName(defaultString(record.getPartyAName()))
            .partyBName(defaultString(record.getPartyBName()))
            .signedAt(record.getSignedAt())
            .signedAtText(formatDateTime(record.getSignedAt()))
            .actionText(resolveActionText(record.getContractStatus()))
            .actionEnabled(resolveActionEnabled(record.getContractStatus()))
            .build();
    }

    /**
     * 详情视图输出完整签约快照，供小程序详情页直接渲染。
     */
    private AppContractDetailVO toDetailVo(DistContractSignRecord record) {
        return AppContractDetailVO.builder()
            .id(record.getId())
            .contractNo(defaultString(record.getContractNo()))
            .contractType(getContractTypeCode(record.getContractType()))
            .contractTypeText(resolveContractTypeText(record.getContractType()))
            .contractTitle(defaultDisplay(record.getContractTitle()))
            .contractStatus(getContractStatusCode(record.getContractStatus()))
            .contractStatusText(resolveContractStatusText(record.getContractStatus()))
            .contractUrl(defaultString(record.getContractUrl()))
            .templateCode(defaultString(record.getTemplateCode()))
            .templateVersion(defaultString(record.getTemplateVersion()))
            .contentSnapshot(defaultString(record.getContentSnapshot()))
            .partyAName(defaultString(record.getPartyAName()))
            .partyBName(defaultString(record.getPartyBName()))
            .signerName(defaultString(record.getSignerName()))
            .signerPhone(defaultString(record.getSignerPhone()))
            .signerIdCardNo(defaultString(record.getSignerIdCardNo()))
            .bizType(record.getBizType() != null ? record.getBizType().getValue() : "")
            .bizId(record.getBizId())
            .viewedAt(record.getViewedAt())
            .viewedAtText(formatDateTime(record.getViewedAt()))
            .signedAt(record.getSignedAt())
            .signedAtText(formatDateTime(record.getSignedAt()))
            .confirmSource(defaultString(record.getConfirmSource()))
            .signChannel(defaultString(record.getSignChannel()))
            .actionText(resolveActionText(record.getContractStatus()))
            .actionEnabled(resolveActionEnabled(record.getContractStatus()))
            .build();
    }

    /**
     * 不同合同类型对应不同业务域的回写动作，统一从这里分发。
     */
    private void syncBusinessSummary(DistContractSignRecord record) {
        if (record.getContractType() == ContractType.MARKETING_MANAGER) {
            syncMarketingManagerSummary(record);
            return;
        }
        if (record.getContractType() == ContractType.STORE_COOPERATION) {
            syncStoreSummary(record);
            return;
        }
        if (record.getContractType() == ContractType.CAR_PURCHASE) {
            syncCarOrderSummary(record);
        }
    }

    /**
     * 经理合同签署后，要把经理身份、生效状态和合同信息同步到用户角色表。
     */
    private void syncMarketingManagerSummary(DistContractSignRecord record) {
        Long userId = record.getUserId();
        if (userId == null) {
            throw new ServiceException("营销主管合同缺少签署用户");
        }

        DistUserRole role = distUserRoleService.getById(userId);
        if (role == null) {
            role = new DistUserRole();
            role.setUserId(userId);
        }
        role.setIsMarketingMgr(true);
        role.setContractSigned(true);
        role.setMgrContractNo(record.getContractNo());
        role.setMgrContractUrl(record.getContractUrl());
        role.setMgrContractSignedAt(record.getSignedAt());
        role.setMgrStatus(MANAGER_STATUS_EFFECTIVE);
        if (role.getMgrEffectiveAt() == null) {
            role.setMgrEffectiveAt(record.getSignedAt());
        }

        // 角色记录可能还不存在，因此这里要兼容新增和更新两种路径。
        if (distUserRoleService.getById(userId) == null) {
            distUserRoleService.save(role);
        } else {
            distUserRoleService.updateById(role);
        }
    }

    /**
     * 门店合作合同签署后，门店表和门店推荐记录都要同步成已签约。
     */
    private void syncStoreSummary(DistContractSignRecord record) {
        Long storeId = record.getBizId();
        if (storeId == null) {
            throw new ServiceException("门店合同缺少业务 ID");
        }

        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        store.setContractStatus(ContractStatus.SIGNED.getCode());
        store.setContractNo(record.getContractNo());
        store.setContractUrl(record.getContractUrl());
        store.setSignedTime(record.getSignedAt());
        distStoreService.updateById(store);

        // 门店如果是通过推荐链路入驻的，还要把推荐记录里的签约状态一起补齐。
        if (store.getReferralRecordId() != null) {
            DistReferralRecord referralRecord = distReferralRecordService.getById(store.getReferralRecordId());
            if (referralRecord != null) {
                referralRecord.setStoreSigned(1);
                referralRecord.setStoreSignedTime(record.getSignedAt());
                distReferralRecordService.updateById(referralRecord);
            }
        }
    }

    /**
     * 购车合同目前只校验订单存在，后续若补充订单签署摘要可继续在这里扩展。
     */
    private void syncCarOrderSummary(DistContractSignRecord record) {
        Long orderId = record.getBizId();
        if (orderId == null) {
            return;
        }
        CarOrder order = carOrderService.getById(orderId);
        if (order == null) {
            throw new ServiceException("车辆订单不存在");
        }
    }

    private int getContractTypeOrder(ContractType contractType) {
        if (contractType == ContractType.CAR_PURCHASE) {
            return 1;
        }
        if (contractType == ContractType.MARKETING_MANAGER) {
            return 2;
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return 3;
        }
        if (contractType == ContractType.AREA_AUTHORIZATION) {
            return 4;
        }
        return 99;
    }

    private String resolveContractTypeText(ContractType contractType) {
        if (contractType == ContractType.CAR_PURCHASE) {
            return "购车合同";
        }
        if (contractType == ContractType.MARKETING_MANAGER) {
            return "营销主管劳务合作协议";
        }
        if (contractType == ContractType.STORE_COOPERATION) {
            return "门店合作合同";
        }
        if (contractType == ContractType.AREA_AUTHORIZATION) {
            return "区域授权合同";
        }
        return "合同";
    }

    private String resolveContractStatusText(ContractStatus contractStatus) {
        return contractStatus != null ? contractStatus.getName() : "";
    }

    private String resolveActionText(ContractStatus contractStatus) {
        if (contractStatus == ContractStatus.SIGNED) {
            return "查看";
        }
        if (contractStatus == ContractStatus.CANCELLED) {
            return "已取消";
        }
        return "去签署";
    }

    private boolean resolveActionEnabled(ContractStatus contractStatus) {
        return contractStatus != ContractStatus.CANCELLED;
    }

    private String getContractTypeCode(ContractType contractType) {
        return contractType != null ? contractType.getValue() : "";
    }

    private String getContractStatusCode(ContractStatus contractStatus) {
        return contractStatus != null ? contractStatus.getCode() : "";
    }

    private String formatDateTime(LocalDateTime value) {
        return value != null ? value.format(DATE_TIME_FORMATTER) : "";
    }

    private String defaultDisplay(String value) {
        return isNotBlank(value) ? value : "--";
    }
}

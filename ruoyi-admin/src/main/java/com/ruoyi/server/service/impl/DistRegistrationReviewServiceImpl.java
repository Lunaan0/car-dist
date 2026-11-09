package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistRegistrationReviewQueryDTO;
import com.ruoyi.server.entity.vo.DistRegistrationReviewVO;
import com.ruoyi.server.enums.IdCardType;
import com.ruoyi.server.enums.RegistrationAuditStatus;
import com.ruoyi.server.service.IDistRegistrationReviewService;
import com.ruoyi.server.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 港澳台实名注册人工审核实现。
 *
 * <p>审核仅针对 audit_status=PENDING 的车主账号；通过/驳回都要求状态仍为 PENDING，
 * 用乐观条件更新避免两名运营同时操作时相互覆盖。</p>
 */
@Service
@RequiredArgsConstructor
public class DistRegistrationReviewServiceImpl implements IDistRegistrationReviewService {

    private final IDistUserService distUserService;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties storageProperties;

    @Override
    public IPage<DistRegistrationReviewVO> listPage(DistRegistrationReviewQueryDTO query) {
        DistRegistrationReviewQueryDTO effective = query == null ? new DistRegistrationReviewQueryDTO() : query;
        long pageNum = PageUtils.normalizePageNum(effective.getPageNum());
        long pageSize = PageUtils.normalizePageSize(effective.getPageSize(), 10, 100);
        String auditStatus = StringUtils.isNotBlank(effective.getAuditStatus())
                ? effective.getAuditStatus().trim().toUpperCase() : RegistrationAuditStatus.PENDING.getCode();
        IPage<DistUser> page = distUserService.page(new Page<>(pageNum, pageSize),
                new LambdaQueryWrapper<DistUser>()
                        .eq(DistUser::getAuditStatus, auditStatus)
                        .like(StringUtils.isNotBlank(effective.getPhone()), DistUser::getPhone, effective.getPhone())
                        .like(StringUtils.isNotBlank(effective.getRealName()), DistUser::getRealName, effective.getRealName())
                        .orderByDesc(DistUser::getId));
        return page.convert(user -> toVo(user, false));
    }

    @Override
    public DistRegistrationReviewVO getDetail(Long id) {
        DistUser user = requireReviewUser(id);
        return toVo(user, true);
    }

    @Override
    public void approve(Long id) {
        transition(id, RegistrationAuditStatus.APPROVED.getCode(), null);
    }

    @Override
    public void reject(Long id, String remark) {
        String normalizedRemark = remark == null ? "" : remark.trim();
        if (normalizedRemark.isEmpty()) {
            throw new ServiceException("驳回原因不能为空");
        }
        if (normalizedRemark.length() > 255) {
            throw new ServiceException("驳回原因过长");
        }
        transition(id, RegistrationAuditStatus.REJECTED.getCode(), normalizedRemark);
    }

    private void transition(Long id, String targetStatus, String remark) {
        requireReviewUser(id);
        // 带上 PENDING 前置条件更新，避免与并发审核操作相互覆盖。
        boolean updated = distUserService.update(new UpdateWrapper<DistUser>()
                .eq("id", id)
                .eq("audit_status", RegistrationAuditStatus.PENDING.getCode())
                .set("audit_status", targetStatus)
                .set("audit_remark", remark));
        if (!updated) {
            throw new ServiceException("该记录已被处理，请刷新后重试");
        }
    }

    private DistUser requireReviewUser(Long id) {
        if (id == null) {
            throw new ServiceException("审核记录不存在");
        }
        DistUser user = distUserService.getById(id);
        if (user == null) {
            throw new ServiceException("审核记录不存在");
        }
        return user;
    }

    private DistRegistrationReviewVO toVo(DistUser user, boolean includeFullIdCardNo) {
        IdCardType idCardType = IdCardType.normalize(user.getIdCardType());
        RegistrationAuditStatus auditStatus = RegistrationAuditStatus.parse(user.getAuditStatus());
        return DistRegistrationReviewVO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .realName(user.getRealName())
                .phone(user.getPhone())
                .phoneRegion(user.getPhoneRegion())
                .idCardType(idCardType.getCode())
                .idCardTypeMessage(idCardType.getMessage())
                .maskedIdCardNo(maskIdCardNo(user.getIdCardNo()))
                .idCardNo(includeFullIdCardNo ? user.getIdCardNo() : null)
                .idCardImageUrls(resolveIdCardImageUrls(user.getIdCardImages()))
                .auditStatus(auditStatus.getCode())
                .auditStatusMessage(auditStatus.getMessage())
                .auditRemark(user.getAuditRemark())
                .createTime(user.getCreateTime())
                .build();
    }

    private String maskIdCardNo(String idCardNo) {
        if (StringUtils.isBlank(idCardNo)) {
            return "";
        }
        String value = idCardNo.trim();
        if (value.length() <= 6) {
            return "***";
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 3);
    }

    private List<String> resolveIdCardImageUrls(String idCardImages) {
        if (StringUtils.isBlank(idCardImages)) {
            return new ArrayList<>();
        }
        List<String> urls = new ArrayList<>();
        Arrays.stream(idCardImages.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .forEach(objectKey -> urls.add(objectStorageService.createPresignedPreviewUrl(storageProperties.getPrivateBucket(), objectKey)));
        return urls;
    }
}

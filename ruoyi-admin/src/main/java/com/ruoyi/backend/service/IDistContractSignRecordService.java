package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 统一合同签署记录表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
public interface IDistContractSignRecordService extends IService<DistContractSignRecord> {

    AppContractSignCenterVO getSignCenter(Long distUserId);

    AppContractDetailVO getContractDetail(Long distUserId, Long recordId);

    AppContractDetailVO markViewed(Long distUserId, Long recordId);

    AppContractDetailVO confirmSigned(Long distUserId, Long recordId);
}

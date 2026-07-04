package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;

public interface AppContractService {

    AppContractSignCenterVO getSignCenter(Long distUserId);

    AppContractDetailVO getContractDetail(Long distUserId, Long recordId);

    AppContractDetailVO markViewed(Long distUserId, Long recordId);

    AppContractDetailVO confirmSigned(Long distUserId, Long recordId);
}

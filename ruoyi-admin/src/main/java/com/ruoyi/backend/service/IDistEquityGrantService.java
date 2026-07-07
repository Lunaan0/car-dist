package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.dto.DistEquityGrantPageDTO;
import com.ruoyi.backend.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.backend.entity.dto.DistEquityTargetPageDTO;
import com.ruoyi.backend.entity.vo.DistEquitySummaryVO;
import com.ruoyi.backend.entity.vo.DistEquityTargetVO;

import java.util.List;

public interface IDistEquityGrantService extends IService<DistEquityGrant> {

    IPage<DistEquityGrant> listPage(DistEquityGrantPageDTO query);

    List<DistEquityGrant> listByQuery(DistEquityGrantPageDTO query);

    DistEquityGrant getGrantInfo(Long id);

    DistEquitySummaryVO getSummary();

    IPage<DistEquityTargetVO> listTargetPage(DistEquityTargetPageDTO query);

    void addGrant(DistEquityGrantSaveDTO dto);

    void editGrant(DistEquityGrantSaveDTO dto);

    void removeGrant(Long[] ids);
}

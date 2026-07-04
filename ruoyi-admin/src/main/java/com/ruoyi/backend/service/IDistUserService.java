package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;

import java.util.List;

public interface IDistUserService extends IService<DistUser> {

    IPage<DistUser> listPage(Integer pageNum, Integer pageSize, String phone, String roleType, Integer level,
                             Boolean status, Boolean isStoreEmployee);

    void addDistUser(DistUser distUser);

    void editDistUser(DistUser distUser);

    void updateEmployeeFlag(DistUserEmployeeUpdateDTO dto);

    void removeDistUser(Long[] ids);

    List<DistUser> getSubordinates(Long userId);

    List<DistUser> traceUpline(Long userId);

    boolean countByPromotionCode(String code);
}

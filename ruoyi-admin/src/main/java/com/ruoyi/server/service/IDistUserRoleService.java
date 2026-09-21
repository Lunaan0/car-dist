package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistUserRole;

import com.ruoyi.server.mapper.DistUserRoleMapper;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistUserRole 表的 MyBatis-Plus 服务契约。 */
public interface IDistUserRoleService extends IService<DistUserRole> {
    boolean updateManagerQualificationCache(Long userId, int orderCount, int targetCount, String managerStatus);
}

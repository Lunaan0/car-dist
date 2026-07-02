package com.ruoyi.backend.service.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.springframework.stereotype.Service;

@Service
public class DistUserServiceImpl extends ServiceImpl<DistUserMapper, DistUser> implements IDistUserService {

    @Override
    public IPage<DistUser> listPage(Integer pageNum, Integer pageSize, String phone, String roleType, Integer level, String status) {
        Page<DistUser> page = new Page<>(pageNum != null ? pageNum : 1, pageSize != null ? pageSize : 10);
        LambdaQueryWrapper<DistUser> qw = new LambdaQueryWrapper<>();
        qw.like(StringUtils.isNotEmpty(phone), DistUser::getPhone, phone);
        qw.eq(StringUtils.isNotEmpty(roleType), DistUser::getRoleType, roleType);
        qw.eq(level != null, DistUser::getLevel, level);
        qw.eq(StringUtils.isNotEmpty(status), DistUser::getStatus, status);
        qw.orderByDesc(DistUser::getCreateTime);
        return page(page, qw);
    }

    @Override
    public void addDistUser(DistUser distUser) {
        if (!checkPhoneUnique(distUser)) {
            throw new ServiceException("新增用户失败，手机号'" + distUser.getPhone() + "'已存在");
        }
        distUser.setCreateBy(SecurityUtils.getUsername());
        if (!save(distUser)) {
            throw new ServiceException("新增用户失败");
        }
    }

    @Override
    public void editDistUser(DistUser distUser) {
        if (!checkPhoneUnique(distUser)) {
            throw new ServiceException("修改用户失败，手机号'" + distUser.getPhone() + "'已存在");
        }
        distUser.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distUser)) {
            throw new ServiceException("修改用户失败");
        }
    }

    @Override
    public void removeDistUser(Long[] ids) {
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除用户失败");
        }
    }

    @Override
    public List<DistUser> getSubordinates(Long userId) {
        LambdaQueryWrapper<DistUser> qw = new LambdaQueryWrapper<>();
        qw.eq(DistUser::getParentId, userId);
        qw.orderByAsc(DistUser::getLevel);
        return list(qw);
    }

    @Override
    public List<DistUser> traceUpline(Long userId) {
        List<DistUser> chain = new ArrayList<>();
        Long currentId = userId;
        // 最多追溯10层防止死循环
        int maxDepth = 10;
        while (currentId != null && maxDepth-- > 0) {
            DistUser user = getById(currentId);
            if (user == null) {
                break;
            }
            // 只收集 level>=1（入佣金链）的用户，按 level 升序排列
            if (user.getLevel() != null && user.getLevel() >= 1) {
                chain.add(0, user); // 插入到列表头部，保证从业务员→总部的顺序
            }
            currentId = user.getParentId();
        }
        return chain;
    }


    /*
    * 这里是统计这个字段的相同的数量
     */
    @Override
    public boolean countByPromotionCode(String code) {
        return count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPromotionCode, code)) > 0;
    }

    private boolean checkPhoneUnique(DistUser distUser) {
        Long id = distUser.getId() != null ? distUser.getId() : -1L;
        return !exists(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getPhone, distUser.getPhone())
            .ne(id != -1L, DistUser::getId, id));
    }
}
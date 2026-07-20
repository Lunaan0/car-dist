package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import org.springframework.stereotype.Service;

/**
 * 新车订单算价信息 CRUD 服务。
 *
 * <p>该服务当前没有独立业务契约，直接继承 MyBatis-Plus 通用能力，避免保留空接口与空实现类。</p>
 */
@Service
public class CarOrderInfoService extends ServiceImpl<CarOrderInfoMapper, CarOrderInfo> {
}

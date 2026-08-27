package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * MQ 可靠性台账 Mapper 不属于传统 {@code *.mapper} 包，需在 admin 模块单独注册。
 *
 * <p>用 {@link BaseMapper} 作为扫描标记，确保只代理三个持久化 Mapper；不能直接扫描整个
 * {@code backend.mq} 包，否则 {@link BusinessEventHandler} 等普通接口也会被 MyBatis 当作 Mapper，
 * 进而在应用启动时产生缺失 SQL statement 错误。</p>
 */
@Configuration
@MapperScan(basePackageClasses = BusinessEventConsumeLogMapper.class, markerInterface = BaseMapper.class)
public class BusinessEventMapperConfiguration {
}

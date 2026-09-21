package com.ruoyi.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistAgentSnapshot;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.mapper.DistAgentSnapshotMapper;

import com.ruoyi.common.exception.ServiceException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.ArrayList;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistAgentSnapshot 表的 MyBatis-Plus 服务契约。 */
public interface IDistAgentSnapshotService extends IService<DistAgentSnapshot> {
    void createSnapshot(Long orderId, Long customerUserId, List<DistUser> chain);
}

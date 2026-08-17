package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.AgentWorkPlanPhoto;
import com.ruoyi.backend.mapper.AgentWorkPlanPhotoMapper;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 在计划状态事务提交后，以独立事务清理未引用的现场照片及其登记记录。 */
@Service
@RequiredArgsConstructor
public class AgentWorkPlanPhotoCleanupService {
    private final AgentWorkPlanPhotoMapper photoMapper;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties storageProperties;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cleanup(Long planId, List<String> retainedKeys) {
        photoMapper.selectList(new LambdaQueryWrapper<AgentWorkPlanPhoto>().eq(AgentWorkPlanPhoto::getPlanId, planId))
            .stream().filter(photo -> !retainedKeys.contains(photo.getObjectKey())).forEach(photo -> {
                try {
                    objectStorageService.delete(storageProperties.getPrivateBucket(), photo.getObjectKey());
                    photoMapper.deleteById(photo.getId());
                } catch (Exception ignored) {
                    // 保留失败对象的登记记录，后续运维可以按记录重试，不能影响已经提交的计划状态。
                }
            });
    }
}

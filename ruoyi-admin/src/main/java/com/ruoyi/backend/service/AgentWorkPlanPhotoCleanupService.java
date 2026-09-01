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

/** 由对象存储 MQ 消费者在独立事务中清理未引用的现场照片及其登记记录。 */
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
                    // 已不存在的对象等价于删除成功；登记记录仍需清除，保证重试可以收敛。
                    if (objectStorageService.exists(storageProperties.getPrivateBucket(), photo.getObjectKey())) {
                        objectStorageService.delete(storageProperties.getPrivateBucket(), photo.getObjectKey());
                    }
                    photoMapper.deleteById(photo.getId());
                } catch (Exception exception) {
                    // 交给业务事件消费者标记失败并定向重试，不能把对象存储故障伪装成清理成功。
                    throw new IllegalStateException("清理工作计划现场照片失败，photoId=" + photo.getId(), exception);
                }
            });
    }
}

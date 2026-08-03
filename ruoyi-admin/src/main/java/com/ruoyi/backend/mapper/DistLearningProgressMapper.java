package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistLearningProgress;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface DistLearningProgressMapper extends BaseMapper<DistLearningProgress> {

    /**
     * 进度事件可能由滚动、视频播放和页面退出同时触发，必须让数据库原子保留较大进度，
     * 不能依赖“先查再改”的非原子流程。
     */
    @Insert("""
        INSERT INTO dist_learning_progress
          (user_id, content_id, progress_percent, last_position, learning_status,
           first_learn_time, last_learn_time, completed_time, create_time, update_time)
        VALUES
          (#{item.userId}, #{item.contentId}, #{item.progressPercent}, #{item.lastPosition}, #{item.learningStatus},
           #{item.firstLearnTime}, #{item.lastLearnTime}, #{item.completedTime}, NOW(), NOW())
        ON DUPLICATE KEY UPDATE
          progress_percent = GREATEST(progress_percent, VALUES(progress_percent)),
          last_position = VALUES(last_position),
          learning_status = IF(learning_status = 'COMPLETED' OR VALUES(learning_status) = 'COMPLETED',
                               'COMPLETED', 'LEARNING'),
          last_learn_time = VALUES(last_learn_time),
          completed_time = COALESCE(completed_time, VALUES(completed_time)),
          update_time = NOW()
        """)
    int upsertMonotonic(@Param("item") DistLearningProgress progress);
}


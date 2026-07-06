package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistUserChangeLog;
import com.ruoyi.backend.entity.vo.DistUserChangeLogVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DistUserChangeLogMapper extends BaseMapper<DistUserChangeLog> {

    IPage<DistUserChangeLogVO> selectManagePage(Page<DistUserChangeLogVO> page,
                                                @Param("userId") Long userId,
                                                @Param("keyword") String keyword,
                                                @Param("changeType") String changeType,
                                                @Param("userIds") List<Long> userIds);

    List<DistUserChangeLogVO> selectRecentByUserId(@Param("userId") Long userId,
                                                   @Param("limit") Integer limit);
}

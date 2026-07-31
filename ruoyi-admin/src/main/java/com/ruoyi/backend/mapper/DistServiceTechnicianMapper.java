package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface DistServiceTechnicianMapper extends BaseMapper<DistServiceTechnician> {

    /**
     * Locks the technician row before deciding whether another rescue order can be assigned.
     * The lock serializes all assignment paths for the same technician inside one database transaction.
     */
    @Select("SELECT id FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    Long lockTechnicianForRescue(@Param("technicianId") Long technicianId);
}

package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistStoreAgentUpgradeApplication;
import org.apache.ibatis.annotations.Select;

public interface DistStoreAgentUpgradeApplicationMapper extends BaseMapper<DistStoreAgentUpgradeApplication> {
    @Select("SELECT * FROM dist_store_agent_upgrade_application WHERE id = #{id} FOR UPDATE")
    DistStoreAgentUpgradeApplication selectForUpdate(Long id);
}

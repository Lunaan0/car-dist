package com.ruoyi.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.ai.entity.po.AgentSystemPromptConfig;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AgentSystemPromptConfigMapper extends BaseMapper<AgentSystemPromptConfig> {
    @Insert("INSERT IGNORE INTO agent_system_prompt_config (prompt_key, prompt_name, create_by, update_by) "
        + "VALUES (#{promptKey}, #{promptName}, #{operator}, #{operator})")
    int insertIfAbsent(@Param("promptKey") String promptKey, @Param("promptName") String promptName,
                       @Param("operator") String operator);

    @Select("SELECT * FROM agent_system_prompt_config WHERE prompt_key = #{promptKey} FOR UPDATE")
    AgentSystemPromptConfig selectForUpdate(@Param("promptKey") String promptKey);
}

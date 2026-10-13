package com.ruoyi.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.ai.entity.po.AgentSystemPromptVersion;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface AgentSystemPromptVersionMapper extends BaseMapper<AgentSystemPromptVersion> {
    @Select("SELECT * FROM agent_system_prompt_version WHERE id = #{id} FOR UPDATE")
    AgentSystemPromptVersion selectForUpdate(@Param("id") Long id);

    @Select("SELECT COALESCE(MAX(version_no), 0) + 1 FROM agent_system_prompt_version WHERE prompt_key = #{promptKey}")
    int selectNextVersionNo(@Param("promptKey") String promptKey);

    /** 版本历史列表不返回 LONGTEXT 正文，避免分页浏览重复传输提示词内容。 */
    @Select("SELECT id, prompt_key, version_no, source_version_id, content_hash, content_length, status, "
        + "submitted_by, submitted_at, reviewed_by, review_opinion, reviewed_at, published_at, "
        + "create_by, create_time, update_by, update_time, remark "
        + "FROM agent_system_prompt_version WHERE prompt_key = #{promptKey} ORDER BY version_no DESC")
    List<AgentSystemPromptVersion> selectSummaries(@Param("promptKey") String promptKey);
}

package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dist_permission_role_scope_user")
public class DistPermissionRoleScopeUser {

    @TableId(value = "role_id")
    private Long roleId;

    private Long targetUserId;
}

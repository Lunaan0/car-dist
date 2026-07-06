package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dist_permission_role_menu")
public class DistPermissionRoleMenu {

    @TableId(value = "role_id")
    private Long roleId;

    private Long menuId;
}

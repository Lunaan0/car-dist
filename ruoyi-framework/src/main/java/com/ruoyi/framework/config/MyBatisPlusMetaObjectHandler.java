package com.ruoyi.framework.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.ruoyi.common.utils.SecurityUtils;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.util.Date;

@Component
public class MyBatisPlusMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        try {
            String username = SecurityUtils.getUsername();
            strictInsertFill(metaObject, "createBy", String.class, username);
            strictInsertFill(metaObject, "createTime", Date.class, new Date());
            strictInsertFill(metaObject, "updateBy", String.class, username);
            strictInsertFill(metaObject, "updateTime", Date.class, new Date());
        } catch (Exception e) {
            strictInsertFill(metaObject, "createTime", Date.class, new Date());
            strictInsertFill(metaObject, "updateTime", Date.class, new Date());
        }
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        try {
            String username = SecurityUtils.getUsername();
            strictUpdateFill(metaObject, "updateBy", String.class, username);
            strictUpdateFill(metaObject, "updateTime", Date.class, new Date());
        } catch (Exception e) {
            strictUpdateFill(metaObject, "updateTime", Date.class, new Date());
        }
    }
}
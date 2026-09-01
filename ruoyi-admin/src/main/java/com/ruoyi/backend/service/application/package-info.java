/**
 * 应用层：以业务用例为单位编排流程，并承担跨持久化操作的事务边界。
 *
 * <p>这里不放 HTTP 响应包装，也不直接暴露数据库实体。controller 只负责绑定请求、鉴权入口和响应包装。</p>
 */
package com.ruoyi.backend.service.application;

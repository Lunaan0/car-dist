##  项目开发规范
项目已经有一套完整的规范，核心要点：

- 实体类 ：继承 BaseEntity ，自动获得 createBy 、 createTime 、 updateBy 、 updateTime 、 remark 字段
- 三层架构 ： controller → service → mapper
- 工具类 ： SecurityUtils 获取当前用户， RedisCache 操作缓存， StringUtils 字符串工具等
- 异常处理 ：抛出 ServiceException ，由全局异常处理器统一处理
- 统一返回 ：使用 Result<T> 或 AjaxResult 封装响应
  domain放实体类 ；dto；vo
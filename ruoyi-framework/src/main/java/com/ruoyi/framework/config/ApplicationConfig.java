package com.ruoyi.framework.config;

import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import jakarta.annotation.PostConstruct;
import java.text.SimpleDateFormat;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/**
 * 程序注解配置
 *
 * @author ruoyi
 */
@Configuration
// 表示通过aop框架暴露该代理对象,AopContext能够访问
@EnableAspectJAutoProxy(exposeProxy = true)
// 指定要扫描的Mapper类的包的路径
@MapperScan("com.ruoyi.**.mapper")
public class ApplicationConfig
{
    /** HTTP JSON 统一输出的本地日期时间格式。 */
    private static final DateTimeFormatter APP_DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 统一固定业务系统的默认时区。
     * 不能继续依赖部署机器/JVM 的默认时区，否则一旦运行环境被设置为 UTC，
     * BaseEntity 时间字段的 JSON 序列化、MyBatisPlus 自动填充 new Date()、
     * 以及其他走 systemDefault 的旧逻辑都会整体偏移 8 小时。
     */
    private static final TimeZone APP_TIME_ZONE = TimeZone.getTimeZone("Asia/Shanghai");

    /**
     * 启动时显式固定 JVM 默认时区，保证全链路时间口径和数据库、前端展示保持一致。
     * 这里不仅要影响 Jackson，还要兜住仍然依赖默认时区的历史代码路径。
     */
    @PostConstruct
    public void setDefaultTimeZone()
    {
        TimeZone.setDefault(APP_TIME_ZONE);
    }

    /**
     * 时区配置
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonObjectMapperCustomization()
    {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        dateFormat.setTimeZone(APP_TIME_ZONE);
        return jacksonObjectMapperBuilder -> jacksonObjectMapperBuilder
            .timeZone(APP_TIME_ZONE)
            .dateFormat(dateFormat)
            .serializers(new LocalDateTimeSerializer(APP_DATE_TIME_FORMATTER))
            .deserializers(new FlexibleLocalDateTimeDeserializer());
    }
}

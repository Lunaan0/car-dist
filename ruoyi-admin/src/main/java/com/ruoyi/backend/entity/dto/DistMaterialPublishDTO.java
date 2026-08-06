package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Data
public class DistMaterialPublishDTO {

    @NotNull(message = "素材ID不能为空")
    private Long id;

    /**
     * 管理端日期选择器提交空格分隔的日期时间；上架接口必须与素材保存接口使用相同格式，
     * 否则编辑页可正常回显但点击上架时会因 LocalDateTime 反序列化失败而无法提交。
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishEndTime;
}

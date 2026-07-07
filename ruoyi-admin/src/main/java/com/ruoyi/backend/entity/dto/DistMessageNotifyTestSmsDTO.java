package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

@Data
public class DistMessageNotifyTestSmsDTO {

    @NotBlank(message = "测试手机号不能为空")
    private String phoneNumber;

    private String sceneCode;

    private String templateCode;

    private String outId;

    private Map<String, String> templateParams;
}

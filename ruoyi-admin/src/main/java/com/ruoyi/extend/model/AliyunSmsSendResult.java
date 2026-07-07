package com.ruoyi.extend.model;

import lombok.Data;

@Data
public class AliyunSmsSendResult {

    private Boolean success;

    private String code;

    private String message;

    private String requestId;

    private String bizId;

    private String phoneNumber;

    private String templateCode;

    private String sceneCode;
}

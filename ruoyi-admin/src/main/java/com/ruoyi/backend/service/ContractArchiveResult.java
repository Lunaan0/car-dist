package com.ruoyi.backend.service;

/** 已写入私有对象存储的合同归档结果。 */
public record ContractArchiveResult(String bucket, String objectKey, String fileName,
                                    String sha256, String renderVersion) {
}

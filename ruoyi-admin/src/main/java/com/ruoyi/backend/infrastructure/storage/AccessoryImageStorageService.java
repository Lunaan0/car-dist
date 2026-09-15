package com.ruoyi.backend.infrastructure.storage;

import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 配件商品图片的对象存储地址转换适配器。
 *
 * <p>该类只处理对象键与公开访问地址之间的技术转换，不参与商品状态、库存或交易等业务决策。
 * 旧数据曾将本地静态资源路径 {@code /profile/accessory/...} 直接写入配件表，因此客户端会向应用
 * 服务器请求不存在的文件。现在图片对象保存在 RustFS 公共桶中，配件表保存对象键，接口输出时再统一
 * 转换为应用代理的公开访问地址。</p>
 */
@Service
@RequiredArgsConstructor
public class AccessoryImageStorageService {

    private static final String LEGACY_PROFILE_PREFIX = "/profile/";

    private final ObjectStorageService objectStorageService;

    /**
     * 将数据库中的配件图片值转换为可供客户端访问的 RustFS 公共地址。
     * 已经是 URL 的新数据保持原样，以兼容通用上传组件当前保存的稳定代理地址。
     */
    public String resolveDisplayUrl(String accessoryImage) {
        if (StringUtils.isBlank(accessoryImage)) {
            return null;
        }
        String normalized = normalizeForStorage(accessoryImage);
        if (normalized.startsWith("http://") || normalized.startsWith("https://")
                || normalized.startsWith("/app/storage/public/")) {
            return normalized;
        }
        try {
            return objectStorageService.getPublicObjectUrl(normalized);
        } catch (Exception ignored) {
            // 图片对象可能已被清理或迁移；展示字段降级为空，不能阻断商城列表及购物车接口。
            return null;
        }
    }

    /**
     * 将历史本地静态资源路径收敛为 RustFS 公共桶对象键。
     * 不在此处迁移或复制文件，调用方保存的键必须已经对应 RustFS 中的公开对象。
     */
    public String normalizeForStorage(String accessoryImage) {
        if (StringUtils.isBlank(accessoryImage)) {
            return null;
        }
        String normalized = accessoryImage.trim();
        if (normalized.startsWith(LEGACY_PROFILE_PREFIX)) {
            return normalized.substring(LEGACY_PROFILE_PREFIX.length());
        }
        return normalized;
    }
}

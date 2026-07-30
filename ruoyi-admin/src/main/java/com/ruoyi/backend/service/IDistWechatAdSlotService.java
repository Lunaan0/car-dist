package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistWechatAdSlot;
import com.ruoyi.backend.entity.dto.DistWechatAdSlotSaveDTO;
import com.ruoyi.backend.entity.dto.AppWechatAdRuntimeReportDTO;
import com.ruoyi.backend.entity.vo.AppWechatAdSlotVO;
import com.ruoyi.backend.entity.vo.DistWechatAdSlotVO;

/** 微信小程序流量主广告位服务。 */
public interface IDistWechatAdSlotService extends IService<DistWechatAdSlot> {

    IPage<DistWechatAdSlotVO> listPage(Integer pageNum, Integer pageSize, String slotCode, String status);

    DistWechatAdSlotVO getDetail(Long id);

    void addSlot(DistWechatAdSlotSaveDTO saveDTO);

    void updateSlot(DistWechatAdSlotSaveDTO saveDTO);

    void removeSlots(Long[] ids);

    /** @return 仅返回已启用广告位；未配置或已停用时返回 null，App 不应保留空白区域。 */
    AppWechatAdSlotVO getEnabledForApp(String slotCode);

    /** 记录已登录小程序用户的最近一次广告组件运行结果，供运营后台排查审核、无填充和配置错误。 */
    void reportRuntimeStatus(String slotCode, AppWechatAdRuntimeReportDTO reportDTO);
}

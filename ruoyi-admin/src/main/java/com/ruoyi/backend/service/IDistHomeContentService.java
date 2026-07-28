package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistHomeContent;
import com.ruoyi.backend.entity.dto.DistHomeContentSaveDTO;
import com.ruoyi.backend.entity.vo.DistHomeContentVO;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 车主首页内容服务。 */
public interface IDistHomeContentService extends IService<DistHomeContent> {

    IPage<DistHomeContentVO> listPage(Integer pageNum, Integer pageSize, String title, String contentType, String status);

    DistHomeContentVO getContentDetail(Long id);

    void addContent(DistHomeContentSaveDTO saveDTO);

    void updateContent(DistHomeContentSaveDTO saveDTO);

    ObjectStorageUploadVo uploadContentMedia(MultipartFile file, String fileType);

    void removeContents(Long[] ids);

    List<DistHomeContentVO> listEnabledForApp();
}

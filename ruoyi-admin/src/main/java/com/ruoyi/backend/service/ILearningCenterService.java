package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.LearningCategorySaveDTO;
import com.ruoyi.backend.entity.dto.LearningContentSaveDTO;
import com.ruoyi.backend.entity.dto.LearningProgressSaveDTO;
import com.ruoyi.backend.entity.vo.LearningCategoryVO;
import com.ruoyi.backend.entity.vo.LearningContentVO;
import com.ruoyi.backend.entity.vo.LearningProgressVO;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 车主学习中心的 App 阅读闭环与后台运营能力。 */
public interface ILearningCenterService {

    List<LearningCategoryVO> listCategoriesForAdmin();

    void updateCategory(LearningCategorySaveDTO saveDTO);

    IPage<LearningContentVO> listContentsForAdmin(Integer pageNum, Integer pageSize, String categoryCode,
                                                   String title, String contentType, String publishStatus);

    LearningContentVO getContentForAdmin(Long id);

    Long addContent(LearningContentSaveDTO saveDTO);

    void updateContent(LearningContentSaveDTO saveDTO);

    void removeContents(Long[] ids);

    void publishContent(Long id);

    void offlineContent(Long id);

    Long copyPolicyVersion(Long id);

    ObjectStorageUploadVo uploadMedia(MultipartFile file, String fileType);

    LearningCategoryVO getCategoryForApp(Long userId, String categoryCode);

    IPage<LearningContentVO> listContentsForApp(Long userId, String categoryCode, boolean history,
                                                Integer pageNum, Integer pageSize);

    LearningContentVO getContentForApp(Long userId, Long id);

    LearningProgressVO saveProgress(Long userId, Long contentId, LearningProgressSaveDTO saveDTO);
}


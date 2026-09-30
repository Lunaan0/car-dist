<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">营销素材与内容管控</div>
        <div class="page-subtitle">总部统一维护海报、短视频、推广文案与分享话术，配合审核、上架和下架流程，统一全网营销口径。</div>
      </div>
      <div class="page-actions">
        <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:material:add']">新增素材</el-button>
        <el-button icon="el-icon-download" size="small" @click="handleExport" v-hasPermi="['dist:material:export']">导出</el-button>
      </div>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="88px" class="filter-form">
      <el-form-item label="素材标题">
        <el-input v-model="queryParams.title" placeholder="请输入素材标题" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="素材类型">
        <el-select v-model="queryParams.materialType" placeholder="全部" clearable>
          <el-option v-for="item in materialTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="分类">
        <el-select v-model="queryParams.categoryName" placeholder="全部" clearable>
          <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="审核状态">
        <el-select v-model="queryParams.auditStatus" placeholder="全部" clearable>
          <el-option v-for="item in auditStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="上架状态">
        <el-select v-model="queryParams.status" placeholder="全部" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="materialList" border class="material-table">
      <el-table-column label="封面" width="110" align="center">
        <template slot-scope="scope">
          <el-image v-if="scope.row.coverPreviewUrl" :src="scope.row.coverPreviewUrl" fit="cover" class="thumb" :preview-src-list="[scope.row.coverPreviewUrl]" @error="onListCoverPreviewError(scope.row)" />
          <div v-else class="thumb-placeholder">{{ scope.row.coverUrl ? (scope.row.coverPreviewError ? '封面加载失败' : '加载中') : '暂无封面' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="素材标题" prop="title" min-width="180" show-overflow-tooltip />
      <el-table-column label="类型" width="110">
        <template slot-scope="scope">
          <el-tag size="small" effect="plain">{{ formatMaterialType(scope.row.materialType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="分类 / 专题" min-width="180" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ scope.row.categoryName || '-' }}</div>
          <div class="sub-cell">{{ scope.row.topicName || '未设置专题' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="适用车型" min-width="130" show-overflow-tooltip>
        <template slot-scope="scope">
          {{ scope.row.applicableModel || '全部车型' }}
        </template>
      </el-table-column>
      <el-table-column label="统一话术" prop="shareTitle" min-width="200" show-overflow-tooltip />
      <el-table-column label="审核状态" width="110">
        <template slot-scope="scope">
          <el-tag size="small" :type="auditStatusType(scope.row.auditStatus)">{{ formatAuditStatus(scope.row.auditStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="上架状态" width="110">
        <template slot-scope="scope">
          <el-tag size="small" :type="statusType(scope.row.status)">{{ formatStatus(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发布时间窗" min-width="220">
        <template slot-scope="scope">
          <div>{{ scope.row.publishStartTime || '立即' }}</div>
          <div class="sub-cell">{{ scope.row.publishEndTime || '长期有效' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="权限" min-width="180">
        <template slot-scope="scope">
          <div class="perm-tags">
            <el-tag size="mini" :type="scope.row.allowPreview === 1 ? 'success' : 'info'">预览{{ scope.row.allowPreview === 1 ? '开' : '关' }}</el-tag>
            <el-tag size="mini" :type="scope.row.allowSave === 1 ? 'success' : 'info'">保存{{ scope.row.allowSave === 1 ? '开' : '关' }}</el-tag>
            <el-tag size="mini" :type="scope.row.allowShare === 1 ? 'success' : 'info'">分享{{ scope.row.allowShare === 1 ? '开' : '关' }}</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="280" fixed="right">
        <template slot-scope="scope">
          <div class="action-buttons">
            <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:material:edit']">编辑</el-button>
            <el-button size="mini" type="text" @click="handleAudit(scope.row)" v-hasPermi="['dist:material:audit']">审核</el-button>
            <el-button
              v-if="scope.row.status !== '0'"
              size="mini"
              type="text"
              @click="handlePublish(scope.row)"
              v-hasPermi="['dist:material:publish']"
            >上架</el-button>
            <el-button
              v-if="scope.row.status === '0'"
              size="mini"
              type="text"
              @click="handleOffline(scope.row)"
              v-hasPermi="['dist:material:offline']"
            >下架</el-button>
            <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:material:remove']">删除</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="queryParams.pageNum"
      :limit.sync="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog :title="form.id ? '编辑营销素材' : '新增营销素材'" :visible.sync="open" width="980px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="16" class="material-form-grid">
          <el-col :span="12">
            <el-form-item label="素材标题" prop="title">
              <el-input v-model="form.title" maxlength="64" show-word-limit placeholder="请输入素材标题" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="素材类型" prop="materialType">
              <el-select v-model="form.materialType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in materialTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类名称" prop="categoryName">
              <el-select
                v-model="form.categoryName"
                clearable
                placeholder="请选择分类"
                style="width: 100%"
              >
                <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="专题名称" prop="topicName">
              <el-input v-model="form.topicName" maxlength="64" show-word-limit placeholder="如：七月成交冲刺" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="适用车型" prop="applicableModel">
              <el-select v-model="form.applicableModel" filterable clearable placeholder="不选择则适用于全部车型" style="width: 100%">
                <el-option v-for="item in formOptions.applicableModels" :key="item" :label="item" :value="item" />
              </el-select>
              <div class="form-field-hint">留空表示全车型通用；选择车型后仅对该车型展示。</div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="标签" prop="featureTags">
              <div class="feature-tag-editor" @click="focusFeatureTagInput">
                <el-tag
                  v-for="tag in featureTagValues"
                  :key="tag"
                  closable
                  disable-transitions
                  @close="removeFeatureTag(tag)"
                >{{ tag }}</el-tag>
                <el-input
                  ref="featureTagInput"
                  v-model="featureTagInput"
                  class="feature-tag-input"
                  placeholder="输入标签后按回车"
                  @keyup.enter.native.stop.prevent="addFeatureTags"
                  @blur="addFeatureTags"
                />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="副标题" prop="subTitle">
              <el-input v-model="form.subTitle" maxlength="128" show-word-limit placeholder="补充说明或一句话卖点" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="封面图片" prop="coverUrl">
              <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="request => uploadMedia(request, 'coverUrl')">
                <el-button size="small" icon="el-icon-upload">上传封面</el-button>
              </el-upload>
              <el-image v-if="formMediaPreviewUrls.coverUrl" :src="formMediaPreviewUrls.coverUrl" fit="cover" class="form-cover-preview" @error="onFormMediaPreviewError('coverUrl')" />
              <div v-if="formMediaPreviewErrors.coverUrl" class="media-preview-error">封面预览加载失败</div>
            </el-form-item>
          </el-col>

          <template v-if="form.materialType === 'poster'">
            <el-col :span="24">
              <el-form-item label="海报原图" prop="contentUrl">
                <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="request => uploadMedia(request, 'contentUrl')">
                  <el-button size="small" icon="el-icon-upload">上传海报原图</el-button>
                </el-upload>
                <el-image v-if="formMediaPreviewUrls.contentUrl" :src="formMediaPreviewUrls.contentUrl" fit="contain" class="form-content-preview" @error="onFormMediaPreviewError('contentUrl')" />
                <div v-if="formMediaPreviewErrors.contentUrl" class="media-preview-error">海报预览加载失败</div>
              </el-form-item>
            </el-col>
          </template>

          <template v-if="form.materialType === 'video'">
            <el-col :span="24">
              <el-form-item label="视频文件" prop="contentUrl">
                <el-upload :show-file-list="false" accept="video/mp4" :http-request="request => uploadMedia(request, 'contentUrl')">
                  <el-button size="small" icon="el-icon-upload">上传 MP4 视频</el-button>
                </el-upload>
                <video v-if="formMediaPreviewUrls.contentUrl" :src="formMediaPreviewUrls.contentUrl" controls preload="metadata" class="form-content-preview" @error="onFormMediaPreviewError('contentUrl')" />
                <div v-if="formMediaPreviewErrors.contentUrl" class="media-preview-error">视频预览加载失败</div>
              </el-form-item>
            </el-col>
          </template>

          <template v-if="form.materialType === 'article'">
            <el-col :span="24">
              <el-form-item label="推广正文" prop="contentText">
                <el-input v-model="form.contentText" type="textarea" :rows="8" placeholder="请输入标准推广文案正文，供全员统一引用。" />
              </el-form-item>
            </el-col>
          </template>

          <el-col :span="24">
            <el-form-item label="分享标题" prop="shareTitle">
              <el-input v-model="form.shareTitle" maxlength="128" show-word-limit placeholder="全员分享时统一展示的标题" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="分享描述" prop="shareDesc">
              <el-input v-model="form.shareDesc" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="分享卡片描述文案" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="统一话术" prop="shareText">
              <el-input v-model="form.shareText" type="textarea" :rows="4" maxlength="1000" show-word-limit placeholder="总部统一推广话术，所有成员按此转发。" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="价格口径" prop="pricePolicy">
              <el-input v-model="form.pricePolicy" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="如涉及价格、补贴、活动方案，请统一说明口径。" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="合规提示" prop="complianceNotice">
              <el-input v-model="form.complianceNotice" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="填写总部统一合规提示、禁用词提醒、不可承诺事项等。" />
            </el-form-item>
          </el-col>

          <el-col :span="6">
            <el-form-item label="允许预览" prop="allowPreview">
              <el-switch v-model="form.allowPreview" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="允许保存" prop="allowSave">
              <el-switch v-model="form.allowSave" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="允许分享" prop="allowShare">
              <el-switch v-model="form.allowShare" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="默认状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio label="2">草稿</el-radio>
                <el-radio label="1">下架</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序值" prop="sortOrder">
              <el-input-number v-model="form.sortOrder" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始时间" prop="publishStartTime">
              <el-date-picker
                v-model="form.publishStartTime"
                type="datetime"
                value-format="yyyy-MM-dd HH:mm:ss"
                placeholder="上架开始时间"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束时间" prop="publishEndTime">
              <el-date-picker
                v-model="form.publishEndTime"
                type="datetime"
                value-format="yyyy-MM-dd HH:mm:ss"
                placeholder="上架结束时间"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="运营备注" prop="remark">
              <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" show-word-limit placeholder="内部运营备注，如投放场景、适用范围、更新提醒等。" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="素材审核" :visible.sync="auditOpen" width="480px" append-to-body>
      <el-form ref="auditFormRef" :model="auditForm" :rules="auditRules" label-width="100px">
        <el-form-item label="审核结果" prop="auditStatus">
          <el-radio-group v-model="auditForm.auditStatus">
            <el-radio label="1">审核通过</el-radio>
            <el-radio label="2">审核驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="auditForm.auditStatus === '2' ? '驳回原因' : '审核备注'" prop="auditRemark">
          <el-input
            v-model="auditForm.auditRemark"
            type="textarea"
            :rows="4"
            :placeholder="auditForm.auditStatus === '2' ? '请填写驳回原因，便于运营修改后重新提交。' : '可填写审核备注。'"
          />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitAudit">确定</el-button>
        <el-button @click="auditOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="上架素材" :visible.sync="publishOpen" width="520px" append-to-body>
      <el-form ref="publishFormRef" :model="publishForm" label-width="110px">
        <el-form-item label="开始时间">
          <el-date-picker
            v-model="publishForm.publishStartTime"
            type="datetime"
            value-format="yyyy-MM-dd HH:mm:ss"
            placeholder="为空则立即上架"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间">
          <el-date-picker
            v-model="publishForm.publishEndTime"
            type="datetime"
            value-format="yyyy-MM-dd HH:mm:ss"
            placeholder="为空则长期有效"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitPublish">确定上架</el-button>
        <el-button @click="publishOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="下架素材" :visible.sync="offlineOpen" width="480px" append-to-body>
      <el-form ref="offlineFormRef" :model="offlineForm" label-width="100px">
        <el-form-item label="下架原因">
          <el-input v-model="offlineForm.offlineReason" type="textarea" :rows="4" placeholder="建议记录下架原因，便于后续追溯。" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitOffline">确认下架</el-button>
        <el-button @click="offlineOpen = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addMaterial,
  auditMaterial,
  exportMaterial,
  getMaterial,
  getMaterialFormOptions,
  getMaterialMediaPreviewUrl,
  listMaterial,
  offlineMaterial,
  publishMaterial,
  removeMaterial,
  uploadMaterialMedia,
  updateMaterial
} from '@/api/dist/material'
import { conditionalRequiredRule, lengthRule, requiredSelect, requiredUpload, switchRequired, integerRangeRule, dateStartRule, dateEndRule, requiredString } from '@/utils/dist-form-rules'

export default {
  name: 'DistMaterialAdmin',
  data() {
    return {
      loading: false,
      total: 0,
      open: false,
      auditOpen: false,
      publishOpen: false,
      offlineOpen: false,
      materialList: [],
      featureTagValues: [],
      featureTagInput: '',
      // 素材表保存稳定公开地址，页面预览使用应用代理 URL，不把 RustFS 内网地址交给浏览器。
      formMediaPreviewUrls: {
        coverUrl: '',
        contentUrl: ''
      },
      formMediaPreviewErrors: { coverUrl: false, contentUrl: false },
      mediaPreviewUrlCache: {},
      formOptions: {
        applicableModels: []
      },
      categoryOptions: [
        { label: '新品上市', value: '新品上市' },
        { label: '门店活动', value: '门店活动' }
      ],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        title: undefined,
        materialType: undefined,
        categoryName: undefined,
        auditStatus: undefined,
        status: undefined
      },
      materialTypeOptions: [
        { label: '海报', value: 'poster' },
        { label: '短视频', value: 'video' },
        { label: '推广文案', value: 'article' }
      ],
      auditStatusOptions: [
        { label: '待审核', value: '0' },
        { label: '审核通过', value: '1' },
        { label: '已驳回', value: '2' }
      ],
      statusOptions: [
        { label: '已上架', value: '0' },
        { label: '已下架', value: '1' },
        { label: '草稿', value: '2' }
      ],
      form: this.getForm(),
      auditForm: this.getAuditForm(),
      publishForm: this.getPublishForm(),
      offlineForm: this.getOfflineForm(),
      rules: {
        // 素材标题：必填 + 最长 64 字符（与 maxlength 一致）
        title: [...requiredString('素材标题', 64)],
        // 素材类型：必选
        materialType: requiredSelect('素材类型'),
        // 封面图片必填：素材列表与前端分享都依赖封面图展示
        coverUrl: requiredUpload('封面图片'),
        // 内容资源条件必填：根据 materialType 决定上传海报/视频还是填写推广正文
        // - poster/video：必须上传 contentUrl
        // - article：必须填写 contentText
        contentUrl: [
          {
            validator: (rule, value, callback) => {
              if (this.form.materialType === 'poster' || this.form.materialType === 'video') {
                if (!value) {
                  return callback(new Error('请上传内容资源'))
                }
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        contentText: [
          {
            validator: (rule, value, callback) => {
              if (this.form.materialType === 'article') {
                if (!value || !String(value).trim()) {
                  return callback(new Error('请输入推广正文'))
                }
              }
              callback()
            },
            trigger: 'blur'
          }
        ],
        // 副标题：非必填，填写时限制长度
        subTitle: lengthRule('副标题', 128),
        // 分类名称：必填，素材归档需要分类
        categoryName: [...requiredSelect('分类名称'), ...lengthRule('分类名称', 64)],
        // 专题名称：非必填，填写时限制长度
        topicName: lengthRule('专题名称', 64),
        // 适用车型：非必填，留空表示全车型通用
        applicableModel: lengthRule('适用车型', 100),
        // 分享标题：必填，分享推广时需要标题
        shareTitle: [...requiredString('分享标题', 128)],
        // 分享描述：非必填，填写时限制长度
        shareDesc: lengthRule('分享描述', 500),
        // 统一话术：必填，推广素材需要统一话术
        shareText: [...requiredString('统一话术', 1000)],
        // 价格口径：非必填，填写时限制长度
        pricePolicy: lengthRule('价格口径', 500),
        // 合规提示：所有素材都必须明确合规边界，草稿也不能保存空值，避免后续审核或上架遗漏。
        complianceNotice: [...requiredString('合规提示', 500)],
        // 默认状态必选：草稿/下架
        status: requiredSelect('默认状态'),
        // 三个权限开关：业务上必须明确设置（1=允许 / 0=禁止），避免接口默认值丢失导致权限异常
        allowPreview: switchRequired('允许预览'),
        allowSave: switchRequired('允许保存'),
        allowShare: switchRequired('允许分享'),
        // 排序值：整数 0-32767
        sortOrder: integerRangeRule('排序值', { min: 0, max: 32767 }),
        // 上架时间窗：开始时间必须早于结束时间
        publishStartTime: dateStartRule('上架开始时间', () => this.form.publishEndTime, { required: false }),
        publishEndTime: dateEndRule('上架结束时间', () => this.form.publishStartTime, { required: false }),
        // 运营备注：非必填，填写时限制长度
        remark: lengthRule('运营备注', 255)
      },
      // 素材审核表单校验：
      // - auditStatus：必选
      // - auditRemark：驳回时作为驳回原因必填（auditStatus === '2'），最长 500 字符；通过时作为审核备注非必填但仍校验长度
      auditRules: {
        auditStatus: [{ required: true, message: '请选择审核结果', trigger: 'change' }],
        auditRemark: [
          ...conditionalRequiredRule('驳回原因', () => this.auditForm.auditStatus === '2'),
          ...lengthRule('驳回原因', 500)
        ]
      }
    }
  },
  created() {
    this.getList()
    this.getFormOptions()
  },
  methods: {
    getForm() {
      return {
        id: undefined,
        title: '',
        subTitle: '',
        materialType: 'poster',
        categoryName: '',
        topicName: '',
        featureTags: '',
        applicableModel: '',
        coverUrl: '',
        contentUrl: '',
        contentText: '',
        shareTitle: '',
        shareDesc: '',
        shareText: '',
        pricePolicy: '',
        complianceNotice: '',
        posterWidth: undefined,
        posterHeight: undefined,
        allowPreview: 1,
        allowSave: 1,
        allowShare: 1,
        status: '2',
        sortOrder: 0,
        publishStartTime: '',
        publishEndTime: '',
        remark: ''
      }
    },
    getAuditForm() {
      return {
        id: undefined,
        auditStatus: '1',
        auditRemark: ''
      }
    },
    getPublishForm() {
      return {
        id: undefined,
        publishStartTime: '',
        publishEndTime: ''
      }
    },
    getOfflineForm() {
      return {
        id: undefined,
        offlineReason: ''
      }
    },
    uploadMedia(request, field) {
      const formData = new FormData()
      formData.append('file', request.file)
      uploadMaterialMedia(formData).then(response => {
        const uploaded = response.data || {}
        this.form[field] = uploaded.accessUrl || ''
        this.resolveFormMediaPreviewUrl(field)
        if (field === 'contentUrl') {
          // 时长、文件大小等元数据由后台读取实际文件生成，只用于服务端校验，不参与页面展示或提交。
          this.form.posterWidth = undefined
          this.form.posterHeight = undefined
        }
        this.$modal.msgSuccess('上传成功，保存后将在后台解析媒体信息')
        request.onSuccess(uploaded)
      }).catch(error => {
        request.onError(error)
      })
    },
    getList() {
      this.loading = true
      listMaterial(this.queryParams).then(response => {
        const page = response.data || {}
        this.materialList = page.records || []
        this.resolveListCoverPreviewUrls(this.materialList)
        this.total = page.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getFormOptions() {
      getMaterialFormOptions().then(response => {
        this.formOptions = Object.assign(this.formOptions, response.data || {})
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        title: undefined,
        materialType: undefined,
        categoryName: undefined,
        auditStatus: undefined,
        status: undefined
      }
      this.getList()
    },
    handleAdd() {
      this.form = this.getForm()
      this.featureTagValues = []
      this.featureTagInput = ''
      this.formMediaPreviewUrls = { coverUrl: '', contentUrl: '' }
      this.formMediaPreviewErrors = { coverUrl: false, contentUrl: false }
      this.open = true
    },
    handleEdit(row) {
      getMaterial(row.id).then(response => {
        const material = response.data || {}
        this.form = Object.assign(this.getForm(), material, {
          // 兼容已部署旧版本返回的 ISO 时间，保证回显后不改时间直接保存也符合后端入参格式。
          publishStartTime: this.normalizeDateTimeValue(material.publishStartTime),
          publishEndTime: this.normalizeDateTimeValue(material.publishEndTime)
        })
        this.featureTagValues = this.parseFeatureTags(this.form.featureTags)
        this.featureTagInput = ''
        this.resolveFormMediaPreviewUrls()
        this.open = true
      })
    },
    getMediaPreviewUrl(objectUrl) {
      if (!objectUrl) {
        return Promise.resolve('')
      }
      if (Object.prototype.hasOwnProperty.call(this.mediaPreviewUrlCache, objectUrl)) {
        return Promise.resolve(this.mediaPreviewUrlCache[objectUrl])
      }
      return getMaterialMediaPreviewUrl(objectUrl).then(response => {
        const previewUrl = this.normalizeMaterialMediaUrl(response.data || '')
        // 空字符串也要缓存：对象存储未配置或预览不可用时，避免刷新列表重复请求。
        this.$set(this.mediaPreviewUrlCache, objectUrl, previewUrl)
        return previewUrl
      })
    },
    normalizeMaterialMediaUrl(url) {
      if (!url) return ''
      const apiBase = String(process.env.VUE_APP_BASE_API || '').replace(/\/+$/, '')
      const apiOrigin = /^https?:\/\//i.test(apiBase) ? apiBase : `${window.location.origin}${apiBase}`
      if (url.startsWith('/app/storage/public/')) return `${apiOrigin}${url}`
      const loopbackHost = /^https?:\/\/(?:localhost|127\.0\.0\.1|0\.0\.0\.0|\[::1\])(?::\d+)?(?=\/|$)/i
      if (!loopbackHost.test(url)) return url
      return apiOrigin ? url.replace(loopbackHost, apiOrigin) : url
    },
    resolveListCoverPreviewUrls(materials) {
      materials.forEach(material => {
        this.$set(material, 'coverPreviewUrl', '')
        this.$set(material, 'coverPreviewError', false)
        this.getMediaPreviewUrl(material.coverUrl).then(previewUrl => {
          if (this.materialList.indexOf(material) !== -1) {
            this.$set(material, 'coverPreviewUrl', previewUrl)
            this.$set(material, 'coverPreviewError', Boolean(material.coverUrl && !previewUrl))
          }
        }).catch(() => {
          if (this.materialList.indexOf(material) !== -1) this.$set(material, 'coverPreviewError', true)
        })
      })
    },
    onListCoverPreviewError(material) {
      this.$set(material, 'coverPreviewUrl', '')
      this.$set(material, 'coverPreviewError', true)
    },
    resolveFormMediaPreviewUrls() {
      this.resolveFormMediaPreviewUrl('coverUrl')
      this.resolveFormMediaPreviewUrl('contentUrl')
    },
    resolveFormMediaPreviewUrl(field) {
      const objectUrl = this.form[field]
      this.formMediaPreviewUrls[field] = ''
      this.formMediaPreviewErrors[field] = false
      this.getMediaPreviewUrl(objectUrl).then(previewUrl => {
        // 异步请求返回时再次比对原始地址，避免旧文件的地址覆盖刚上传文件的回显。
        if (this.form[field] === objectUrl) {
          this.formMediaPreviewUrls[field] = previewUrl
          this.formMediaPreviewErrors[field] = Boolean(objectUrl && !previewUrl)
        }
      }).catch(() => {
        if (this.form[field] === objectUrl) this.formMediaPreviewErrors[field] = Boolean(objectUrl)
      })
    },
    onFormMediaPreviewError(field) {
      this.formMediaPreviewUrls[field] = ''
      this.formMediaPreviewErrors[field] = true
    },
    parseFeatureTags(value) {
      const tags = []
      String(value || '').split(/[,，]/).forEach(item => {
        const tag = item.trim()
        if (tag && !tags.includes(tag)) {
          tags.push(tag)
        }
      })
      return tags
    },
    addFeatureTags() {
      const newTags = this.parseFeatureTags(this.featureTagInput)
      if (!newTags.length) {
        this.featureTagInput = ''
        return
      }
      if (newTags.some(tag => tag.length > 20)) {
        this.$modal.msgWarning('单个标签不能超过20个字符')
        return
      }
      const mergedTags = this.featureTagValues.slice()
      newTags.forEach(tag => {
        if (!mergedTags.includes(tag)) {
          mergedTags.push(tag)
        }
      })
      if (mergedTags.length > 10) {
        this.$modal.msgWarning('标签最多添加10个')
        return
      }
      this.featureTagValues = mergedTags
      this.featureTagInput = ''
    },
    removeFeatureTag(tag) {
      this.featureTagValues = this.featureTagValues.filter(item => item !== tag)
    },
    focusFeatureTagInput() {
      this.$refs.featureTagInput && this.$refs.featureTagInput.focus()
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) {
          return
        }
        const data = Object.assign({}, this.form, {
          featureTags: this.featureTagValues.join(','),
          // 空白车型统一按“全车型通用”保存，避免前后端对空字符串和 null 的语义不一致。
          applicableModel: this.form.applicableModel ? String(this.form.applicableModel).trim() : null
        })
        const request = this.form.id ? updateMaterial(data) : addMaterial(data)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
    },
    handleAudit(row) {
      this.auditForm = Object.assign(this.getAuditForm(), {
        id: row.id,
        auditStatus: row.auditStatus === '2' ? '2' : '1'
      })
      this.auditOpen = true
    },
    submitAudit() {
      this.$refs.auditFormRef.validate(valid => {
        if (!valid) {
          return
        }
        auditMaterial(this.auditForm).then(() => {
          this.$modal.msgSuccess('审核完成')
          this.auditOpen = false
          this.getList()
        })
      })
    },
    handlePublish(row) {
      this.publishForm = Object.assign(this.getPublishForm(), {
        id: row.id,
        publishStartTime: this.normalizeDateTimeValue(row.publishStartTime),
        publishEndTime: this.normalizeDateTimeValue(row.publishEndTime)
      })
      this.publishOpen = true
    },
    normalizeDateTimeValue(value) {
      return typeof value === 'string' ? value.replace('T', ' ') : (value || '')
    },
    submitPublish() {
      publishMaterial(this.publishForm).then(() => {
        this.$modal.msgSuccess('上架成功')
        this.publishOpen = false
        this.getList()
      })
    },
    handleOffline(row) {
      this.offlineForm = Object.assign(this.getOfflineForm(), {
        id: row.id
      })
      this.offlineOpen = true
    },
    submitOffline() {
      offlineMaterial(this.offlineForm).then(() => {
        this.$modal.msgSuccess('下架成功')
        this.offlineOpen = false
        this.getList()
      })
    },
    handleDelete(row) {
      this.$modal.confirm(`确认删除素材“${row.title}”吗？`).then(() => {
        return removeMaterial(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    handleExport() {
      exportMaterial(this.queryParams)
    },
    formatMaterialType(value) {
      const item = this.materialTypeOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    formatAuditStatus(value) {
      const item = this.auditStatusOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    formatStatus(value) {
      const item = this.statusOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    auditStatusType(value) {
      if (value === '1') {
        return 'success'
      }
      if (value === '2') {
        return 'danger'
      }
      return 'warning'
    },
    statusType(value) {
      if (value === '0') {
        return 'success'
      }
      if (value === '1') {
        return 'info'
      }
      return 'warning'
    }
  }
}
</script>

<style scoped>
.material-form-grid {
  display: flex;
  flex-wrap: wrap;
}

.feature-tag-editor {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 4px 8px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  background: #fff;
  transition: border-color 0.2s, box-shadow 0.2s;
  cursor: text;
}

.feature-tag-editor:hover {
  border-color: #c0c4cc;
}

.feature-tag-editor:focus-within {
  border-color: #409eff;
  box-shadow: 0 0 0 1px #409eff inset;
}

.feature-tag-input {
  flex: 1;
  min-width: 150px;
}

.feature-tag-editor ::v-deep .feature-tag-input .el-input__inner {
  height: 30px;
  padding: 0;
  border: 0;
  box-shadow: none;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
  padding: 18px 20px;
  border-radius: 14px;
  background: linear-gradient(135deg, #eef8ff 0%, #f8fcff 56%, #ffffff 100%);
  border: 1px solid #d8e8f8;
}

.page-actions {
  display: flex;
  gap: 10px;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}

.page-subtitle {
  margin-top: 6px;
  color: #6d7785;
  line-height: 1.6;
}

.filter-form {
  padding: 14px 16px 2px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 8px 24px rgba(31, 45, 61, 0.05);
}

.thumb {
  width: 64px;
  height: 64px;
  border-radius: 10px;
  background: #f5f7fa;
}

.thumb-placeholder {
  width: 64px;
  height: 64px;
  margin: 0 auto;
  border-radius: 10px;
  background: #f5f7fa;
  color: #909399;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.form-cover-preview,
.form-content-preview {
  display: block;
  width: 120px;
  height: 90px;
  margin-top: 10px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  background: #f5f7fa;
}

.media-preview-error {
  margin-top: 8px;
  color: #909399;
  font-size: 12px;
}

.uploaded-media-name {
  margin-top: 8px;
  color: #606266;
  font-size: 12px;
  word-break: break-all;
}

.form-field-hint {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}

.sub-cell {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}

.perm-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

/* Element UI duplicates fixed columns into a separate overlay table. Keep the
 * overlay opaque so the scrolling table underneath cannot bleed through. */
.material-table ::v-deep .el-table__fixed-right,
.material-table ::v-deep .el-table__fixed-right tr,
.material-table ::v-deep .el-table__fixed-right td {
  background-color: #fff;
}

.material-table ::v-deep .el-table__fixed-right th {
  background-color: #f8f8f9;
}

.material-table ::v-deep .el-table__fixed-right .hover-row > td {
  background-color: #f5f7fa;
}

.action-buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px 6px;
}

.action-buttons .el-button {
  margin: 0;
  padding: 3px 4px;
  white-space: nowrap;
}
</style>

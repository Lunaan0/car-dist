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

    <el-table v-loading="loading" :data="materialList" border>
      <el-table-column label="封面" width="110" align="center">
        <template slot-scope="scope">
          <el-image v-if="scope.row.coverPreviewUrl" :src="scope.row.coverPreviewUrl" fit="cover" class="thumb" :preview-src-list="[scope.row.coverPreviewUrl]" />
          <div v-else class="thumb-placeholder">{{ scope.row.coverUrl ? '加载中' : '暂无封面' }}</div>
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
              <el-input v-model="form.title" placeholder="请输入素材标题" />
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
            <el-form-item label="分类名称">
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
            <el-form-item label="专题名称">
              <el-input v-model="form.topicName" placeholder="如：七月成交冲刺" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="适用车型">
              <el-select v-model="form.applicableModel" filterable clearable placeholder="请选择适用车型" style="width: 100%">
                <el-option v-for="item in formOptions.applicableModels" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="标签">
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
            <el-form-item label="副标题">
              <el-input v-model="form.subTitle" placeholder="补充说明或一句话卖点" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="封面图片">
              <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="request => uploadMedia(request, 'coverUrl')">
                <el-button size="small" icon="el-icon-upload">上传封面</el-button>
              </el-upload>
              <el-image v-if="formMediaPreviewUrls.coverUrl" :src="formMediaPreviewUrls.coverUrl" fit="cover" class="form-cover-preview" />
            </el-form-item>
          </el-col>

          <template v-if="form.materialType === 'poster'">
            <el-col :span="24">
              <el-form-item label="海报原图">
                <el-upload :show-file-list="false" accept="image/jpeg,image/png,image/webp" :http-request="request => uploadMedia(request, 'contentUrl')">
                  <el-button size="small" icon="el-icon-upload">上传海报原图</el-button>
                </el-upload>
                <el-image v-if="formMediaPreviewUrls.contentUrl" :src="formMediaPreviewUrls.contentUrl" fit="contain" class="form-content-preview" />
              </el-form-item>
            </el-col>
          </template>

          <template v-if="form.materialType === 'video'">
            <el-col :span="24">
              <el-form-item label="视频文件">
                <el-upload :show-file-list="false" accept="video/mp4" :http-request="request => uploadMedia(request, 'contentUrl')">
                  <el-button size="small" icon="el-icon-upload">上传 MP4 视频</el-button>
                </el-upload>
                <video v-if="formMediaPreviewUrls.contentUrl" :src="formMediaPreviewUrls.contentUrl" controls preload="metadata" class="form-content-preview" />
              </el-form-item>
            </el-col>
          </template>

          <template v-if="form.materialType === 'article'">
            <el-col :span="24">
              <el-form-item label="推广正文">
                <el-input v-model="form.contentText" type="textarea" :rows="8" placeholder="请输入标准推广文案正文，供全员统一引用。" />
              </el-form-item>
            </el-col>
          </template>

          <el-col :span="24">
            <el-form-item label="分享标题">
              <el-input v-model="form.shareTitle" placeholder="全员分享时统一展示的标题" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="分享描述">
              <el-input v-model="form.shareDesc" type="textarea" :rows="2" placeholder="分享卡片描述文案" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="统一话术">
              <el-input v-model="form.shareText" type="textarea" :rows="4" placeholder="总部统一推广话术，所有成员按此转发。" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="价格口径">
              <el-input v-model="form.pricePolicy" type="textarea" :rows="2" placeholder="如涉及价格、补贴、活动方案，请统一说明口径。" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="合规提示">
              <el-input v-model="form.complianceNotice" type="textarea" :rows="3" placeholder="填写总部统一合规提示、禁用词提醒、不可承诺事项等。" />
            </el-form-item>
          </el-col>

          <el-col :span="6">
            <el-form-item label="允许预览">
              <el-switch v-model="form.allowPreview" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="允许保存">
              <el-switch v-model="form.allowSave" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="允许分享">
              <el-switch v-model="form.allowShare" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>

          <el-col :span="12">
            <el-form-item label="默认状态">
              <el-radio-group v-model="form.status">
                <el-radio label="2">草稿</el-radio>
                <el-radio label="1">下架</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序值">
              <el-input-number v-model="form.sortOrder" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始时间">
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
            <el-form-item label="结束时间">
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
            <el-form-item label="运营备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="内部运营备注，如投放场景、适用范围、更新提醒等。" />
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
        <el-form-item label="审核备注" prop="auditRemark">
          <el-input v-model="auditForm.auditRemark" type="textarea" :rows="4" placeholder="驳回时建议填写原因，便于运营修改。" />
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
      // 预签名地址只用于当前页面回显，素材表仍保存稳定 OSS 地址，不能将会过期的地址参与保存。
      formMediaPreviewUrls: {
        coverUrl: '',
        contentUrl: ''
      },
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
        title: [{ required: true, message: '请输入素材标题', trigger: 'blur' }],
        materialType: [{ required: true, message: '请选择素材类型', trigger: 'change' }]
      },
      auditRules: {
        auditStatus: [{ required: true, message: '请选择审核结果', trigger: 'change' }]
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
      this.open = true
    },
    handleEdit(row) {
      getMaterial(row.id).then(response => {
        this.form = Object.assign(this.getForm(), response.data || {})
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
      if (this.mediaPreviewUrlCache[objectUrl]) {
        return Promise.resolve(this.mediaPreviewUrlCache[objectUrl])
      }
      return getMaterialMediaPreviewUrl(objectUrl).then(response => {
        const previewUrl = response.data || ''
        if (previewUrl) {
          this.$set(this.mediaPreviewUrlCache, objectUrl, previewUrl)
        }
        return previewUrl
      })
    },
    resolveListCoverPreviewUrls(materials) {
      materials.forEach(material => {
        this.$set(material, 'coverPreviewUrl', '')
        this.getMediaPreviewUrl(material.coverUrl).then(previewUrl => {
          if (this.materialList.indexOf(material) !== -1) {
            this.$set(material, 'coverPreviewUrl', previewUrl)
          }
        }).catch(() => {})
      })
    },
    resolveFormMediaPreviewUrls() {
      this.resolveFormMediaPreviewUrl('coverUrl')
      this.resolveFormMediaPreviewUrl('contentUrl')
    },
    resolveFormMediaPreviewUrl(field) {
      const objectUrl = this.form[field]
      this.formMediaPreviewUrls[field] = ''
      this.getMediaPreviewUrl(objectUrl).then(previewUrl => {
        // 异步请求返回时再次比对原始地址，避免旧文件的地址覆盖刚上传文件的回显。
        if (this.form[field] === objectUrl) {
          this.formMediaPreviewUrls[field] = previewUrl
        }
      }).catch(() => {})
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
          featureTags: this.featureTagValues.join(',')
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
        publishStartTime: row.publishStartTime || '',
        publishEndTime: row.publishEndTime || ''
      })
      this.publishOpen = true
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

.uploaded-media-name {
  margin-top: 8px;
  color: #606266;
  font-size: 12px;
  word-break: break-all;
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
</style>

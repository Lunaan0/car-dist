<template>
  <div class="app-container">
    <el-tabs v-model="activeTab" @tab-click="handleTabChange">
      <el-tab-pane label="学习内容" name="content">
        <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch" label-width="84px">
          <el-form-item label="学习分类" prop="categoryCode">
            <el-select v-model="queryParams.categoryCode" clearable placeholder="请选择分类">
              <el-option v-for="item in categories" :key="item.categoryCode" :label="item.categoryName" :value="item.categoryCode" />
            </el-select>
          </el-form-item>
          <el-form-item label="内容标题" prop="title"><el-input v-model="queryParams.title" clearable placeholder="请输入标题" @keyup.enter.native="handleQuery" /></el-form-item>
          <el-form-item label="内容类型" prop="contentType">
            <el-select v-model="queryParams.contentType" clearable placeholder="请选择类型"><el-option v-for="item in contentTypeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select>
          </el-form-item>
          <el-form-item label="发布状态" prop="publishStatus">
            <el-select v-model="queryParams.publishStatus" clearable placeholder="请选择状态"><el-option v-for="item in publishStatusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select>
          </el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button></el-form-item>
        </el-form>

        <el-row :gutter="10" class="mb8">
          <el-col :span="1.5"><el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:learningContent:add']">新增</el-button></el-col>
          <right-toolbar :showSearch.sync="showSearch" @queryTable="getContentList" />
        </el-row>

        <el-table v-loading="loading" :data="contentList">
          <el-table-column label="标题" prop="title" min-width="190" :show-overflow-tooltip="true" />
          <el-table-column label="分类" prop="categoryName" width="120" />
          <el-table-column label="类型" width="100"><template slot-scope="scope">{{ formatContentType(scope.row.contentType) }}</template></el-table-column>
          <el-table-column label="版本" prop="versionNo" width="90" />
          <el-table-column label="状态" width="100"><template slot-scope="scope"><el-tag size="small" :type="publishStatusType(scope.row.publishStatus)">{{ formatPublishStatus(scope.row.publishStatus) }}</el-tag></template></el-table-column>
          <el-table-column label="学习人数" prop="learningUserCount" width="100" />
          <el-table-column label="完成率" width="90"><template slot-scope="scope">{{ scope.row.completionRate == null ? '-' : scope.row.completionRate + '%' }}</template></el-table-column>
          <el-table-column label="排序" prop="sortOrder" width="80" />
          <el-table-column label="发布时间" width="160"><template slot-scope="scope">{{ parseTime(scope.row.publishTime) || '-' }}</template></el-table-column>
          <el-table-column label="操作" align="center" width="260" class-name="small-padding fixed-width">
            <template slot-scope="scope">
              <el-button size="mini" type="text" icon="el-icon-edit" @click="handleEdit(scope.row)" v-hasPermi="['dist:learningContent:edit']">编辑</el-button>
              <el-button v-if="scope.row.publishStatus !== 'PUBLISHED'" size="mini" type="text" icon="el-icon-position" @click="handlePublish(scope.row)" v-hasPermi="['dist:learningContent:publish']">发布</el-button>
              <el-button v-if="scope.row.publishStatus === 'PUBLISHED'" size="mini" type="text" icon="el-icon-download" @click="handleOffline(scope.row)" v-hasPermi="['dist:learningContent:publish']">下架</el-button>
              <el-button v-if="scope.row.categoryCode === 'POLICY'" size="mini" type="text" icon="el-icon-copy-document" @click="handleCopyVersion(scope.row)" v-hasPermi="['dist:learningContent:add']">新版本</el-button>
              <el-button v-if="scope.row.publishStatus === 'DRAFT'" size="mini" type="text" icon="el-icon-delete" @click="handleDelete(scope.row)" v-hasPermi="['dist:learningContent:remove']">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getContentList" />
      </el-tab-pane>

      <el-tab-pane label="分类配置" name="category">
        <el-table v-loading="categoryLoading" :data="categories">
          <el-table-column label="分类编码" prop="categoryCode" width="130" />
          <el-table-column label="分类名称" prop="categoryName" width="150" />
          <el-table-column label="简介" prop="summary" min-width="240" :show-overflow-tooltip="true" />
          <el-table-column label="内容数" prop="contentCount" width="100" />
          <el-table-column label="排序" prop="sortOrder" width="80" />
          <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag></template></el-table-column>
          <el-table-column label="操作" align="center" width="100"><template slot-scope="scope"><el-button size="mini" type="text" icon="el-icon-edit" @click="handleCategoryEdit(scope.row)" v-hasPermi="['dist:learningCategory:edit']">编辑</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog :title="contentForm.id ? '编辑学习内容' : '新增学习内容'" :visible.sync="contentOpen" width="860px" append-to-body>
      <el-form ref="contentForm" :model="contentForm" :rules="contentRules" label-width="110px">
        <el-row :gutter="20">
          <el-col :span="12"><el-form-item label="学习分类" prop="categoryCode"><el-select v-model="contentForm.categoryCode" style="width: 100%" placeholder="请选择分类"><el-option v-for="item in categories" :key="item.categoryCode" :label="item.categoryName" :value="item.categoryCode" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="内容类型" prop="contentType"><el-select v-model="contentForm.contentType" style="width: 100%"><el-option v-for="item in contentTypeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="标题" prop="title"><el-input v-model="contentForm.title" maxlength="100" show-word-limit /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="摘要" prop="summary"><el-input v-model="contentForm.summary" type="textarea" :rows="2" maxlength="500" show-word-limit /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="标签"><el-input v-model="contentForm.tag" maxlength="32" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="学习时长" prop="estimatedMinutes"><el-input-number v-model="contentForm.estimatedMinutes" :min="1" :max="999" :precision="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="排序" prop="sortOrder"><el-input-number v-model="contentForm.sortOrder" :min="0" :max="9999" :precision="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="封面"><el-upload :show-file-list="false" accept="image/*" :http-request="request => uploadFile(request, 'cover')"><el-button icon="el-icon-upload">上传封面</el-button></el-upload><el-image v-if="contentCoverPreview" :src="contentCoverPreview" fit="cover" class="cover-preview" /></el-form-item></el-col>
          <el-col v-if="contentForm.contentType === 'RICH_TEXT'" :span="24"><el-form-item label="正文" prop="contentHtml"><editor v-model="contentForm.contentHtml" :min-height="240" /></el-form-item></el-col>
          <el-col v-else :span="24"><el-form-item :label="contentForm.contentType === 'VIDEO' ? '视频文件' : 'PDF 文件'" prop="mediaObjectKey"><el-upload :show-file-list="false" :accept="contentForm.contentType === 'VIDEO' ? 'video/mp4' : 'application/pdf'" :http-request="request => uploadFile(request, contentForm.contentType === 'VIDEO' ? 'video' : 'pdf')"><el-button icon="el-icon-upload">上传文件</el-button></el-upload><span class="uploaded-key">{{ contentForm.mediaObjectKey || '-' }}</span></el-form-item></el-col>
          <template v-if="contentForm.categoryCode === 'POLICY'">
            <el-col :span="8"><el-form-item label="政策编码" prop="policyCode"><el-input v-model="contentForm.policyCode" /></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="版本号" prop="versionNo"><el-input v-model="contentForm.versionNo" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="生效时间" prop="effectiveStartTime"><el-date-picker v-model="contentForm.effectiveStartTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" style="width: 100%" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="失效时间"><el-date-picker v-model="contentForm.effectiveEndTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" clearable style="width: 100%" /></el-form-item></el-col>
          </template>
        </el-row>
      </el-form>
      <div slot="footer" class="dialog-footer"><el-button type="primary" @click="submitContent">确 定</el-button><el-button @click="contentOpen = false">取 消</el-button></div>
    </el-dialog>

    <el-dialog title="编辑学习分类" :visible.sync="categoryOpen" width="560px" append-to-body>
      <el-form ref="categoryForm" :model="categoryForm" :rules="categoryRules" label-width="100px">
        <el-form-item label="分类名称" prop="categoryName"><el-input v-model="categoryForm.categoryName" maxlength="32" show-word-limit /></el-form-item>
        <el-form-item label="简介" prop="summary"><el-input v-model="categoryForm.summary" type="textarea" :rows="3" maxlength="255" show-word-limit /></el-form-item>
        <el-form-item label="底部提示"><el-input v-model="categoryForm.footerTip" type="textarea" :rows="2" maxlength="255" show-word-limit /></el-form-item>
        <el-form-item label="封面"><el-upload :show-file-list="false" accept="image/*" :http-request="request => uploadFile(request, 'category-cover')"><el-button icon="el-icon-upload">上传封面</el-button></el-upload><el-image v-if="categoryCoverPreview" :src="categoryCoverPreview" fit="cover" class="cover-preview" /></el-form-item>
        <el-form-item label="排序" prop="sortOrder"><el-input-number v-model="categoryForm.sortOrder" :min="0" :max="9999" :precision="0" controls-position="right" /></el-form-item>
        <el-form-item label="状态" prop="status"><el-radio-group v-model="categoryForm.status"><el-radio label="0">启用</el-radio><el-radio label="1">停用</el-radio></el-radio-group></el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer"><el-button type="primary" @click="submitCategory">确 定</el-button><el-button @click="categoryOpen = false">取 消</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addLearningContent,
  copyLearningPolicyVersion,
  getLearningContent,
  listLearningCategories,
  listLearningContents,
  offlineLearningContent,
  publishLearningContent,
  removeLearningContent,
  updateLearningCategory,
  updateLearningContent,
  uploadLearningMedia
} from '@/api/dist/learning'

export default {
  name: 'DistLearningCenter',
  data() {
    return {
      activeTab: 'content',
      loading: false,
      categoryLoading: false,
      showSearch: true,
      total: 0,
      contentList: [],
      categories: [],
      contentOpen: false,
      categoryOpen: false,
      contentCoverPreview: '',
      categoryCoverPreview: '',
      queryParams: { pageNum: 1, pageSize: 10, categoryCode: undefined, title: undefined, contentType: undefined, publishStatus: undefined },
      contentForm: {},
      categoryForm: {},
      contentTypeOptions: [{ label: '图文', value: 'RICH_TEXT' }, { label: '视频', value: 'VIDEO' }, { label: 'PDF', value: 'PDF' }],
      publishStatusOptions: [{ label: '草稿', value: 'DRAFT' }, { label: '已发布', value: 'PUBLISHED' }, { label: '已下架', value: 'OFFLINE' }],
      contentRules: {
        categoryCode: [{ required: true, message: '请选择学习分类', trigger: 'change' }],
        contentType: [{ required: true, message: '请选择内容类型', trigger: 'change' }],
        title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
        summary: [{ required: true, message: '请输入摘要', trigger: 'blur' }],
        estimatedMinutes: [{ required: true, message: '请输入学习时长', trigger: 'change' }],
        sortOrder: [{ required: true, message: '请输入排序', trigger: 'change' }]
      },
      categoryRules: {
        categoryName: [{ required: true, message: '请输入分类名称', trigger: 'blur' }],
        summary: [{ required: true, message: '请输入分类简介', trigger: 'blur' }],
        sortOrder: [{ required: true, message: '请输入排序', trigger: 'change' }],
        status: [{ required: true, message: '请选择状态', trigger: 'change' }]
      }
    }
  },
  created() {
    this.getCategories()
    this.getContentList()
  },
  methods: {
    getEmptyContentForm() {
      return { id: undefined, categoryCode: undefined, title: '', summary: '', tag: '', estimatedMinutes: 3, contentType: 'RICH_TEXT', contentHtml: '', coverObjectKey: undefined, mediaBucket: undefined, mediaObjectKey: undefined, mediaAccessPolicy: undefined, sortOrder: 0, effectiveStartTime: undefined, effectiveEndTime: undefined, policyCode: '', versionNo: '' }
    },
    getCategories() {
      this.categoryLoading = true
      listLearningCategories().then(response => { this.categories = response.data || [] }).finally(() => { this.categoryLoading = false })
    },
    getContentList() {
      this.loading = true
      listLearningContents(this.queryParams).then(response => {
        const page = response.data || {}
        this.contentList = page.records || []
        this.total = page.total || 0
      }).finally(() => { this.loading = false })
    },
    handleTabChange(tab) {
      if (tab.name === 'category') this.getCategories()
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getContentList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.pageNum = 1
      this.getContentList()
    },
    handleAdd() {
      this.contentForm = this.getEmptyContentForm()
      this.contentCoverPreview = ''
      this.contentOpen = true
      this.$nextTick(() => this.$refs.contentForm && this.$refs.contentForm.clearValidate())
    },
    handleEdit(row) {
      getLearningContent(row.id).then(response => {
        this.contentForm = Object.assign(this.getEmptyContentForm(), response.data || {})
        this.contentCoverPreview = this.contentForm.coverUrl || ''
        this.contentOpen = true
        this.$nextTick(() => this.$refs.contentForm && this.$refs.contentForm.clearValidate())
      })
    },
    submitContent() {
      this.$refs.contentForm.validate(valid => {
        if (!valid) return
        const request = this.contentForm.id ? updateLearningContent : addLearningContent
        request(this.contentForm).then(() => {
          this.$modal.msgSuccess(this.contentForm.id ? '修改成功' : '新增成功')
          this.contentOpen = false
          this.getContentList()
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm('确认删除学习内容“' + row.title + '”吗？').then(() => removeLearningContent(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.getContentList() }).catch(() => {})
    },
    handlePublish(row) {
      this.$modal.confirm('确认发布学习内容“' + row.title + '”吗？').then(() => publishLearningContent(row.id)).then(() => { this.$modal.msgSuccess('发布成功'); this.getContentList() }).catch(() => {})
    },
    handleOffline(row) {
      this.$modal.confirm('确认下架学习内容“' + row.title + '”吗？').then(() => offlineLearningContent(row.id)).then(() => { this.$modal.msgSuccess('下架成功'); this.getContentList() }).catch(() => {})
    },
    handleCopyVersion(row) {
      this.$modal.confirm('确认基于当前政策复制一个新草稿版本吗？').then(() => copyLearningPolicyVersion(row.id)).then(() => { this.$modal.msgSuccess('新版本草稿已创建'); this.getContentList() }).catch(() => {})
    },
    handleCategoryEdit(row) {
      this.categoryForm = Object.assign({}, row)
      this.categoryCoverPreview = row.coverUrl || ''
      this.categoryOpen = true
      this.$nextTick(() => this.$refs.categoryForm && this.$refs.categoryForm.clearValidate())
    },
    submitCategory() {
      this.$refs.categoryForm.validate(valid => {
        if (!valid) return
        updateLearningCategory(this.categoryForm).then(() => { this.$modal.msgSuccess('分类配置已更新'); this.categoryOpen = false; this.getCategories() })
      })
    },
    uploadFile(request, fileType) {
      const categoryCover = fileType === 'category-cover'
      uploadLearningMedia(request.file, categoryCover ? 'cover' : fileType).then(response => {
        const uploaded = response.data || {}
        if (categoryCover) {
          this.categoryForm.coverObjectKey = uploaded.objectKey
          this.categoryCoverPreview = uploaded.accessUrl || ''
        } else if (fileType === 'cover') {
          this.contentForm.coverObjectKey = uploaded.objectKey
          this.contentCoverPreview = uploaded.accessUrl || ''
        } else {
          this.contentForm.mediaBucket = uploaded.bucket
          this.contentForm.mediaObjectKey = uploaded.objectKey
          this.contentForm.mediaAccessPolicy = uploaded.accessPolicy
        }
        request.onSuccess(uploaded)
        this.$modal.msgSuccess('上传成功')
      }).catch(error => request.onError(error))
    },
    formatContentType(value) {
      const item = this.contentTypeOptions.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    formatPublishStatus(value) {
      const item = this.publishStatusOptions.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    publishStatusType(value) {
      if (value === 'PUBLISHED') return 'success'
      if (value === 'OFFLINE') return 'info'
      return 'warning'
    }
  }
}
</script>

<style scoped>
.cover-preview {
  display: block;
  height: 96px;
  margin-top: 10px;
  width: 160px;
}

.uploaded-key {
  color: #606266;
  margin-left: 12px;
}
</style>

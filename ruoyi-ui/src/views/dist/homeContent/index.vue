<template>
  <div class="app-container">
    <el-card class="fixed-images-card">
      <div slot="header">车主首页固定图片</div>
      <el-row :gutter="16">
        <el-col v-for="slot in fixedImageSlots" :key="slot.key" :xs="12" :sm="8" :md="4">
          <div class="fixed-image-slot">
            <div class="fixed-image-label">{{ slot.label }}</div>
            <el-image v-if="fixedImages[slot.key]" :src="fixedImages[slot.key]" fit="cover" class="fixed-image-preview" :preview-src-list="[fixedImages[slot.key]]" />
            <div v-else class="fixed-image-preview empty-image">未配置</div>
            <el-upload v-hasPermi="['dist:homeContent:edit']" :show-file-list="false" accept="image/*" :http-request="request => uploadFixedImage(request, slot.key)">
              <el-button size="mini" type="primary" :loading="fixedImageUploading === slot.key">上传并保存</el-button>
            </el-upload>
          </div>
        </el-col>
      </el-row>
    </el-card>
    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true">
      <el-form-item label="标题"><el-input v-model="queryParams.title" clearable placeholder="请输入标题" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="类型"><el-select v-model="queryParams.contentType" clearable placeholder="全部"><el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="queryParams.status" clearable placeholder="全部"><el-option label="启用" value="0" /><el-option label="停用" value="1" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8"><el-col :span="1.5"><el-button v-hasPermi="['dist:homeContent:add']" type="primary" icon="el-icon-plus" size="mini" @click="handleAdd">新增内容</el-button></el-col></el-row>
    <el-table v-loading="loading" :data="contentList" border>
      <el-table-column label="封面" width="120" align="center"><template slot-scope="scope"><el-image v-if="scope.row.coverUrl" :src="scope.row.coverUrl" fit="cover" class="cover" :preview-src-list="[scope.row.coverUrl]" /><span v-else>暂无预览</span></template></el-table-column>
      <el-table-column label="标题" prop="title" min-width="180" show-overflow-tooltip />
      <el-table-column label="类型" width="120"><template slot-scope="scope"><el-tag size="small">{{ typeLabel(scope.row.contentType) }}</el-tag></template></el-table-column>
      <el-table-column label="广告媒体/文件" min-width="280" show-overflow-tooltip><template slot-scope="scope"><span v-if="isExternalAd(scope.row)">{{ scope.row.targetUrl }}</span><span v-else>{{ mediaLabel(scope.row) }}<template v-if="scope.row.contentObjectKey"> / {{ scope.row.contentObjectKey }}</template></span></template></el-table-column>
      <el-table-column label="排序" prop="sortOrder" width="80" align="center" />
      <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="150" fixed="right"><template slot-scope="scope"><el-button v-hasPermi="['dist:homeContent:edit']" type="text" size="mini" @click="handleUpdate(scope.row)">编辑</el-button><el-button v-hasPermi="['dist:homeContent:remove']" type="text" size="mini" @click="handleDelete(scope.row)">删除</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    <el-dialog :title="form.id ? '编辑首页内容' : '新增首页内容'" :visible.sync="open" width="720px" append-to-body>
      <el-form ref="contentForm" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="标题" prop="title" required><el-input v-model="form.title" maxlength="64" show-word-limit /></el-form-item>
        <el-form-item label="内容类型" prop="contentType" required><el-select v-model="form.contentType" style="width:100%" @change="handleContentTypeChange"><el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item v-if="form.contentType === 'ad'" label="广告媒体" prop="mediaType" required><el-radio-group v-model="form.mediaType" @change="handleMediaTypeChange"><el-radio label="image">图片广告</el-radio><el-radio label="video">视频广告</el-radio><el-radio label="link">外部广告</el-radio></el-radio-group></el-form-item>
        <el-form-item label="封面" prop="coverObjectKey" required><el-upload :show-file-list="false" accept="image/*" :http-request="request => uploadFile(request, 'cover')"><el-button size="small" icon="el-icon-upload">上传封面</el-button></el-upload><div v-if="form.coverObjectKey" class="object-key">{{ form.coverObjectKey }}</div><el-image v-if="form.coverUrl" :src="form.coverUrl" fit="cover" class="form-cover" /></el-form-item>
        <el-form-item v-if="form.contentType === 'ad' && form.mediaType === 'link'" label="跳转地址" prop="targetUrl" required><el-input v-model="form.targetUrl" placeholder="HTTPS 外链或 /pages/ 小程序页面地址" /></el-form-item>
        <el-form-item v-if="requiresVideo" label="视频文件" prop="contentObjectKey" required><el-upload :show-file-list="false" accept="video/mp4" :http-request="request => uploadFile(request, 'video')"><el-button size="small" icon="el-icon-upload">上传 MP4</el-button></el-upload><div v-if="form.contentObjectKey" class="object-key">{{ form.contentObjectKey }}</div><el-link v-if="form.contentUrl" :href="form.contentUrl" target="_blank" class="preview-link">预览已上传视频</el-link></el-form-item>
        <el-form-item v-if="form.contentType === 'manual'" label="手册文件" prop="contentObjectKey" required><el-upload :show-file-list="false" accept="application/pdf" :http-request="request => uploadFile(request, 'manual')"><el-button size="small" icon="el-icon-upload">上传 PDF</el-button></el-upload><div v-if="form.contentObjectKey" class="object-key">{{ form.contentObjectKey }}</div><el-link v-if="form.contentUrl" :href="form.contentUrl" target="_blank" class="preview-link">预览已上传文件</el-link></el-form-item>
        <el-form-item label="排序" prop="sortOrder" required><el-input-number v-model="form.sortOrder" :min="0" :max="9999" controls-position="right" /></el-form-item>
        <el-form-item label="状态" prop="status" required><el-radio-group v-model="form.status"><el-radio label="0">启用</el-radio><el-radio label="1">停用</el-radio></el-radio-group></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="open = false">取消</el-button><el-button type="primary" @click="submitForm">确定</el-button></div>
    </el-dialog>
  </div>
</template>
<script>
import { addHomeContent, getHomeContent, getHomeFixedImages, listHomeContent, removeHomeContent, updateHomeContent, updateHomeFixedImage, uploadHomeContentMedia } from '@/api/dist/homeContent'

export default {
  name: 'DistHomeContent',
  data() {
    const externalAd = (rule, value, callback) => {
      if (!(this.form.contentType === 'ad' && this.form.mediaType === 'link')) return callback()
      if (!value) return callback(new Error('请输入外部广告跳转地址'))
      if (/^https:\/\//i.test(value) || value.startsWith('/pages/')) return callback()
      return callback(new Error('外部广告地址仅支持 HTTPS 外链或 /pages/ 页面'))
    }
    const media = (rule, value, callback) => {
      return this.requiresContentFile && !value
        ? callback(new Error('请上传内容文件'))
        : callback()
    }
    return {
      loading: false,
      open: false,
      total: 0,
      contentList: [],
      fixedImages: {},
      fixedImageUploading: '',
      fixedImageSlots: [
        { key: 'homePolicy', label: '政策入口' },
        { key: 'homeZero', label: '零首付入口' },
        { key: 'homeDistributor', label: '分销商入口' },
        { key: 'homeDealer', label: '经销商入口' },
        { key: 'homePreManual', label: '售前手册入口' },
        { key: 'homeAfterManual', label: '售后手册入口' }
      ],
      typeOptions: [
        { label: '广告', value: 'ad' },
        { label: '学习视频', value: 'video' },
        { label: '使用手册', value: 'manual' }
      ],
      queryParams: { pageNum: 1, pageSize: 10, title: undefined, contentType: undefined, status: undefined },
      form: {},
      rules: {
        title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
        contentType: [{ required: true, message: '请选择内容类型', trigger: 'change' }],
        coverObjectKey: [{ required: true, message: '请上传封面', trigger: 'change' }],
        targetUrl: [{ validator: externalAd, trigger: 'blur' }],
        contentObjectKey: [{ validator: media, trigger: 'change' }],
        sortOrder: [{ required: true, message: '请输入排序', trigger: 'blur' }],
        status: [{ required: true, message: '请选择状态', trigger: 'change' }]
      }
    }
  },
  created() { this.getList(); this.loadFixedImages() },
  methods: {
    loadFixedImages() {
      getHomeFixedImages().then(res => { this.fixedImages = res.data || {} })
    },
    async uploadFixedImage(request, slot) {
      this.fixedImageUploading = slot
      try {
        const res = await uploadHomeContentMedia(request.file, 'cover')
        const uploaded = res.data || {}
        if (!uploaded.objectKey) throw new Error('上传响应缺少文件标识')
        await updateHomeFixedImage(slot, uploaded.objectKey)
        this.fixedImages = { ...this.fixedImages, [slot]: uploaded.accessUrl || '' }
        this.$modal.msgSuccess('首页图片已保存')
      } catch (error) {
        this.$modal.msgError('首页图片保存失败')
      } finally {
        this.fixedImageUploading = ''
      }
    },
    getList() {
      this.loading = true
      listHomeContent(this.queryParams).then(res => {
        const page = res.data || {}
        this.contentList = page.records || []
        this.total = page.total || 0
      }).finally(() => { this.loading = false })
    },
    reset() {
      this.form = { id: undefined, title: '', contentType: 'ad', mediaType: 'image', coverObjectKey: '', contentObjectKey: '', coverUrl: '', contentUrl: '', targetUrl: '', sortOrder: 0, status: '0' }
      this.resetForm('contentForm')
    },
    handleContentTypeChange(type) {
      this.form.mediaType = type === 'ad' ? 'image' : type === 'video' ? 'video' : 'pdf'
      this.form.targetUrl = ''
      this.form.contentObjectKey = ''
      this.form.contentUrl = ''
    },
    handleMediaTypeChange() {
      this.form.targetUrl = ''
      if (this.form.mediaType !== 'video') {
        this.form.contentObjectKey = ''
        this.form.contentUrl = ''
      }
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.resetForm('queryForm'); this.handleQuery() },
    handleAdd() { this.reset(); this.open = true },
    handleUpdate(row) {
      this.reset()
      getHomeContent(row.id).then(res => {
        const content = res.data || {}
        const contentType = content.contentType === 'external_ad' ? 'ad' : content.contentType
        const mediaType = contentType === 'ad'
          ? (content.mediaType === 'external_ad' || content.mediaType === 'link' || content.targetUrl ? 'link' : content.mediaType || 'image')
          : contentType === 'video' ? 'video' : 'pdf'
        this.form = { ...content, contentType, mediaType }
        this.open = true
      })
    },
    uploadFile(request, type) {
      uploadHomeContentMedia(request.file, type).then(res => {
        const uploaded = res.data || {}
        if (!uploaded.objectKey) throw new Error('上传响应缺少文件标识')
        if (type === 'cover') {
          this.form.coverObjectKey = uploaded.objectKey
          this.form.coverUrl = uploaded.accessUrl || ''
        } else {
          this.form.contentObjectKey = uploaded.objectKey
          this.form.contentUrl = uploaded.accessUrl || ''
        }
        this.$modal.msgSuccess('文件上传成功')
      }).catch(() => this.$modal.msgError('文件上传失败'))
    },
    submitForm() {
      this.$refs.contentForm.validate(valid => {
        if (valid) (this.form.id ? updateHomeContent : addHomeContent)(this.form).then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm(`确认删除“${row.title}”吗？`).then(() => removeHomeContent(row.id)).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    isExternalAd(row) { return (row.contentType === 'ad' || row.contentType === 'external_ad') && (row.mediaType === 'link' || row.targetUrl) },
    typeLabel(value) {
      if (value === 'external_ad' || value === 'ad') return '广告'
      const option = this.typeOptions.find(item => item.value === value)
      return option ? option.label : value
    },
    mediaLabel(row) {
      if (this.isExternalAd(row)) return '外部广告'
      if (row.contentType === 'ad') return row.mediaType === 'video' ? '视频广告' : '图片广告'
      return row.mediaType === 'pdf' ? 'PDF' : '视频'
    }
  },
  computed: {
    requiresVideo() { return this.form.contentType === 'video' || (this.form.contentType === 'ad' && this.form.mediaType === 'video') },
    requiresContentFile() { return this.requiresVideo || this.form.contentType === 'manual' }
  }
}
</script>
<style scoped>
.fixed-images-card { margin-bottom: 20px; }
.fixed-image-slot { text-align: center; padding-bottom: 12px; }
.fixed-image-label { margin-bottom: 8px; }
.fixed-image-preview { display: block; width: 100%; height: 90px; margin-bottom: 8px; }
.empty-image { line-height: 90px; background: #f5f7fa; color: #909399; }
.cover { width: 80px; height: 48px; border-radius: 4px; }
.form-cover { display: block; width: 220px; height: 120px; margin-top: 8px; }
.object-key { margin-top: 8px; color: #606266; font-size: 12px; word-break: break-all; }
.preview-link { display: block; margin-top: 8px; }
</style>

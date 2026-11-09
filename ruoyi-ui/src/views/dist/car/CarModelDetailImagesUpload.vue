<template>
  <div class="car-model-detail-upload">
    <div class="detail-image-list">
      <div v-for="(item, index) in previewItems" :key="item.objectKey" class="detail-image-card">
        <el-image
          class="detail-image-thumb"
          :src="item.url"
          fit="cover"
          :preview-src-list="previewUrls"
          :initial-index="index"
        >
          <div slot="placeholder" class="detail-image-loading">加载中...</div>
          <div slot="error" class="detail-image-loading">加载失败</div>
        </el-image>
        <i class="el-icon-remove detail-image-remove" @click="removeImage(index)" />
      </div>
      <el-upload
        v-if="value.length < max"
        ref="upload"
        class="detail-image-uploader"
        action="#"
        :auto-upload="false"
        :show-file-list="false"
        :limit="1"
        accept=".jpg,.jpeg,.png,.webp"
        :on-change="handleFileChange"
        :on-exceed="handleExceed"
      >
        <div class="detail-image-add">
          <i class="el-icon-plus" />
          <span>{{ value.length }}/{{ max }}</span>
        </div>
      </el-upload>
    </div>
    <div class="el-upload__tip">{{ label }}支持 JPG、PNG、WEBP，单张不超过 5MB，最多 {{ max }} 张；按上传顺序在 App 车辆详情页轮播展示。</div>
  </div>
</template>

<script>
import { presignCarModelCover, uploadCarModelDetailImage } from '@/api/dist/car'

const MAX_FILE_SIZE = 5 * 1024 * 1024
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp']

export default {
  name: 'CarModelDetailImagesUpload',
  props: {
    label: {
      type: String,
      default: '详情图'
    },
    // 对象键数组，按上传顺序在 App 详情页轮播
    value: {
      type: Array,
      default: () => []
    },
    max: {
      type: Number,
      default: 5
    }
  },
  data() {
    return {
      // objectKey -> 签名预览地址
      urlCache: {},
      uploading: false
    }
  },
  computed: {
    previewItems() {
      return this.value.map(objectKey => ({
        objectKey,
        url: this.urlCache[objectKey] || ''
      }))
    },
    previewUrls() {
      return this.previewItems.map(item => item.url).filter(Boolean)
    }
  },
  watch: {
    value: {
      immediate: true,
      handler(objectKeys) {
        this.resolvePreviewUrls(objectKeys || [])
      }
    }
  },
  methods: {
    // 只对缺失缓存的键请求签名地址，避免列表刷新时重复请求
    async resolvePreviewUrls(objectKeys) {
      const pending = objectKeys.filter(objectKey => !this.urlCache[objectKey])
      await Promise.all(pending.map(async objectKey => {
        try {
          const response = await presignCarModelCover(objectKey)
          this.$set(this.urlCache, objectKey, response.data || '')
        } catch (error) {
          this.$set(this.urlCache, objectKey, '')
        }
      }))
    },
    handleFileChange(uploadFile) {
      const file = uploadFile && uploadFile.raw
      if (!file) return
      this.$refs.upload.clearFiles()
      if (this.uploading) return
      if (!ALLOWED_TYPES.includes(file.type)) {
        this.$modal.msgError(this.label + '仅支持 JPG、PNG、WEBP 格式')
        return
      }
      if (file.size > MAX_FILE_SIZE) {
        this.$modal.msgError(this.label + '大小不能超过 5MB')
        return
      }
      this.uploadImage(file)
    },
    async uploadImage(file) {
      this.uploading = true
      try {
        const formData = new FormData()
        formData.append('file', file, file.name)
        const response = await uploadCarModelDetailImage(formData)
        const objectKey = response.data && response.data.objectKey
        if (!objectKey) throw new Error('对象存储未返回图片路径')
        if (this.value.length >= this.max) {
          this.$modal.msgError(this.label + '最多 ' + this.max + ' 张')
          return
        }
        this.$emit('input', [...this.value, objectKey])
      } catch (error) {
        this.$modal.msgError(error.message || '详情图上传失败，请重试')
      } finally {
        this.uploading = false
      }
    },
    removeImage(index) {
      if (this.uploading) return
      const next = this.value.slice()
      next.splice(index, 1)
      this.$emit('input', next)
    },
    handleExceed() {
      this.$modal.msgError('请先等待当前图片上传完成')
    }
  }
}
</script>

<style scoped>
.detail-image-list { display: flex; flex-wrap: wrap; gap: 10px; }
.detail-image-card { position: relative; width: 120px; height: 90px; border-radius: 6px; overflow: hidden; border: 1px solid #dcdfe6; background: #eef4fb; }
.detail-image-thumb { width: 100%; height: 100%; display: block; }
.detail-image-loading { display: flex; align-items: center; justify-content: center; width: 100%; height: 100%; color: #909399; font-size: 12px; }
.detail-image-remove { position: absolute; top: 4px; right: 4px; width: 20px; height: 20px; line-height: 20px; text-align: center; border-radius: 50%; background: rgba(0, 0, 0, 0.55); color: #fff; cursor: pointer; font-size: 14px; }
.detail-image-uploader >>> .el-upload { width: 120px; height: 90px; }
.detail-image-add { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; width: 120px; height: 90px; border: 1px dashed #c0c4cc; border-radius: 6px; color: #8c939d; background: #fafbfc; }
.detail-image-add i { font-size: 22px; }
.detail-image-add span { font-size: 12px; }
.el-upload__tip { color: #909399; line-height: 20px; margin-top: 8px; }
</style>

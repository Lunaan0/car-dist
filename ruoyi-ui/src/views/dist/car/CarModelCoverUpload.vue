<template>
  <div class="car-model-cover-upload">
    <div class="cover-preview" :class="{ empty: !previewUrl }">
      <img v-if="previewUrl" :src="previewUrl" :alt="label">
      <span v-else>尚未设置图片</span>
    </div>
    <div class="cover-actions">
      <el-upload
        ref="upload"
        action="#"
        :auto-upload="false"
        :show-file-list="false"
        :limit="1"
        accept=".jpg,.jpeg,.png,.webp"
        :on-change="handleFileChange"
        :on-exceed="handleExceed"
      >
        <el-button size="small" type="primary">选择图片并裁剪</el-button>
      </el-upload>
      <el-button v-if="value && originalPath" size="small" @click="recropOriginal">重新调整裁剪</el-button>
      <el-button v-if="value" size="small" type="danger" plain @click="removeImage">移除</el-button>
    </div>
    <div class="el-upload__tip">{{ label }}支持 JPG、PNG、WEBP，单张不超过 5MB；请在 16:9 框内保留车辆主体。</div>
    <div v-if="value && !originalPath" class="el-upload__tip legacy-tip">历史图片没有可重裁的原图；重新选择原文件后即可保存裁剪图。</div>

    <el-dialog
      :visible.sync="cropDialogVisible"
      :title="label + '裁剪预览'"
      width="860px"
      append-to-body
      :close-on-click-modal="false"
      :before-close="beforeCropClose"
      @opened="refreshCropper"
      @closed="clearCropState"
    >
      <el-row :gutter="18">
        <el-col :span="16">
          <div class="cropper-stage">
            <vue-cropper
              v-if="cropperVisible"
              ref="cropper"
              class="car-cropper"
              :img="cropImage"
              :mode="'cover'"
              :info="false"
              :auto-crop="true"
              :auto-crop-width="500"
              :auto-crop-height="281"
              :fixed="true"
              :fixed-number="[16, 9]"
              :fixed-box="true"
              :can-move="true"
              :can-move-box="false"
              :center-box="true"
              :enlarge="2.56"
              :output-type="'jpeg'"
              :output-size="1"
              :high="false"
              @realTime="handleRealTime"
            />
          </div>
          <div class="crop-controls">
            <span>拖动图片调整位置</span>
            <el-button-group>
              <el-button size="mini" icon="el-icon-minus" :disabled="uploading" @click="changeScale(-1)">缩小</el-button>
              <el-button size="mini" icon="el-icon-plus" :disabled="uploading" @click="changeScale(1)">放大</el-button>
              <el-button size="mini" icon="el-icon-refresh" :disabled="uploading" @click="resetCrop">重置</el-button>
            </el-button-group>
          </div>
        </el-col>
        <el-col :span="8">
          <div class="preview-title">App 展示效果</div>
          <div class="crop-preview-frame">
            <div v-if="livePreview.url" class="crop-preview-content" :style="previewContentStyle">
              <div :style="livePreview.div">
                <img :src="livePreview.url" :style="livePreview.img">
              </div>
            </div>
            <span v-else>预览生成中</span>
          </div>
          <div class="preview-caption">列表和详情页共用此 16:9 图片</div>
        </el-col>
      </el-row>
      <span slot="footer" class="dialog-footer">
        <el-button :disabled="uploading" @click="cropDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" :disabled="!livePreview.url || uploading" @click="confirmCrop">确认并保存图片</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { VueCropper } from 'vue-cropper'
import {
  getCarModelOriginalPreview,
  presignCarModelCover,
  uploadCarModelCover,
  uploadCarModelCoverPair
} from '@/api/dist/car'

const MAX_FILE_SIZE = 5 * 1024 * 1024
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp']
const OUTPUT_WIDTH = 1280
const OUTPUT_HEIGHT = 720

export default {
  name: 'CarModelCoverUpload',
  components: { VueCropper },
  props: {
    label: {
      type: String,
      default: '封面图'
    },
    value: {
      type: String,
      default: ''
    },
    originalPath: {
      type: String,
      default: ''
    }
  },
  data() {
    return {
      previewUrl: '',
      cropDialogVisible: false,
      cropperVisible: false,
      cropImage: '',
      cropObjectUrl: '',
      originalFile: null,
      livePreview: {},
      uploading: false,
      previewRequestId: 0
    }
  },
  computed: {
    previewContentStyle() {
      if (!this.livePreview.w || !this.livePreview.h) return {}
      const scale = Math.min(340 / this.livePreview.w, 190 / this.livePreview.h)
      return {
        position: 'absolute',
        left: '50%',
        top: '50%',
        width: this.livePreview.w + 'px',
        height: this.livePreview.h + 'px',
        transform: `translate(-50%, -50%) scale(${scale})`,
        transformOrigin: 'center'
      }
    }
  },
  watch: {
    value: {
      immediate: true,
      handler(imagePath) {
        this.resolvePreviewUrl(imagePath)
      }
    }
  },
  methods: {
    async resolvePreviewUrl(imagePath) {
      const requestId = ++this.previewRequestId
      if (!imagePath) {
        this.previewUrl = ''
        return
      }
      if (!imagePath.startsWith('car-model/cover/')) {
        this.previewUrl = imagePath
        return
      }
      try {
        const response = await presignCarModelCover(imagePath)
        if (requestId === this.previewRequestId) this.previewUrl = response.data || ''
      } catch (error) {
        if (requestId === this.previewRequestId) this.previewUrl = ''
      }
    },
    handleFileChange(uploadFile) {
      const file = uploadFile && uploadFile.raw
      if (!file) return
      this.$refs.upload.clearFiles()
      if (!ALLOWED_TYPES.includes(file.type)) {
        this.$modal.msgError(this.label + '仅支持 JPG、PNG、WEBP 格式')
        return
      }
      if (file.size > MAX_FILE_SIZE) {
        this.$modal.msgError(this.label + '大小不能超过 5MB')
        return
      }
      const reader = new FileReader()
      reader.onload = () => {
        this.originalFile = file
        this.openCropDialog(reader.result)
      }
      reader.onerror = () => this.$modal.msgError('读取图片失败，请重新选择')
      reader.readAsDataURL(file)
    },
    async recropOriginal() {
      if (!this.originalPath) return
      try {
        const originalBlob = await getCarModelOriginalPreview(this.originalPath)
        this.cropObjectUrl = URL.createObjectURL(originalBlob)
        this.originalFile = null
        this.openCropDialog(this.cropObjectUrl)
      } catch (error) {
        if (!error.__alreadyNotified) this.$modal.msgError(error.message || '读取原图失败，请重新上传原图')
      }
    },
    openCropDialog(image) {
      this.cropImage = image
      this.livePreview = {}
      this.cropDialogVisible = true
      this.cropperVisible = true
    },
    refreshCropper() {
      this.$nextTick(() => {
        if (this.$refs.cropper) this.$refs.cropper.refresh()
      })
    },
    handleRealTime(preview) {
      this.livePreview = preview
    },
    changeScale(amount) {
      if (this.$refs.cropper) this.$refs.cropper.changeScale(amount)
    },
    resetCrop() {
      if (this.$refs.cropper) this.$refs.cropper.refresh()
    },
    beforeCropClose(done) {
      if (!this.uploading) done()
    },
    clearCropState() {
      this.cropperVisible = false
      this.cropImage = ''
      this.originalFile = null
      this.livePreview = {}
      if (this.cropObjectUrl) URL.revokeObjectURL(this.cropObjectUrl)
      this.cropObjectUrl = ''
    },
    async confirmCrop() {
      if (this.uploading || !this.$refs.cropper) return
      this.uploading = true
      try {
        const croppedBlob = await new Promise((resolve, reject) => {
          this.$refs.cropper.getCropBlob(blob => blob ? resolve(blob) : reject(new Error('裁剪结果生成失败')))
        })
        const coverBlob = await this.createCoverBlob(croppedBlob)
        if (!coverBlob) return

        const formData = new FormData()
        formData.append('cover', coverBlob, 'car-cover.jpg')
        let imagePath
        let originalImagePath = this.originalPath
        if (this.originalFile) {
          formData.append('original', this.originalFile, this.originalFile.name)
          const response = await uploadCarModelCoverPair(formData)
          imagePath = response.data && response.data.imagePath
          originalImagePath = response.data && response.data.originalImagePath
          if (!imagePath || !originalImagePath) throw new Error('对象存储未返回完整图片路径')
        } else {
          formData.append('file', coverBlob, 'car-cover.jpg')
          const response = await uploadCarModelCover(formData)
          imagePath = response.data && response.data.objectKey
          if (!imagePath) throw new Error('对象存储未返回裁剪图路径')
        }

        this.$emit('input', imagePath)
        this.$emit('update:originalPath', originalImagePath || '')
        this.$modal.msgSuccess('图片裁剪并上传成功')
        this.cropDialogVisible = false
      } catch (error) {
        if (!error.__alreadyNotified) this.$modal.msgError(error.message || '图片裁剪或上传失败，请重试')
      } finally {
        this.uploading = false
      }
    },
    async createCoverBlob(croppedBlob) {
      const objectUrl = URL.createObjectURL(croppedBlob)
      try {
        const image = await this.loadImage(objectUrl)
        const cropper = this.$refs.cropper
        const sourceCropWidth = Math.floor(cropper.cropW / cropper.scale)
        const sourceCropHeight = Math.floor(cropper.cropH / cropper.scale)
        if (sourceCropWidth < OUTPUT_WIDTH || sourceCropHeight < OUTPUT_HEIGHT) {
          try {
            await this.$confirm(
              `当前裁剪区域约为 ${sourceCropWidth}×${sourceCropHeight}，小于推荐的 1280×720，放大后可能不够清晰。仍要继续吗？`,
              '图片清晰度提示',
              { type: 'warning', confirmButtonText: '继续使用', cancelButtonText: '返回调整' }
            )
          } catch (error) {
            return null
          }
        }
        const canvas = document.createElement('canvas')
        canvas.width = OUTPUT_WIDTH
        canvas.height = OUTPUT_HEIGHT
        const context = canvas.getContext('2d')
        if (!context) throw new Error('浏览器无法处理图片，请更换浏览器后重试')
        context.fillStyle = '#ffffff'
        context.fillRect(0, 0, OUTPUT_WIDTH, OUTPUT_HEIGHT)
        context.drawImage(image, 0, 0, OUTPUT_WIDTH, OUTPUT_HEIGHT)
        const coverBlob = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.85))
        if (!coverBlob) throw new Error('生成 JPEG 裁剪图失败')
        return coverBlob
      } finally {
        URL.revokeObjectURL(objectUrl)
      }
    },
    loadImage(src) {
      return new Promise((resolve, reject) => {
        const image = new Image()
        image.onload = () => resolve(image)
        image.onerror = () => reject(new Error('无法读取裁剪区域'))
        image.src = src
      })
    },
    handleExceed() {
      this.$modal.msgError('请先完成当前图片裁剪')
    },
    removeImage() {
      this.$emit('input', '')
      this.$emit('update:originalPath', '')
    }
  }
}
</script>

<style scoped>
.car-model-cover-upload { min-width: 280px; }
.cover-preview { width: 320px; height: 180px; overflow: hidden; border-radius: 8px; background: #eef4fb; border: 1px solid #dcdfe6; }
.cover-preview img { display: block; width: 100%; height: 100%; object-fit: cover; }
.cover-preview.empty { display: flex; align-items: center; justify-content: center; color: #909399; font-size: 13px; }
.cover-actions { display: flex; align-items: center; gap: 8px; margin-top: 10px; }
.el-upload__tip { color: #909399; line-height: 20px; }
.legacy-tip { color: #c28a18; }
.cropper-stage { height: 420px; background: #f2f4f7; border-radius: 6px; overflow: hidden; }
.car-cropper { width: 100%; height: 100%; }
.crop-controls { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-top: 12px; color: #606266; font-size: 13px; }
.preview-title { margin: 3px 0 10px; color: #303133; font-size: 14px; font-weight: 600; }
.crop-preview-frame { position: relative; width: 100%; aspect-ratio: 16 / 9; overflow: hidden; border-radius: 6px; background: #eef4fb; display: flex; align-items: center; justify-content: center; color: #909399; font-size: 12px; }
.crop-preview-content { pointer-events: none; }
.crop-preview-content > div { position: relative; overflow: hidden; width: 100%; height: 100%; }
.crop-preview-content img { position: absolute; top: 0; left: 0; }
.preview-caption { margin-top: 10px; color: #909399; font-size: 12px; line-height: 18px; }
@media (max-width: 768px) {
  .cover-preview { width: min(100%, 320px); }
  .cover-actions { flex-wrap: wrap; }
  .crop-controls { align-items: flex-start; flex-direction: column; }
}
</style>

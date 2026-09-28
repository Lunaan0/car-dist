<template>
  <div class="car-model-cover-upload">
    <el-upload
      ref="upload"
      :action="'#'"
      :auto-upload="true"
      :before-upload="beforeUpload"
      :file-list="fileList"
      :http-request="uploadCover"
      :limit="1"
      :on-exceed="handleExceed"
      :on-preview="handlePreview"
      :on-remove="handleRemove"
      list-type="picture-card"
    >
      <i class="el-icon-plus" />
    </el-upload>
    <div class="el-upload__tip">{{ label }}仅支持 JPG、PNG、WEBP 格式，大小不超过 5MB</div>

    <el-dialog :visible.sync="previewOpen" append-to-body :title="label + '预览'" width="800px">
      <img :src="previewUrl" class="preview-image">
    </el-dialog>
  </div>
</template>

<script>
import { presignCarModelCover, uploadCarModelCover } from '@/api/dist/car'

const MAX_FILE_SIZE = 5 * 1024 * 1024
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp']

export default {
  name: 'CarModelCoverUpload',
  props: {
    label: {
      type: String,
      default: '封面图'
    },
    value: {
      type: String,
      default: ''
    }
  },
  data() {
    return {
      fileList: [],
      previewOpen: false,
      previewUrl: ''
    }
  },
  watch: {
    value: {
      immediate: true,
      handler(objectKey) {
        this.resolvePreviewUrl(objectKey)
      }
    }
  },
  methods: {
    beforeUpload(file) {
      if (!ALLOWED_TYPES.includes(file.type)) {
        this.$modal.msgError(this.label + '仅支持 JPG、PNG、WEBP 格式')
        return false
      }
      if (file.size > MAX_FILE_SIZE) {
        this.$modal.msgError(this.label + '大小不能超过 5MB')
        return false
      }
      return true
    },
    uploadCover(options) {
      const formData = new FormData()
      formData.append('file', options.file)
      uploadCarModelCover(formData).then(response => {
        const objectKey = response.data && response.data.objectKey
        if (!objectKey) {
          throw new Error('对象存储未返回图片对象键')
        }
        this.$emit('input', objectKey)
        options.onSuccess(response)
      }).catch(error => {
        options.onError(error)
        this.$modal.msgError(error.message || this.label + '上传失败，请重试')
      })
    },
    handleRemove() {
      this.$emit('input', '')
    },
    handleExceed() {
      this.$modal.msgError('每项只能上传一张' + this.label)
    },
    handlePreview(file) {
      this.previewUrl = file.url
      this.previewOpen = true
    },
    resolvePreviewUrl(imagePath) {
      if (!imagePath) {
        this.fileList = []
        return
      }
      // 兼容旧的 car-model/yyyy/... 对象键和新的 car-model/cover/yyyy/... 对象键；
      // 仅车型照片目录内的对象键通过受限签名接口读取。
      if (!imagePath.startsWith('car-model/')) {
        this.fileList = [{ name: this.label, url: imagePath }]
        return
      }
      presignCarModelCover(imagePath).then(response => {
        this.fileList = response.data ? [{ name: this.label, url: response.data }] : []
      }).catch(() => {
        this.fileList = []
      })
    }
  }
}
</script>

<style scoped>
.el-upload__tip {
  color: #909399;
  line-height: 20px;
}

.preview-image {
  display: block;
  max-width: 100%;
  margin: 0 auto;
}
</style>

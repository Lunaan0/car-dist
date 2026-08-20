<template>
  <div>
    <el-table v-if="materials.length" :data="materials" size="small" border class="delivery-material-table">
      <el-table-column label="类型" width="110"><template slot-scope="scope"><i :class="fileIcon(scope.row)" class="material-icon" />{{ typeText(scope.row.materialType) }}</template></el-table-column>
      <el-table-column label="资料名称" min-width="120"><template slot-scope="scope"><span class="wrapping-text">{{ scope.row.materialName || typeText(scope.row.materialType) }}</span></template></el-table-column>
      <el-table-column label="原始文件名" min-width="170"><template slot-scope="scope"><el-tooltip :content="scope.row.fileName || '-'" placement="top"><span class="file-name">{{ scope.row.fileName || '-' }}</span></el-tooltip></template></el-table-column>
      <el-table-column label="大小" width="90"><template slot-scope="scope">{{ sizeText(scope.row.fileSize) }}</template></el-table-column>
      <el-table-column label="操作" width="112" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" @click="$emit('preview', scope.row)">查看</el-button><el-button type="text" size="mini" icon="el-icon-download" @click="$emit('download', scope.row)">下载</el-button></template></el-table-column>
    </el-table>
    <el-empty v-else :image-size="56" description="本轮未上传交车附件" />
  </div>
</template>

<script>
export default {
  name: 'DeliveryMaterialTable',
  props: { materials: { type: Array, default: () => [] } },
  methods: {
    typeText(type) { return ({ PHOTO: '提车照片', VIDEO: '提车视频', CONFIRMATION: '交车确认书', CUSTOM: '自定义资料' })[type] || type || '-' },
    fileIcon(row) {
      if (row.materialType === 'VIDEO') return 'el-icon-video-camera'
      if (row.materialType === 'PHOTO' || String(row.contentType || '').startsWith('image/')) return 'el-icon-picture-outline'
      return 'el-icon-document'
    },
    sizeText(size) {
      const bytes = Number(size)
      if (!Number.isFinite(bytes) || bytes < 0) return '-'
      if (bytes < 1024) return `${bytes} B`
      if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
      return `${(bytes / 1024 / 1024).toFixed(1)} MB`
    }
  }
}
</script>

<style scoped>
.material-icon { margin-right: 6px; color: #409eff; }
.wrapping-text { white-space: normal; overflow-wrap: anywhere; line-height: 20px; }
.file-name { display: block; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>

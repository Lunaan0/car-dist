<template>
  <div class="app-container vehicle-archive-page">
    <el-alert
      title="一车一档：集中查看订单、合同、金融审批、牌证、保险和交车资料。购车发票仅在全款付清，或贷款首付已付且银行放款后由金融部上传。"
      type="info"
      :closable="false"
      show-icon
      class="archive-alert"
    />

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch" label-width="84px">
      <el-form-item label="订单编号" prop="orderNo">
        <el-input v-model="queryParams.orderNo" placeholder="请输入订单编号" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="客户姓名" prop="customerName">
        <el-input v-model="queryParams.customerName" placeholder="请输入客户姓名" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="客户手机" prop="customerPhone">
        <el-input v-model="queryParams.customerPhone" placeholder="请输入客户手机号" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="rows" empty-text="暂无可查看的车辆档案">
      <el-table-column label="订单编号" prop="orderNo" min-width="176" show-overflow-tooltip />
      <el-table-column label="客户" min-width="150">
        <template slot-scope="scope">
          <div>{{ scope.row.customerName || '-' }}</div>
          <small class="muted-text">{{ scope.row.customerPhone || '-' }}</small>
        </template>
      </el-table-column>
      <el-table-column label="车辆" min-width="190" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ vehicleName(scope.row) }}</div>
          <small class="muted-text">VIN：{{ scope.row.vin || '待分配' }}</small>
        </template>
      </el-table-column>
      <el-table-column label="付款方式" width="100" align="center">
        <template slot-scope="scope">{{ paymentTypeText(scope.row.paymentType) }}</template>
      </el-table-column>
      <el-table-column label="档案完整度" width="180">
        <template slot-scope="scope">
          <el-progress
            :percentage="archivePercentage(scope.row)"
            :status="archivePercentage(scope.row) === 100 ? 'success' : undefined"
          />
          <small class="muted-text">{{ archivedCount(scope.row) }}/{{ scope.row.totalCategoryCount || categoryCatalog.length }} 类已有资料</small>
        </template>
      </el-table-column>
      <el-table-column label="订单状态" width="120" align="center">
        <template slot-scope="scope">
          <el-tag size="small" effect="plain">{{ orderStatusText(scope.row) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" prop="createTime" width="160">
        <template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="center" fixed="right">
        <template slot-scope="scope">
          <el-button
            type="text"
            size="mini"
            icon="el-icon-folder-opened"
            @click="openArchive(scope.row)"
            v-hasPermi="['dist:vehicle-archive:query']"
          >查看档案</el-button>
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

    <el-drawer
      title="车辆电子档案"
      :visible.sync="drawerOpen"
      size="88%"
      append-to-body
      destroy-on-close
      custom-class="vehicle-archive-drawer"
    >
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="archiveOrder.id">
          <div class="archive-heading">
            <div>
              <h3>{{ vehicleName(archiveOrder) }}</h3>
              <p>订单 {{ archiveOrder.orderNo || '-' }} · VIN {{ archiveOrder.vin || '待分配' }}</p>
            </div>
            <div class="archive-progress">
              <el-progress type="circle" :width="84" :percentage="detailPercentage" />
              <span>{{ availableCategoryCount }}/{{ categoryCatalog.length }} 类</span>
            </div>
          </div>

          <el-descriptions :column="4" border size="small" class="order-summary">
            <el-descriptions-item label="客户姓名">{{ archiveOrder.customerName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="客户手机">{{ archiveOrder.customerPhone || '-' }}</el-descriptions-item>
            <el-descriptions-item label="付款方式">{{ paymentTypeText(archiveOrder.paymentType) }}</el-descriptions-item>
            <el-descriptions-item label="订单状态">{{ orderStatusText(archiveOrder) }}</el-descriptions-item>
            <el-descriptions-item label="门店">{{ archiveOrder.storeName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="合同生效">{{ parseTime(archiveOrder.contractSignedTime) || '-' }}</el-descriptions-item>
            <el-descriptions-item label="尾款/首付支付">{{ parseTime(archiveOrder.finalPaymentPaidTime) || '-' }}</el-descriptions-item>
            <el-descriptions-item label="银行放款">{{ parseTime(detail.financeFundedTime) || '-' }}</el-descriptions-item>
          </el-descriptions>

          <el-alert
            v-if="invoiceEligibility && !invoiceEligibility.eligible"
            :title="invoiceEligibility.reason || '当前尚未满足购车发票上传条件'"
            type="warning"
            :closable="false"
            show-icon
            class="invoice-guidance"
          />

          <el-collapse v-model="activeCategories" class="category-list">
            <el-collapse-item v-for="category in normalizedCategories" :key="category.code" :name="category.code">
              <template slot="title">
                <div class="category-title">
                  <span class="category-icon"><i :class="categoryIcon(category.code)" /></span>
                  <span class="category-name">{{ category.name }}</span>
                  <el-tag :type="categoryReady(category) ? 'success' : 'info'" size="mini">
                    {{ category.files.length ? `${category.files.length} 份` : (categoryReady(category) ? '已登记' : '待归档') }}
                  </el-tag>
                  <el-tag v-if="category.customerVisible" type="primary" effect="plain" size="mini">客户可见</el-tag>
                  <el-tag v-else type="info" effect="plain" size="mini">仅后台</el-tag>
                  <el-upload
                    v-if="category.code === 'PURCHASE_INVOICE'"
                    action=""
                    :show-file-list="false"
                    :disabled="!canUploadInvoice || invoiceUploading"
                    :http-request="handleInvoiceUpload"
                    @click.native.stop
                    v-hasPermi="['dist:vehicle-archive:invoice-upload']"
                  >
                    <el-tooltip :content="invoiceUploadTip" placement="top">
                      <el-button
                        type="primary"
                        plain
                        size="mini"
                        icon="el-icon-upload2"
                        :loading="invoiceUploading"
                        :disabled="!canUploadInvoice"
                      >上传购车发票</el-button>
                    </el-tooltip>
                  </el-upload>
                </div>
              </template>

              <el-empty v-if="!category.files.length" :image-size="68" :description="categoryReady(category) ? '该类业务信息已登记，暂无可预览附件' : '该类资料尚未归档'" />
              <el-table v-else :data="category.files" size="mini" border>
                <el-table-column label="资料名称" min-width="220" show-overflow-tooltip>
                  <template slot-scope="scope">
                    <i :class="fileIcon(scope.row)" class="file-type-icon" />
                    {{ scope.row.fileName || scope.row.documentName || category.name }}
                  </template>
                </el-table-column>
                <el-table-column label="审核状态" width="110" align="center">
                  <template slot-scope="scope">
                    <el-tag size="mini" :type="reviewStatusType(scope.row.reviewStatus)">
                      {{ reviewStatusText(scope.row) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="客户范围" width="100" align="center">
                  <template slot-scope="scope">{{ scope.row.customerVisible ? '客户可见' : '仅后台' }}</template>
                </el-table-column>
                <el-table-column label="文件大小" width="100" align="right">
                  <template slot-scope="scope">{{ formatFileSize(scope.row.fileSize) }}</template>
                </el-table-column>
                <el-table-column label="归档时间" width="160">
                  <template slot-scope="scope">{{ parseTime(scope.row.createdTime || scope.row.createTime) || '-' }}</template>
                </el-table-column>
                <el-table-column label="操作" width="140" align="center" fixed="right">
                  <template slot-scope="scope">
                    <el-button v-if="scope.row.previewable !== false" type="text" size="mini" :loading="previewLoadingKey === scope.row.sourceKey" @click="handlePreview(scope.row)">预览</el-button>
                    <el-button v-if="scope.row.downloadable !== false" type="text" size="mini" :loading="downloadLoadingKey === scope.row.sourceKey" @click="handleDownload(scope.row)">下载</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-collapse-item>
          </el-collapse>
        </template>
        <el-empty v-else-if="!detailLoading" description="未找到车辆档案" />
      </div>
    </el-drawer>

    <el-dialog :title="previewFile.fileName || '资料预览'" :visible.sync="previewOpen" width="78%" append-to-body @closed="clearPreview">
      <div v-loading="previewDialogLoading" class="preview-stage">
        <el-image v-if="previewKind === 'image'" :src="previewUrl" fit="contain" :preview-src-list="[previewUrl]" />
        <video v-else-if="previewKind === 'video'" :src="previewUrl" controls playsinline />
        <iframe v-else-if="previewKind === 'pdf'" :src="previewUrl" title="PDF 资料预览" />
        <el-result v-else icon="info" title="该文件请下载后查看">
          <template slot="extra"><el-button type="primary" @click="handleDownload(previewFile)">下载文件</el-button></template>
        </el-result>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  downloadVehicleArchiveFile,
  getVehicleArchive,
  listVehicleArchives,
  previewVehicleArchiveFile,
  uploadPurchaseInvoice
} from '@/api/dist/vehicleArchive'

const CATEGORY_CATALOG = [
  ['PURCHASE_CONTRACT', '购车合同'],
  ['FINANCE_MATERIAL', '金融资料'],
  ['APPROVAL_MATERIAL', '审批资料'],
  ['PURCHASE_INVOICE', '购车发票'],
  ['VEHICLE_CERTIFICATE', '车辆合格证'],
  ['ENVIRONMENTAL_LIST', '环保清单'],
  ['INSURANCE_POLICY', '保险资料'],
  ['TEMP_PLATE', '临时车牌'],
  ['FORMAL_PLATE', '正式车牌'],
  ['DRIVING_LICENSE', '行驶证'],
  ['REGISTRATION_CERTIFICATE', '机动车登记证书（绿本）'],
  ['MORTGAGE_CERTIFICATE', '抵押凭证'],
  ['DELIVERY_PHOTO', '提车照片'],
  ['DELIVERY_VIDEO', '提车视频'],
  ['DELIVERY_CONFIRMATION', '交车确认书']
].map(([code, name]) => ({ code, name }))

export default {
  name: 'VehicleArchive',
  data() {
    return {
      categoryCatalog: CATEGORY_CATALOG,
      loading: false,
      detailLoading: false,
      invoiceUploading: false,
      previewDialogLoading: false,
      previewLoadingKey: '',
      downloadLoadingKey: '',
      showSearch: true,
      drawerOpen: false,
      previewOpen: false,
      previewUrl: '',
      previewKind: 'other',
      previewFile: {},
      activeCategories: [],
      rows: [],
      total: 0,
      detail: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        orderNo: this.$route.query.orderNo || undefined,
        customerName: undefined,
        customerPhone: undefined
      }
    }
  },
  computed: {
    archiveOrder() {
      return this.detail.order || {}
    },
    normalizedCategories() {
      const byCode = new Map((this.detail.categories || []).map(item => [item.code, item]))
      return CATEGORY_CATALOG.map(definition => {
        const source = byCode.get(definition.code) || {}
        return {
          ...definition,
          ...source,
          files: Array.isArray(source.files) ? source.files : []
        }
      })
    },
    availableCategoryCount() {
      return this.normalizedCategories.filter(category => this.categoryReady(category)).length
    },
    detailPercentage() {
      return Math.round((this.availableCategoryCount / CATEGORY_CATALOG.length) * 100)
    },
    invoiceEligibility() {
      return this.detail.invoiceEligibility || null
    },
    canUploadInvoice() {
      return Boolean(this.archiveOrder.id) && (!this.invoiceEligibility || this.invoiceEligibility.eligible !== false)
    },
    invoiceUploadTip() {
      if (this.invoiceUploading) return '正在上传购车发票'
      if (!this.canUploadInvoice) return (this.invoiceEligibility && this.invoiceEligibility.reason) || '当前流程尚未满足开票条件'
      return '支持图片或 PDF，上传后进入车辆档案并供客户查看'
    }
  },
  created() {
    this.getList().then(() => {
      const orderId = this.$route.query.orderId
      if (orderId) {
        this.openArchive({ id: orderId })
        return
      }
      if (this.$route.query.orderNo) {
        const row = this.rows.find(item => item.orderNo === this.$route.query.orderNo)
        if (row) this.openArchive(row)
      }
    })
  },
  methods: {
    getList() {
      this.loading = true
      return listVehicleArchives(this.queryParams).then(response => {
        const page = response.data || response || {}
        this.rows = page.records || response.rows || []
        this.total = page.total || response.total || 0
      }).finally(() => {
        this.loading = false
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.orderNo = undefined
      this.handleQuery()
    },
    openArchive(row) {
      if (!row || !row.id) return
      this.drawerOpen = true
      this.detailLoading = true
      this.detail = { order: { ...row } }
      getVehicleArchive(row.id).then(response => {
        this.detail = response.data || {}
        const firstAvailable = this.normalizedCategories.find(category => category.files.length)
        this.activeCategories = firstAvailable ? [firstAvailable.code] : ['PURCHASE_INVOICE']
      }).finally(() => {
        this.detailLoading = false
      })
    },
    refreshArchive() {
      if (!this.archiveOrder.id) return Promise.resolve()
      return getVehicleArchive(this.archiveOrder.id).then(response => {
        this.detail = response.data || {}
        this.getList()
      })
    },
    handleInvoiceUpload(upload) {
      const file = upload.file
      const allowed = ['application/pdf', 'image/jpeg', 'image/png', 'image/webp']
      if (!file || !allowed.includes(file.type)) {
        this.$modal.msgError('购车发票仅支持 JPG、PNG、WEBP 或 PDF')
        return
      }
      if (file.size > 20 * 1024 * 1024) {
        this.$modal.msgError('购车发票文件不能超过 20MB')
        return
      }
      this.invoiceUploading = true
      uploadPurchaseInvoice(this.archiveOrder.id, file).then(() => {
        this.$modal.msgSuccess('购车发票已上传并归入车辆档案')
        return this.refreshArchive()
      }).finally(() => {
        this.invoiceUploading = false
      })
    },
    async handlePreview(file) {
      if (!file || !file.sourceKey) return
      this.previewLoadingKey = file.sourceKey
      try {
        const response = await previewVehicleArchiveFile(this.archiveOrder.id, file.sourceKey)
        const payload = response.data || response
        const url = payload.url || payload.previewUrl
        if (!url) throw new Error('未获取到预览地址')
        this.previewFile = file
        this.previewKind = this.fileKind(file)
        this.previewUrl = url
        this.previewOpen = true
      } catch (error) {
        this.$modal.msgError(error.message || '资料预览失败')
      } finally {
        this.previewLoadingKey = ''
      }
    },
    async handleDownload(file) {
      if (!file || !file.sourceKey) return
      this.downloadLoadingKey = file.sourceKey
      try {
        const response = await downloadVehicleArchiveFile(this.archiveOrder.id, file.sourceKey)
        const payload = response.data || response
        const url = payload.url || payload.downloadUrl
        if (!url) throw new Error('未获取到下载地址')
        window.open(url, '_blank', 'noopener')
      } finally {
        this.downloadLoadingKey = ''
      }
    },
    clearPreview() {
      this.previewUrl = ''
      this.previewKind = 'other'
      this.previewFile = {}
    },
    archivePercentage(row) {
      const total = Number(row.totalCategoryCount) || CATEGORY_CATALOG.length
      return Math.round((this.archivedCount(row) / total) * 100)
    },
    archivedCount(row) {
      return Number(row.archivedCategoryCount || row.availableCategoryCount || 0)
    },
    categoryReady(category) {
      return Boolean(category && (category.files.length || ['AVAILABLE', 'PENDING_REVIEW'].includes(category.status)))
    },
    vehicleName(row) {
      return row.vehicleModelName || row.vehicleName || row.seriesName || row.productName || '车辆信息待完善'
    },
    paymentTypeText(value) {
      return { FULL: '全款', full: '全款', LOAN: '贷款', loan: '贷款', FREE_CAR: '免费车', free_car: '免费车' }[value] || value || '-'
    },
    orderStatusText(row) {
      if (!row) return '-'
      if (row.orderStatusName) return row.orderStatusName
      return {
        pending: '待处理',
        processing: '处理中',
        completed: '已完成',
        canceled: '已取消',
        skipped: '跳过'
      }[String(row.orderStatus || '').toLowerCase()] || (row.orderStatus ? '未知状态' : '-')
    },
    reviewStatusText(row) {
      if (!row) return '已归档'
      if (row.reviewStatusName) return row.reviewStatusName
      return {
        APPROVED: '已通过',
        PENDING: '待审核',
        PENDING_REVIEW: '待审核',
        REJECTED: '已驳回',
        ARCHIVED: '已归档',
        READY: '已归档',
        AVAILABLE: '已归档'
      }[String(row.reviewStatus || '').toUpperCase()] || '未知状态'
    },
    reviewStatusType(value) {
      return {
        APPROVED: 'success',
        ARCHIVED: 'success',
        READY: 'success',
        AVAILABLE: 'success',
        PENDING: 'warning',
        PENDING_REVIEW: 'warning',
        REJECTED: 'danger'
      }[String(value || '').toUpperCase()] || 'info'
    },
    formatFileSize(size) {
      const bytes = Number(size)
      if (!bytes) return '-'
      if (bytes < 1024) return `${bytes} B`
      if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
      return `${(bytes / 1024 / 1024).toFixed(1)} MB`
    },
    fileKind(file) {
      const type = String(file.contentType || '').toLowerCase()
      const name = String(file.fileName || '').toLowerCase()
      if (type.startsWith('image/') || /\.(png|jpe?g|gif|webp|bmp)$/.test(name)) return 'image'
      if (type.startsWith('video/') || /\.(mp4|mov|m4v|webm)$/.test(name)) return 'video'
      if (type === 'application/pdf' || name.endsWith('.pdf')) return 'pdf'
      return 'other'
    },
    fileIcon(file) {
      return { image: 'el-icon-picture-outline', video: 'el-icon-video-camera', pdf: 'el-icon-document' }[this.fileKind(file)] || 'el-icon-document'
    },
    categoryIcon(code) {
      if (code.startsWith('DELIVERY_')) return 'el-icon-camera'
      if (['TEMP_PLATE', 'FORMAL_PLATE', 'DRIVING_LICENSE', 'REGISTRATION_CERTIFICATE'].includes(code)) return 'el-icon-postcard'
      if (code.includes('FINANCE') || code.includes('APPROVAL') || code.includes('MORTGAGE')) return 'el-icon-bank-card'
      return 'el-icon-document'
    }
  }
}
</script>

<style scoped>
.archive-alert { margin-bottom: 18px; }
.muted-text { color: #909399; line-height: 20px; }
.drawer-body { min-height: 360px; padding: 0 24px 28px; }
.archive-heading { display: flex; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 18px; padding: 18px 22px; border: 1px solid #ebeef5; border-radius: 8px; background: #f8fafc; }
.archive-heading h3 { margin: 0 0 8px; color: #303133; font-size: 20px; }
.archive-heading p { margin: 0; color: #606266; }
.archive-progress { display: flex; align-items: center; gap: 12px; color: #606266; white-space: nowrap; }
.order-summary { margin-bottom: 16px; }
.invoice-guidance { margin-bottom: 16px; }
.category-list { border-top: 0; }
.category-title { display: flex; align-items: center; width: calc(100% - 28px); min-height: 44px; gap: 10px; }
.category-icon { display: inline-flex; align-items: center; justify-content: center; width: 30px; height: 30px; border-radius: 8px; color: #409eff; background: #ecf5ff; }
.category-name { min-width: 180px; color: #303133; font-weight: 600; }
.category-title .el-upload { margin-left: auto; }
.file-type-icon { margin-right: 6px; color: #409eff; }
.preview-stage { display: flex; align-items: center; justify-content: center; min-height: 480px; background: #f5f7fa; }
.preview-stage .el-image { width: 100%; height: 68vh; }
.preview-stage video { max-width: 100%; max-height: 68vh; }
.preview-stage iframe { width: 100%; height: 68vh; border: 0; background: #fff; }
@media (max-width: 900px) {
  .archive-heading { align-items: flex-start; }
  .category-name { min-width: 120px; }
}
</style>

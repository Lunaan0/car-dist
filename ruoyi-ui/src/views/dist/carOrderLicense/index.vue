<template>
  <div class="app-container">
    <el-row :gutter="12" class="summary-row"><el-col v-for="item in summaryCards" :key="item.key" :xs="12" :sm="8" :lg="4"><div class="summary-card" :class="item.className"><span>{{ item.label }}</span><strong>{{ statistics[item.key] || 0 }}</strong></div></el-col></el-row>
    <el-card v-loading="licenseFeeConfigLoading" class="license-fee-card" shadow="never">
      <div class="license-fee-card__copy">
        <strong>新车报价上牌服务费</strong>
        <span>保存后用于新的购车试算和新订单；已下单订单继续使用原报价快照。</span>
        <el-alert v-if="!licenseServiceFeeConfigured" title="尚未配置：新车试算和下单已暂停，请明确填写费用；填写0元表示免收。" type="error" :closable="false" show-icon />
        <el-tag v-else size="small" type="success">{{ licenseServiceFeeYuan === 0 ? '已明确配置为免费' : '已配置' }}</el-tag>
      </div>
      <div class="license-fee-card__action">
        <el-input-number v-model="licenseServiceFeeYuan" :min="0" :max="10000000" :precision="2" :step="100" controls-position="right" />
        <span>元</span>
        <el-button v-hasPermi="['dist:car-order-license:config']" type="primary" :loading="licenseFeeSaving" @click="saveLicenseFeeConfig">保存费用</el-button>
      </div>
    </el-card>
    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small">
      <el-form-item label="办理状态" prop="licenseStatus"><el-select v-model="queryParams.licenseStatus" clearable placeholder="全部状态" style="width:132px"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="订单号" prop="orderNo"><el-input v-model="queryParams.orderNo" clearable @keyup.enter.native="handleQuery" /></el-form-item><el-form-item label="客户/VIN" prop="keyword"><el-input v-model="queryParams.keyword" clearable @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="rows" border>
      <el-table-column label="购车订单" prop="orderNo" min-width="160" /><el-table-column label="客户" min-width="145"><template slot-scope="scope"><div>{{ scope.row.customerName || '-' }}</div><small>{{ scope.row.customerPhone || '-' }}</small></template></el-table-column><el-table-column label="VIN" prop="vin" min-width="145" show-overflow-tooltip />
      <el-table-column label="上牌状态" width="115" align="center"><template slot-scope="scope"><el-tag size="small" :type="statusType(scope.row.licenseStatus)">{{ statusText(scope.row.licenseStatus) }}</el-tag></template></el-table-column><el-table-column label="资料状态" width="105"><template slot-scope="scope">{{ materialText(scope.row.materialStatus) }}</template></el-table-column><el-table-column label="车主选号" width="110" align="center"><template slot-scope="scope"><el-tag v-if="scope.row.ownerSelectionReviewStatus" size="mini" :type="ownerSelectionTagType(scope.row.ownerSelectionReviewStatus)">{{ ownerSelectionReviewText(scope.row.ownerSelectionReviewStatus) }}</el-tag><span v-else>-</span></template></el-table-column><el-table-column label="车牌号" width="120"><template slot-scope="scope">{{ scope.row.plateNo || scope.row.ownerSubmittedPlateNo || '-' }}</template></el-table-column><el-table-column label="经办人" prop="handlerName" width="110" />
      <el-table-column label="操作" width="135" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" @click="openDetail(scope.row)">办理</el-button><el-button v-if="scope.row.licenseStatus === 'ARCHIVED'" type="text" size="mini" @click="handleComplete(scope.row)">完成</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    <el-drawer title="牌证办理详情" :visible.sync="detailOpen" size="760px" append-to-body><div class="drawer-content">
      <el-descriptions :column="2" border size="small"><el-descriptions-item label="购车订单">{{ detail.orderNo || '-' }}</el-descriptions-item><el-descriptions-item label="客户">{{ contactText(detail.customerName, detail.customerPhone) }}</el-descriptions-item><el-descriptions-item label="VIN">{{ detail.vin || '-' }}</el-descriptions-item><el-descriptions-item label="当前状态">{{ statusText(detail.licenseStatus) }}</el-descriptions-item><el-descriptions-item label="办理方式">{{ handlingModeText(detail.ownerHandlingMode) }}</el-descriptions-item><el-descriptions-item label="上牌城市">{{ detail.registrationCity || '-' }}</el-descriptions-item><el-descriptions-item label="受理号">{{ detail.acceptanceNo || '-' }}</el-descriptions-item><el-descriptions-item label="最终车牌">{{ detail.plateNo || '-' }}</el-descriptions-item></el-descriptions>
      <el-tabs v-model="activeTab" class="mt16">
        <el-tab-pane label="订单实额" name="fees">
          <el-alert title="这里登记的是当前订单最终实额，不会修改全局报价，也不会追溯其他订单。保险部登记保险实额后，车主须在 App 确认三项费用，系统才允许支付尾款。" type="info" :closable="false" show-icon class="actual-fee-hint" />
          <el-descriptions :column="2" border size="small" class="actual-fee-snapshot">
            <el-descriptions-item label="购置税报价">{{ moneyYuan(detail.quotedPurchaseTaxCents) }}</el-descriptions-item>
            <el-descriptions-item label="上牌费报价">{{ moneyYuan(detail.quotedLicenseFeeCents) }}</el-descriptions-item>
            <el-descriptions-item label="费用确认状态">{{ feeStatusText(detail.feeAdjustmentStatus) }}</el-descriptions-item>
            <el-descriptions-item label="尾款状态">{{ detail.finalPaymentPaidTime ? '已支付，禁止修改' : '未支付' }}</el-descriptions-item>
          </el-descriptions>
          <el-form :model="actualFeeForm" size="small" class="actual-fee-form">
            <div class="actual-fee-form__grid">
              <div class="actual-fee-field">
                <div class="actual-fee-field__label">购置税最终实额</div>
                <div class="actual-fee-field__control">
                  <el-input-number v-model="actualFeeForm.purchaseTaxYuan" :min="0" :max="10000000" :precision="2" :step="100" controls-position="right" :disabled="Boolean(detail.finalPaymentPaidTime)" />
                  <span class="fee-unit">元</span>
                </div>
              </div>
              <div class="actual-fee-field">
                <div class="actual-fee-field__label">上牌服务费最终实额</div>
                <div class="actual-fee-field__control">
                  <el-input-number v-model="actualFeeForm.licenseFeeYuan" :min="0" :max="10000000" :precision="2" :step="100" controls-position="right" :disabled="Boolean(detail.finalPaymentPaidTime)" />
                  <span class="fee-unit">元</span>
                  <span class="fee-field-note">填 0 表示本订单明确免收</span>
                </div>
              </div>
            </div>
            <div class="actual-fee-form__action">
              <el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="actualFeeSaving" :disabled="Boolean(detail.finalPaymentPaidTime)" @click="submitActualFees">保存订单实额</el-button>
              <span v-if="detail.finalPaymentPaidTime" class="actual-fee-form__locked">尾款已支付，金额不可修改</span>
            </div>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="资料审核" name="materials"><el-form :model="materialForm" inline size="small"><el-form-item label="资料类型"><el-select v-model="materialForm.materialType" placeholder="请选择"><el-option label="身份证明" value="IDENTITY_PROOF" /><el-option label="车辆合格证" value="VEHICLE_CERTIFICATE" /><el-option label="购车发票" value="PURCHASE_INVOICE" /><el-option label="交强险凭证" value="COMPULSORY_INSURANCE" /></el-select></el-form-item><el-form-item><el-upload action="" :show-file-list="false" :http-request="uploadMaterial"><el-button type="primary" icon="el-icon-upload">上传资料</el-button></el-upload></el-form-item></el-form><el-table :data="detail.materials || []" size="small" border><el-table-column label="类型" width="115"><template slot-scope="scope">{{ materialTypeText(scope.row.materialType) }}</template></el-table-column><el-table-column label="来源" width="85" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.materialSource === 'CUSTOMER' ? 'success' : 'info'">{{ materialSourceText(scope.row.materialSource) }}</el-tag></template></el-table-column><el-table-column label="文件名" prop="fileName" min-width="135" show-overflow-tooltip /><el-table-column label="审核" width="80"><template slot-scope="scope"><el-tag size="mini" :type="reviewType(scope.row.reviewStatus)">{{ reviewText(scope.row.reviewStatus) }}</el-tag></template></el-table-column><el-table-column label="说明" prop="reviewRemark" min-width="105" show-overflow-tooltip /><el-table-column label="操作" width="195"><template slot-scope="scope"><el-button type="text" size="mini" @click="previewObject(scope.row.objectKey)">查看</el-button><el-button type="text" size="mini" icon="el-icon-download" @click="downloadObject(scope.row.objectKey)">下载</el-button><el-button v-if="scope.row.reviewStatus === 'PENDING'" type="text" size="mini" @click="reviewDisplayedMaterial(scope.row, 'APPROVED')">通过</el-button><el-button v-if="scope.row.reviewStatus === 'PENDING'" type="text" size="mini" @click="reviewDisplayedMaterial(scope.row, 'REJECTED')">驳回</el-button></template></el-table-column></el-table></el-tab-pane>
        <el-tab-pane label="受理与凭证" name="progress">
          <el-form ref="progressFormRef" :model="progressForm" :rules="progressRules" label-width="110px" size="small">
            <el-form-item label="车管所受理号" prop="acceptanceNo">
              <el-input v-model="progressForm.acceptanceNo" placeholder="请输入车管所受理号" maxlength="64" />
            </el-form-item>
            <el-form-item label="受理凭证" prop="acceptanceVoucherObjectKey">
              <el-upload action="" :show-file-list="false" :http-request="uploadVoucher">
                <el-button size="small" icon="el-icon-upload">上传受理凭证</el-button>
              </el-upload>
              <span v-if="progressForm.acceptanceVoucherObjectKey" class="file-key">已上传 <el-button type="text" size="mini" @click="previewObject(progressForm.acceptanceVoucherObjectKey)">查看</el-button></span>
            </el-form-item>
            <el-form-item label="预计办结" prop="expectedFinishTime">
              <el-date-picker v-model="progressForm.expectedFinishTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择预计办结时间" style="width:100%" />
            </el-form-item>
            <el-form-item label="节点说明" prop="remark">
              <el-input v-model="progressForm.remark" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="可填写节点处理说明" />
            </el-form-item>
            <el-button type="primary" size="small" :disabled="detail.licenseStatus !== 'MATERIAL_REVIEW' || detail.materialStatus !== 'APPROVED'" @click="submitProgress">登记受理并进入办理中</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="选号与归档" name="archive">
          <el-alert v-if="detail.ownerHandlingMode === 'SELF'" :type="ownerSelectionAlertType(detail.ownerSelectionReviewStatus)" :closable="false" class="owner-selection-alert"><template slot="title"><span>车主提交车牌：{{ detail.ownerSubmittedPlateNo || '尚未提交' }}（{{ ownerSelectionReviewText(detail.ownerSelectionReviewStatus) }}）</span><el-button v-if="detail.ownerSelectionVoucherObjectKey" type="text" size="mini" @click="previewObject(detail.ownerSelectionVoucherObjectKey)">查看选号凭证</el-button><el-button v-if="detail.ownerSelectionReviewStatus === 'PENDING'" type="text" size="mini" @click="reviewOwnerSelection('APPROVED')">核验通过</el-button><el-button v-if="detail.ownerSelectionReviewStatus === 'PENDING'" type="text" size="mini" class="danger-text" @click="reviewOwnerSelection('REJECTED')">驳回</el-button><span v-if="detail.ownerSelectionReviewRemark" class="review-remark">{{ detail.ownerSelectionReviewRemark }}</span></template></el-alert>
          <el-alert v-if="selectionGuidance" :type="selectionGuidance.type" :closable="false" show-icon class="selection-guidance">
            <template slot="title">
              <span>{{ selectionGuidance.message }}</span>
              <el-button v-if="selectionGuidance.targetTab" type="text" size="mini" @click="activeTab = selectionGuidance.targetTab">{{ selectionGuidance.actionText }}</el-button>
            </template>
          </el-alert>
          <el-form ref="selectionFormRef" :model="selectionForm" :rules="selectionRules" label-width="110px" size="small">
            <el-form-item label="最终车牌" prop="plateNo">
              <el-input v-model="selectionForm.plateNo" :disabled="!canRegisterSelection" placeholder="如：京A12345" maxlength="8" />
            </el-form-item>
            <el-form-item label="实际选号方式" prop="selectionMode">
              <el-input v-model="selectionForm.selectionMode" :disabled="!canRegisterSelection" placeholder="如：车管所随机选号" maxlength="32" />
            </el-form-item>
            <el-form-item label="选号时间" prop="selectionTime">
              <el-date-picker v-model="selectionForm.selectionTime" :disabled="!canRegisterSelection" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择选号时间" style="width:100%" />
            </el-form-item>
            <el-button type="primary" size="small" :disabled="!canRegisterSelection" @click="submitSelection">登记最终车牌</el-button>
          </el-form>
          <el-divider />
          <el-form ref="archiveFormRef" :model="archiveForm" :rules="archiveRules" label-width="110px" size="small">
            <el-form-item label="行驶证编号" prop="drivingLicenseNo">
              <el-input v-model="archiveForm.drivingLicenseNo" disabled placeholder="待客户在 App 提交" maxlength="32" />
            </el-form-item>
            <el-form-item label="行驶证文件" prop="drivingLicenseObjectKey">
              <span class="file-key">{{ archiveForm.drivingLicenseObjectKey ? '客户已上传' : '待客户上传' }}</span>
              <el-button v-if="archiveForm.drivingLicenseObjectKey" type="text" size="mini" @click="previewObject(archiveForm.drivingLicenseObjectKey)">查看</el-button>
            </el-form-item>
            <el-form-item label="备案资料" prop="registrationArchiveObjectKey">
              <span class="file-key">{{ archiveForm.registrationArchiveObjectKey ? '客户已上传' : '待客户上传' }}</span>
              <el-button v-if="archiveForm.registrationArchiveObjectKey" type="text" size="mini" @click="previewObject(archiveForm.registrationArchiveObjectKey)">查看</el-button>
            </el-form-item>
            <el-button type="primary" size="small" :disabled="detail.licenseStatus !== 'SELECTED' || !archiveForm.drivingLicenseObjectKey || !archiveForm.registrationArchiveObjectKey" @click="submitArchive">确认资料并归档</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="过程追溯" name="trace"><el-timeline><el-timeline-item v-for="item in detail.events || []" :key="item.id" :timestamp="parseTime(item.createTime)" placement="top"><p>{{ item.eventContent }}</p><small>{{ item.operatorName || '-' }}</small></el-timeline-item></el-timeline></el-tab-pane>
      </el-tabs>
    </div></el-drawer>
  </div>
</template>
<script>
import { addCarOrderLicenseMaterial, archiveCarOrderLicense, completeCarOrderLicense, downloadCarOrderLicenseFile, getCarOrderLicense, getCarOrderLicenseStatistics, getLicenseServiceFeeConfig, listCarOrderLicense, previewCarOrderLicenseFile, reviewCarOrderLicenseMaterial, reviewOwnerLicenseSelection, saveCarOrderLicenseSelection, updateCarOrderLicenseActualFees, updateCarOrderLicenseProgress, updateLicenseServiceFeeConfig, uploadCarOrderLicenseFile } from '@/api/dist/carOrderLicense'
import { requiredString, requiredUpload, plateNoRule, lengthRule } from '@/utils/dist-form-rules'
export default { name: 'CarOrderLicense', data() { return { loading: false, licenseFeeConfigLoading: false, licenseFeeSaving: false, actualFeeSaving: false, licenseServiceFeeYuan: null, licenseServiceFeeConfigured: false, detailOpen: false, activeTab: 'materials', total: 0, rows: [], detail: {}, statistics: {}, queryParams: { pageNum: 1, pageSize: 10, licenseStatus: this.$route.query.licenseStatus || undefined, orderNo: this.$route.query.orderNo || undefined, keyword: undefined }, statusOptions: [{ label: '待资料', value: 'PENDING_MATERIAL' }, { label: '资料审核', value: 'MATERIAL_REVIEW' }, { label: '待补件', value: 'MATERIAL_REJECTED' }, { label: '办理中', value: 'PROCESSING' }, { label: '已选号', value: 'SELECTED' }, { label: '已归档', value: 'ARCHIVED' }, { label: '已完成', value: 'COMPLETED' }], summaryCards: [{ key: 'totalCount', label: '全部工单', className: 'blue' }, { key: 'pendingMaterialCount', label: '待补资料', className: 'orange' }, { key: 'processingCount', label: '办理中', className: 'cyan' }, { key: 'completedCount', label: '已完成', className: 'green' }, { key: 'overdueCount', label: '已超期', className: 'red' }], materialForm: { materialType: '' }, actualFeeForm: { licenseId: null, purchaseTaxYuan: null, licenseFeeYuan: null }, progressForm: {}, selectionForm: {}, archiveForm: {},
        // 受理与凭证表单校验：
        // - acceptanceNo：必填，最大 64 字符（车管所受理号是关键业务字段）
        // - acceptanceVoucherObjectKey：必填（受理凭证必须上传）
        // - expectedFinishTime：必填，且必须晚于当前时间（预计办结应在未来）
        // - remark：非必填，最大 500 字
        progressRules: {
          acceptanceNo: requiredString('车管所受理号', 64),
          acceptanceVoucherObjectKey: requiredUpload('受理凭证'),
          expectedFinishTime: [
            { required: true, message: '请选择预计办结时间', trigger: 'change' },
            {
              validator: (rule, value, callback) => {
                if (!value) return callback()
                if (new Date(value).getTime() <= Date.now()) {
                  return callback(new Error('预计办结时间必须晚于当前时间'))
                }
                callback()
              },
              trigger: 'change'
            }
          ],
          remark: lengthRule('节点说明', 500)
        },
        // 选号表单校验：
        // - plateNo：车牌正则（支持新能源 6 位与普通 5 位）
        // - selectionMode：选号方式必填 + 长度 32（自编/随机等关键业务属性，必须明确记录）
        // - selectionTime：选号时间必选（车管所选号的时间戳，归档追溯依赖）
        selectionRules: {
          plateNo: plateNoRule(),
          selectionMode: [...requiredString('选号方式', 32)],
          selectionTime: [{ required: true, message: '请选择选号时间', trigger: 'change' }]
        },
        // 归档表单校验：行驶证编号/行驶证文件/备案资料均必填
        archiveRules: {
          drivingLicenseNo: requiredString('行驶证编号', 32),
          drivingLicenseObjectKey: requiredUpload('行驶证文件'),
          registrationArchiveObjectKey: requiredUpload('备案资料')
        }
      } }, computed: {
  canRegisterSelection() {
    if (this.detail.licenseStatus !== 'PROCESSING') return false
    if (this.detail.ownerHandlingMode === 'DEALER') return true
    return this.detail.ownerHandlingMode === 'SELF' && this.detail.ownerSelectionReviewStatus === 'APPROVED'
  },
  selectionGuidance() {
    const status = this.detail.licenseStatus
    const mode = this.detail.ownerHandlingMode
    if (['SELECTED', 'ARCHIVED', 'COMPLETED'].includes(status)) return { type: 'success', message: `最终车牌已登记：${this.detail.plateNo || '-'}` }
    if (!['DEALER', 'SELF'].includes(mode)) return { type: 'warning', message: '等待车主在 App 确认门店代办或自行选号，确认后才能登记最终车牌。' }
    if (['PENDING_MATERIAL', 'MATERIAL_REJECTED'].includes(status)) return { type: 'warning', message: `${this.handlingModeText(mode)}已确认。请先补齐并审核通过四项上牌资料。`, targetTab: 'materials', actionText: '去资料审核' }
    if (status === 'MATERIAL_REVIEW') {
      if (this.detail.materialStatus !== 'APPROVED') return { type: 'warning', message: `${this.handlingModeText(mode)}已确认。全部上牌资料审核通过后才能登记车管所受理。`, targetTab: 'materials', actionText: '去资料审核' }
      return { type: 'warning', message: '资料已审核通过，请先登记车管所受理号和受理凭证，进入办理中后即可登记最终车牌。', targetTab: 'progress', actionText: '去登记受理' }
    }
    if (status === 'PROCESSING' && mode === 'SELF' && this.detail.ownerSelectionReviewStatus !== 'APPROVED') return { type: 'warning', message: this.detail.ownerSelectionReviewStatus === 'PENDING' ? '客户选号结果待核验，核验通过后才能登记最终车牌。' : '等待客户提交有效选号结果并由牌证部核验通过。' }
    if (status === 'PROCESSING' && mode === 'DEALER') return { type: 'success', message: '门店代办资料和受理均已完成，可以登记最终车牌。' }
    return { type: 'info', message: '当前状态不能登记最终车牌，请刷新详情后查看最新进度。' }
  }
}, watch: {
  '$route.query.orderNo'() {
    this.syncOrderNoFromRoute()
  }
}, created() { this.getList(); this.getStatistics(); this.getLicenseFeeConfig() }, activated() { this.syncOrderNoFromRoute() }, methods: {
  handlingModeText(mode) { return ({ SELF: '车主自行选号', DEALER: '门店代办' })[mode] || '待车主确认' },
  materialTypeText(type) { return ({ IDENTITY_PROOF: '身份证明', VEHICLE_CERTIFICATE: '车辆合格证', PURCHASE_INVOICE: '购车发票', COMPULSORY_INSURANCE: '交强险凭证', OWNER_SELECTION_VOUCHER: '自主选号凭证' })[type] || type || '-' },
  materialSourceText(source) { return ({ CUSTOMER: '客户上传', STAFF: '后台上传' })[source] || '-' },
  ownerSelectionReviewText(status) { return ({ PENDING: '待核验', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '待车主提交' },
  ownerSelectionTagType(status) { return ({ APPROVED: 'success', REJECTED: 'danger' })[status] || 'warning' },
  ownerSelectionAlertType(status) { return ({ APPROVED: 'success', REJECTED: 'error' })[status] || 'warning' },
  reviewOwnerSelection(status) { const run = remark => reviewOwnerLicenseSelection({ licenseId: this.detail.id, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess(status === 'APPROVED' ? '选号结果已核验通过' : '选号结果已驳回'); this.refreshDetail() }); if (status === 'REJECTED') { this.$prompt('请输入驳回原因', '驳回选号结果', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空' }).then(({ value }) => run(value)).catch(() => {}) } else { this.$modal.confirm('确认车主提交的车牌号和选号凭证真实有效？').then(() => run('')).catch(() => {}) } },
  getList() { this.loading = true; listCarOrderLicense(this.queryParams).then(res => { const page = res.data || {}; this.rows = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) }, getStatistics() { getCarOrderLicenseStatistics().then(res => { this.statistics = res.data || {} }) }, syncOrderNoFromRoute() { const orderNo = this.$route.query.orderNo || undefined; if (this.queryParams.orderNo === orderNo) return; this.queryParams.orderNo = orderNo; this.queryParams.pageNum = 1; this.getList() }, handleQuery() { this.queryParams.pageNum = 1; this.getList() }, resetQuery() { this.resetForm('queryForm'); this.handleQuery() },
  openDetail(row) { getCarOrderLicense(row.id).then(res => { this.detail = res.data || {}; this.materialForm = { materialType: '' }; this.actualFeeForm = { licenseId: row.id, purchaseTaxYuan: this.feeYuan(this.detail.confirmedPurchaseTaxCents, this.detail.quotedPurchaseTaxCents), licenseFeeYuan: this.feeYuan(this.detail.confirmedLicenseFeeCents, this.detail.quotedLicenseFeeCents) }; this.progressForm = { licenseId: row.id, licenseStatus: 'PROCESSING', acceptanceNo: this.detail.acceptanceNo, acceptanceVoucherObjectKey: this.detail.acceptanceVoucherObjectKey, expectedFinishTime: this.detail.expectedFinishTime, remark: '' }; this.selectionForm = { licenseId: row.id, plateNo: this.detail.plateNo || this.detail.ownerSubmittedPlateNo, selectionMode: this.detail.selectionMode || (this.detail.ownerHandlingMode === 'SELF' ? '交管平台自主选号' : '门店代办'), selectionTime: this.detail.selectionTime || this.detail.ownerSelectionSubmittedTime }; this.archiveForm = { licenseId: row.id, drivingLicenseNo: this.detail.drivingLicenseNo, drivingLicenseObjectKey: this.detail.drivingLicenseObjectKey, registrationArchiveObjectKey: this.detail.registrationArchiveObjectKey }; this.detailOpen = true }) }, refreshDetail() { const id = this.detail.id; this.getList(); this.getStatistics(); this.openDetail({ id }) },
  uploadMaterial(option) { if (!this.materialForm.materialType) { this.$modal.msgWarning('请先选择资料类型'); return } uploadCarOrderLicenseFile(this.detail.id, option.file, 'material').then(res => addCarOrderLicenseMaterial(this.detail.id, { materialType: this.materialForm.materialType, fileName: res.data.originalFilename, objectKey: res.data.objectKey })).then(() => { this.$modal.msgSuccess('资料已上传，等待审核'); this.refreshDetail() }).catch(() => {}) }, uploadVoucher(option) { this.uploadInto(option.file, 'voucher', key => { this.progressForm.acceptanceVoucherObjectKey = key }) }, uploadInto(file, category, callback) { uploadCarOrderLicenseFile(this.detail.id, file, category).then(res => { callback(res.data.objectKey); this.$modal.msgSuccess('文件已上传') }).catch(() => {}) },
  reviewDisplayedMaterial(row, status) { if (row.reviewTarget === 'OWNER_SELECTION') { this.reviewOwnerSelection(status); return } this.reviewMaterial(row, status) }, reviewMaterial(row, status) { const run = remark => reviewCarOrderLicenseMaterial({ materialId: row.id, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess('审核结果已保存'); this.refreshDetail() }); if (status === 'REJECTED') { this.$prompt('请输入补件原因', '驳回资料', { inputPattern: /\S+/, inputErrorMessage: '补件原因不能为空' }).then(({ value }) => run(value)).catch(() => {}) } else { run('') } }, submitProgress() { this.$refs.progressFormRef.validate(valid => { if (!valid) return; updateCarOrderLicenseProgress(this.progressForm).then(() => { this.$modal.msgSuccess('已登记受理'); this.refreshDetail() }) }) }, submitSelection() { this.$refs.selectionFormRef.validate(valid => { if (!valid) return; saveCarOrderLicenseSelection(this.selectionForm).then(() => { this.$modal.msgSuccess('选号已登记'); this.refreshDetail() }) }) }, submitArchive() { this.$refs.archiveFormRef.validate(valid => { if (!valid) return; archiveCarOrderLicense(this.archiveForm).then(() => { this.$modal.msgSuccess('资料已归档'); this.refreshDetail() }) }) }, handleComplete(row) { this.$modal.confirm('确认完成上牌办理？订单将流转至车辆整备。').then(() => completeCarOrderLicense(row.id)).then(() => { this.$modal.msgSuccess('上牌办理已完成'); this.getList(); this.getStatistics(); this.detailOpen = false }).catch(() => {}) }, previewObject(objectKey) { const previewWindow = window.open('about:blank', '_blank'); if (!previewWindow) { this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试'); return } previewWindow.opener = null; previewCarOrderLicenseFile(this.detail.id, objectKey).then(blob => { const previewUrl = window.URL.createObjectURL(blob); previewWindow.location.replace(previewUrl); window.setTimeout(() => window.URL.revokeObjectURL(previewUrl), 60000) }).catch(() => previewWindow.close()) }, downloadObject(objectKey) { downloadCarOrderLicenseFile(this.detail.id, objectKey).then(res => { const link = document.createElement('a'); link.href = res.data; link.style.display = 'none'; document.body.appendChild(link); link.click(); document.body.removeChild(link) }) },
  getLicenseFeeConfig() { this.licenseFeeConfigLoading = true; getLicenseServiceFeeConfig().then(res => { const data = res.data || {}; this.licenseServiceFeeConfigured = data.configured === true; const cents = this.licenseServiceFeeConfigured ? Number(data.licenseServiceFeeCents) : NaN; this.licenseServiceFeeYuan = Number.isFinite(cents) ? Number((cents / 100).toFixed(2)) : null }).finally(() => { this.licenseFeeConfigLoading = false }) }, saveLicenseFeeConfig() { if (this.licenseFeeSaving) return; const yuan = Number(this.licenseServiceFeeYuan); if (this.licenseServiceFeeYuan === null || this.licenseServiceFeeYuan === '' || !Number.isFinite(yuan) || yuan < 0 || yuan > 10000000) { this.$modal.msgWarning('上牌服务费必须在0至1000万元之间；0元表示明确免收'); return } this.licenseFeeSaving = true; updateLicenseServiceFeeConfig({ licenseServiceFeeCents: Math.round(yuan * 100) }).then(() => { this.licenseServiceFeeConfigured = true; this.$modal.msgSuccess('上牌服务费已更新，新试算立即生效'); this.getLicenseFeeConfig() }).finally(() => { this.licenseFeeSaving = false }) },
  feeYuan(confirmed, quoted) { const raw = confirmed !== null && confirmed !== undefined ? confirmed : quoted; const cents = Number(raw); return Number.isFinite(cents) ? Number((cents / 100).toFixed(2)) : null }, moneyYuan(cents) { const amount = Number(cents); return Number.isFinite(amount) ? `¥${(amount / 100).toFixed(2)}` : '待登记' }, feeStatusText(status) { return ({ quoted: '仅有下单报价', collecting: '部门实额收集中', owner_confirmation_required: '待车主确认', confirmed: '车主已确认' })[status] || '待登记' }, submitActualFees() { if (this.actualFeeSaving || this.detail.finalPaymentPaidTime) return; const purchaseTaxYuan = Number(this.actualFeeForm.purchaseTaxYuan); const licenseFeeYuan = Number(this.actualFeeForm.licenseFeeYuan); if (this.actualFeeForm.purchaseTaxYuan === null || this.actualFeeForm.licenseFeeYuan === null || !Number.isFinite(purchaseTaxYuan) || !Number.isFinite(licenseFeeYuan) || purchaseTaxYuan < 0 || licenseFeeYuan < 0 || purchaseTaxYuan > 10000000 || licenseFeeYuan > 10000000) { this.$modal.msgWarning('请填写0至1000万元之间的购置税和上牌服务费实额'); return } this.actualFeeSaving = true; updateCarOrderLicenseActualFees({ licenseId: this.actualFeeForm.licenseId, purchaseTaxCents: Math.round(purchaseTaxYuan * 100), licenseFeeCents: Math.round(licenseFeeYuan * 100) }).then(() => { this.$modal.msgSuccess('订单实额已保存，等待保险部完成实额后由车主确认'); this.refreshDetail() }).finally(() => { this.actualFeeSaving = false }) },
  statusText(status) { const item = this.statusOptions.find(x => x.value === status); return item ? item.label : status || '-' }, materialText(status) { return ({ PENDING_MATERIAL: '待提交', MATERIAL_REVIEW: '审核中', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '-' }, reviewText(status) { return ({ PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '-' }, reviewType(status) { return ({ PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger' })[status] || 'info' }, statusType(status) { return ({ PENDING_MATERIAL: 'info', MATERIAL_REVIEW: 'warning', MATERIAL_REJECTED: 'danger', PROCESSING: '', SELECTED: 'success', ARCHIVED: 'success', COMPLETED: 'success' })[status] || 'info' }, contactText(name, phone) { return [name, phone].filter(Boolean).join(' / ') || '-' }
} }
</script>
<style scoped>
.summary-row { margin-bottom: 16px; }.summary-card { height: 78px; padding: 14px 16px; border-left: 4px solid #409eff; background: #f5f7fa; display:flex; flex-direction:column; justify-content:space-between; }.summary-card strong { font-size:24px; line-height:1; }.summary-card.orange { border-color:#e6a23c; }.summary-card.cyan { border-color:#36cfc9; }.summary-card.green { border-color:#67c23a; }.summary-card.red { border-color:#f56c6c; }.drawer-content { padding:0 20px 28px; }.mt16 { margin-top:16px; } small, .file-key { color:#909399; margin-left:8px; }
.license-fee-card { margin-bottom:16px; }.license-fee-card /deep/ .el-card__body { display:flex; align-items:center; justify-content:space-between; gap:20px; }.license-fee-card__copy { display:flex; flex-direction:column; align-items:flex-start; gap:6px; }.license-fee-card__copy strong { color:#303133; font-size:16px; }.license-fee-card__copy span { color:#909399; font-size:13px; }.license-fee-card__copy .el-alert { padding:6px 10px; }.license-fee-card__action { display:flex; align-items:center; gap:10px; flex-shrink:0; }
.actual-fee-hint { margin-bottom:16px; }.actual-fee-snapshot { margin-bottom:12px; }.actual-fee-form { margin-top:16px; }.actual-fee-form__grid { display:grid; grid-template-columns:repeat(2, minmax(0, 1fr)); gap:12px; }.actual-fee-field { min-width:0; padding:14px 16px; border:1px solid #dfe4ec; border-radius:4px; background:#fafbfd; }.actual-fee-field__label { margin-bottom:10px; color:#303133; font-weight:600; line-height:20px; }.actual-fee-field__control { display:flex; align-items:center; flex-wrap:wrap; gap:8px; min-height:32px; }.actual-fee-field__control /deep/ .el-input-number { width:146px; flex:0 0 146px; }.fee-unit { color:#606266; white-space:nowrap; }.fee-field-note { flex-basis:100%; color:#909399; font-size:12px; line-height:18px; }.actual-fee-form__action { display:flex; align-items:center; flex-wrap:wrap; gap:10px; margin-top:16px; }.actual-fee-form__locked { color:#909399; font-size:13px; } @media (max-width: 640px) { .actual-fee-form__grid { grid-template-columns:1fr; }.actual-fee-field { padding:12px; } }
.owner-selection-alert, .selection-guidance { margin-bottom:16px; }
</style>

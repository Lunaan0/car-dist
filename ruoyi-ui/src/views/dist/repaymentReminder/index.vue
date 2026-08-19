<template>
  <div class="app-container repayment-reminder-page">
    <el-form ref="queryForm" :model="query" :inline="true" size="small" class="query-form">
      <el-form-item label="订单号" prop="orderNo">
        <el-input v-model.trim="query.orderNo" clearable placeholder="请输入订单号" @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="客户" prop="customerName">
        <el-input v-model.trim="query.customerName" clearable placeholder="请输入客户姓名" @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="还款对象" prop="repaymentRecipientType">
        <el-select v-model="query.repaymentRecipientType" clearable placeholder="全部">
          <el-option label="还公司" value="company" />
          <el-option label="还银行" value="bank" />
        </el-select>
      </el-form-item>
      <el-form-item label="期次状态" prop="status">
        <el-select v-model="query.status" clearable placeholder="全部">
          <el-option label="待还/逾期" value="active" />
          <el-option label="待还" value="unpaid" />
          <el-option label="已逾期" value="overdue" />
          <el-option label="已还" value="paid" />
          <el-option label="已关闭" value="closed" />
        </el-select>
      </el-form-item>
      <el-form-item label="应还日期">
        <el-date-picker v-model="dueDateRange" type="daterange" value-format="yyyy-MM-dd"
                        range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-alert title="逾期状态仅由金融人员人工确认；应还日期已过不会自动标记或自动通知客户。"
              type="info" :closable="false" show-icon class="scope-alert" />

    <el-table v-loading="loading" :data="rows" border stripe empty-text="暂无符合条件的还款订单">
      <el-table-column label="订单/客户" min-width="190" fixed="left">
        <template slot-scope="scope">
          <div class="cell-primary">{{ scope.row.orderNo || '-' }}</div>
          <div class="cell-secondary">{{ scope.row.customerName || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="车辆" min-width="160" show-overflow-tooltip>
        <template slot-scope="scope">{{ vehicleName(scope.row) }}</template>
      </el-table-column>
      <el-table-column label="还款对象" width="126" align="center">
        <template slot-scope="scope">
          <el-select v-if="canEditRecipient" :value="scope.row.repaymentRecipientType" size="mini"
                     :disabled="isBusy(scope.row)" @change="changeRecipient(scope.row, $event)">
            <el-option label="还公司" value="company" />
            <el-option label="还银行" value="bank" />
          </el-select>
          <el-tag v-else size="small" :type="scope.row.repaymentRecipientType === 'company' ? 'warning' : 'info'">
            {{ recipientLabel(scope.row.repaymentRecipientType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="当前处理期次" min-width="172">
        <template slot-scope="scope">
          <div class="cell-primary">第 {{ scope.row.periodNo }} 期 · {{ money(scope.row.dueAmountCents) }}</div>
          <div class="cell-secondary">应还日期：{{ scope.row.dueDate || '-' }}</div>
          <div v-if="dueHint(scope.row)" class="cell-secondary">{{ dueHint(scope.row) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="处理状态" width="154" align="center">
        <template slot-scope="scope">
          <el-tag size="small" :type="attentionMeta(scope.row.attentionType).type">{{ attentionMeta(scope.row.attentionType).label }}</el-tag>
          <div class="cell-secondary">{{ statusMeta(scope.row.status).label }}</div>
        </template>
      </el-table-column>
      <el-table-column label="未结清汇总" min-width="158">
        <template slot-scope="scope">
          <div class="cell-primary">{{ repaymentSummary(scope.row) }}</div>
          <div v-if="Number(scope.row.pastDueOutstandingAmountCents || 0) > 0" class="cell-secondary text-danger">
            已过期应还 {{ money(scope.row.pastDueOutstandingAmountCents) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="人工逾期" width="108" align="center">
        <template slot-scope="scope">
          <el-tooltip :content="overdueDisabledReason(scope.row)" :disabled="!overdueDisabledReason(scope.row)" placement="top">
            <span class="switch-wrap">
              <el-switch :value="scope.row.status === 'overdue'" :disabled="Boolean(overdueDisabledReason(scope.row)) || isBusy(scope.row)"
                         @change="toggleOverdue(scope.row, $event)" />
            </span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="提醒结果" min-width="170">
        <template slot-scope="scope">
          <div class="cell-primary">已提交 {{ scope.row.reminderCount || 0 }} 次</div>
          <div class="cell-secondary">{{ scope.row.lastReminderTime ? parseTime(scope.row.lastReminderTime) : '尚未提醒' }}</div>
          <div v-if="scope.row.lastReminderSceneCode" class="channel-status">最近：{{ reminderSceneLabel(scope.row.lastReminderSceneCode) }}</div>
          <div v-if="scope.row.lastDispatchStatus" class="channel-status">{{ dispatchLabel(scope.row) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="146" fixed="right" align="center">
        <template slot-scope="scope">
          <el-tooltip content="查看全部期次" placement="top">
            <el-button type="text" icon="el-icon-tickets" :disabled="isBusy(scope.row)" @click="showPeriods(scope.row)" />
          </el-tooltip>
          <el-tooltip :content="reminderDisabledReason(scope.row) || reminderButtonLabel(scope.row)" placement="top">
            <span class="action-button-wrap">
              <el-button v-hasPermi="['dist:repaymentReminder:remind']" type="text" icon="el-icon-bell"
                         :disabled="Boolean(reminderDisabledReason(scope.row)) || isBusy(scope.row)" @click="remind(scope.row)" />
            </span>
          </el-tooltip>
          <el-tooltip content="提醒记录" placement="top">
            <el-button v-hasPermi="['dist:repaymentReminder:query']" type="text" icon="el-icon-document"
                       :disabled="isBusy(scope.row)" @click="showNotifications(scope.row)" />
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadRows" />

    <el-drawer :visible.sync="periodDrawerVisible" :with-header="false" size="min(920px, 94vw)" append-to-body>
      <div class="period-drawer">
        <div class="drawer-heading">
          <div>
            <div class="drawer-title">全部还款期次</div>
            <div class="cell-secondary">{{ selectedOrder ? `${selectedOrder.orderNo || '-'} · ${selectedOrder.customerName || '-'}` : '' }}</div>
          </div>
          <el-button icon="el-icon-close" circle size="mini" @click="periodDrawerVisible = false" />
        </div>
        <el-table v-loading="periodLoading" :data="periodRows" border stripe empty-text="暂无还款期次">
          <el-table-column label="期次" width="72" align="center"><template slot-scope="scope">第 {{ scope.row.periodNo }} 期</template></el-table-column>
          <el-table-column label="应还日期" prop="dueDate" width="112" align="center" />
          <el-table-column label="应还金额" width="118" align="right"><template slot-scope="scope">{{ money(scope.row.dueAmountCents) }}</template></el-table-column>
          <el-table-column label="处理状态" min-width="150" align="center">
            <template slot-scope="scope">
              <el-tag size="small" :type="attentionMeta(scope.row.attentionType).type">{{ attentionMeta(scope.row.attentionType).label }}</el-tag>
              <div v-if="dueHint(scope.row)" class="cell-secondary">{{ dueHint(scope.row) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="人工逾期" width="108" align="center">
            <template slot-scope="scope">
              <el-tooltip :content="overdueDisabledReason(scope.row)" :disabled="!overdueDisabledReason(scope.row)" placement="top">
                <span class="switch-wrap">
                  <el-switch :value="scope.row.status === 'overdue'" :disabled="Boolean(overdueDisabledReason(scope.row)) || isBusy(scope.row)"
                             @change="toggleOverdue(scope.row, $event)" />
                </span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="提醒" min-width="150">
            <template slot-scope="scope">
              <div class="cell-primary">已提交 {{ scope.row.reminderCount || 0 }} 次</div>
              <div class="cell-secondary">{{ scope.row.lastReminderTime ? parseTime(scope.row.lastReminderTime) : '尚未提醒' }}</div>
              <div v-if="scope.row.lastReminderSceneCode" class="channel-status">最近：{{ reminderSceneLabel(scope.row.lastReminderSceneCode) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="92" align="center">
            <template slot-scope="scope">
              <el-tooltip :content="reminderDisabledReason(scope.row) || reminderButtonLabel(scope.row)" placement="top">
                <span class="action-button-wrap">
                  <el-button v-hasPermi="['dist:repaymentReminder:remind']" type="text" icon="el-icon-bell"
                             :disabled="Boolean(reminderDisabledReason(scope.row)) || isBusy(scope.row)" @click="remind(scope.row)" />
                </span>
              </el-tooltip>
              <el-tooltip content="提醒记录" placement="top">
                <el-button v-hasPermi="['dist:repaymentReminder:query']" type="text" icon="el-icon-document"
                           :disabled="isBusy(scope.row)" @click="showNotifications(scope.row)" />
              </el-tooltip>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <el-dialog title="提醒记录" :visible.sync="notificationDialog" width="820px" append-to-body>
      <el-table v-loading="notificationLoading" :data="notifications" border empty-text="暂无提醒记录">
        <el-table-column label="提交时间" prop="createTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.createTime) }}</template></el-table-column>
        <el-table-column label="提醒类型" width="110"><template slot-scope="scope">{{ reminderSceneLabel(scope.row.sceneCode) }}</template></el-table-column>
        <el-table-column label="站内通知" min-width="210" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.appPushSuccess ? scope.row.appPushContent : '提交失败' }}</template></el-table-column>
        <el-table-column label="短信" width="120"><template slot-scope="scope">{{ smsLabel(scope.row) }}</template></el-table-column>
        <el-table-column label="结果" width="110"><template slot-scope="scope">{{ dispatchStatusLabel(scope.row.dispatchStatus) }}</template></el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script>
import {
  cancelRepaymentOverdue,
  listRepaymentOrderPeriods,
  listRepaymentNotifications,
  listRepaymentReminders,
  markRepaymentOverdue,
  sendRepaymentDueReminder,
  sendRepaymentReminder,
  updateRepaymentRecipient
} from '@/api/dist/repaymentReminder'
import { checkPermi } from '@/utils/permission'

export default {
  name: 'RepaymentReminder',
  data() {
    return {
      loading: false,
      rows: [],
      total: 0,
      dueDateRange: [],
      busyIds: [],
      notificationDialog: false,
      notificationLoading: false,
      notifications: [],
      periodDrawerVisible: false,
      periodLoading: false,
      periodRows: [],
      selectedOrder: null,
      query: { pageNum: 1, pageSize: 20, orderNo: '', customerName: '', repaymentRecipientType: 'company', status: 'active' }
    }
  },
  computed: {
    canEditRecipient() { return checkPermi(['dist:repaymentReminder:policy']) }
  },
  created() { this.loadRows() },
  methods: {
    async loadRows() {
      this.loading = true
      try {
        const params = { ...this.query, dueDateStart: this.dueDateRange[0], dueDateEnd: this.dueDateRange[1] }
        const response = await listRepaymentReminders(params)
        this.rows = response.data?.records || []
        this.total = Number(response.data?.total || 0)
      } finally { this.loading = false }
    },
    handleQuery() { this.query.pageNum = 1; this.loadRows() },
    resetQuery() {
      this.query = { pageNum: 1, pageSize: 20, orderNo: '', customerName: '', repaymentRecipientType: 'company', status: 'active' }
      this.dueDateRange = []
      this.loadRows()
    },
    async changeRecipient(row, value) {
      if (value === row.repaymentRecipientType) return
      const label = this.recipientLabel(value)
      try {
        await this.$confirm(`确认将该贷款的还款对象改为“${label}”吗？此设置会影响逾期操作和客户页面提示。`, '修改还款对象', { type: 'warning' })
      } catch (error) { return }
      await this.runRowAction(row, () => updateRepaymentRecipient(row.financeCaseId, { repaymentRecipientType: value }), '还款对象已更新')
    },
    async toggleOverdue(row, enabled) {
      const title = enabled ? '标记逾期' : '解除逾期'
      const prompt = enabled ? '请输入人工确认逾期的原因' : '请输入解除逾期的原因'
      let reason
      try {
        const result = await this.$prompt(prompt, title, { inputValidator: value => Boolean(String(value || '').trim()) || '必须填写原因', inputErrorMessage: '必须填写原因' })
        reason = result.value.trim()
      } catch (error) { return }
      const request = { requestId: this.requestId(), reason, version: row.version }
      await this.runRowAction(row, () => enabled
        ? markRepaymentOverdue(row.repaymentRecordId, request)
        : cancelRepaymentOverdue(row.repaymentRecordId, request), enabled ? '已标记逾期并提交通知' : '已解除逾期')
    },
    async remind(row) {
      const beforeDue = row.status === 'unpaid'
      const title = beforeDue ? '发送到期提醒' : '再次提醒'
      const prompt = beforeDue ? '客户尚未逾期，请输入本次到期提醒的原因' : '请输入本次再次提醒的原因'
      let reason
      try {
        const result = await this.$prompt(prompt, title, { inputValidator: value => Boolean(String(value || '').trim()) || '必须填写原因' })
        reason = result.value.trim()
      } catch (error) { return }
      const request = { requestId: this.requestId(), reason, version: row.version }
      await this.runRowAction(row, () => beforeDue
        ? sendRepaymentDueReminder(row.repaymentRecordId, request)
        : sendRepaymentReminder(row.repaymentRecordId, request), beforeDue ? '到期提醒已提交' : '提醒已提交')
    },
    async runRowAction(row, action, message) {
      this.busyIds.push(row.repaymentRecordId)
      try {
        await action()
        this.$message.success(message)
        await this.loadRows()
        await this.refreshPeriodsIfOpen(row.financeCaseId)
      } finally {
        this.busyIds = this.busyIds.filter(id => id !== row.repaymentRecordId)
      }
    },
    async showPeriods(row) {
      this.selectedOrder = row
      this.periodDrawerVisible = true
      await this.loadPeriods(row.financeCaseId)
    },
    async refreshPeriodsIfOpen(financeCaseId) {
      if (this.periodDrawerVisible && this.selectedOrder && this.selectedOrder.financeCaseId === financeCaseId) {
        await this.loadPeriods(financeCaseId)
      }
    },
    async loadPeriods(financeCaseId) {
      this.periodLoading = true
      try { this.periodRows = (await listRepaymentOrderPeriods(financeCaseId)).data || [] } finally { this.periodLoading = false }
    },
    async showNotifications(row) {
      this.notificationDialog = true
      this.notificationLoading = true
      try { this.notifications = (await listRepaymentNotifications(row.repaymentRecordId)).data || [] } finally { this.notificationLoading = false }
    },
    overdueDisabledReason(row) {
      if (!checkPermi(['dist:repaymentReminder:overdue'])) return '无逾期操作权限'
      if (row.status === 'overdue') return ''
      if (row.repaymentRecipientType !== 'company') return '银行还款由客户与银行核对，后台不标记逾期'
      if (row.status === 'paid') return '该期次已登记到账'
      if (row.status === 'closed') return '该期次已关闭'
      if (row.status !== 'unpaid') return '当前状态不能标记逾期'
      if (!row.dueDate || row.dueDate > this.today()) return '当前期次尚未到期'
      if (row.dueDate === this.today()) return '今日为应还日，明日仍未到账后方可标记逾期'
      if (!['funded', 'repaying'].includes(row.financeCaseStatus)) return '贷款未处于还款中或已经结清'
      return ''
    },
    reminderDisabledReason(row) {
      if (!checkPermi(['dist:repaymentReminder:remind'])) return '无发送提醒权限'
      if (row.repaymentRecipientType !== 'company') return '银行还款由客户与银行核对，后台不发送还款提醒'
      if (!['funded', 'repaying'].includes(row.financeCaseStatus)) return '贷款未处于还款中或已经结清'
      if (row.status === 'overdue') return ''
      if (row.status === 'paid') return '该期次已登记到账'
      if (row.status === 'closed') return '该期次已关闭'
      if (row.status !== 'unpaid') return '当前状态不能发送提醒'
      if (!row.dueDate || row.dueDate < this.today()) return '请先人工标记逾期，标记后会提交首次逾期通知'
      return ''
    },
    isBusy(row) { return this.busyIds.includes(row.repaymentRecordId) },
    requestId() { return `repay-${Date.now()}-${Math.random().toString(36).slice(2, 10)}` },
    today() { const date = new Date(); return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}` },
    vehicleName(row) { return [row.modelName, row.variantName].filter(Boolean).join(' ') || '-' },
    recipientLabel(value) { return value === 'company' ? '还公司' : '还银行' },
    statusMeta(value) { return ({ unpaid: { label: '待还', type: 'warning' }, overdue: { label: '已逾期', type: 'danger' }, paid: { label: '已还', type: 'success' }, closed: { label: '已关闭', type: 'info' } })[value] || { label: value || '-', type: 'info' } },
    attentionMeta(value) {
      return ({
        overdue: { label: '已逾期', type: 'danger' },
        pending_overdue: { label: '前序未还，待确认', type: 'warning' },
        due_today: { label: '今日应还', type: 'primary' },
        upcoming: { label: '下一期未到期', type: 'info' },
        paid: { label: '已还', type: 'success' },
        closed: { label: '已关闭', type: 'info' }
      })[value] || { label: '-', type: 'info' }
    },
    dueHint(row) {
      if (row.attentionType === 'upcoming' && Number(row.daysUntilDue) > 0) return `距离应还还有 ${row.daysUntilDue} 天`
      return ''
    },
    reminderButtonLabel(row) {
      return row.status === 'overdue' ? '再次提醒' : '发送到期提醒'
    },
    reminderSceneLabel(sceneCode) {
      return sceneCode === 'repayment_due_reminder' ? '到期提醒' : sceneCode === 'repayment_overdue' ? '逾期提醒' : '-'
    },
    repaymentSummary(row) {
      const overdue = Number(row.overduePeriodCount || 0)
      const pending = Number(row.pendingOverduePeriodCount || 0)
      const remaining = Number(row.remainingUnpaidPeriodCount || 0)
      if (overdue > 0) return `${overdue} 期已逾期 / 共 ${remaining} 期待还`
      if (pending > 0) return `${pending} 期待确认逾期 / 共 ${remaining} 期待还`
      return `共 ${remaining} 期待还`
    },
    money(value) { return `¥${(Number(value || 0) / 100).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}` },
    dispatchStatusLabel(value) { return ({ success: '发送成功', partial_success: '部分成功', failed: '发送失败', skipped: '已跳过', processing: '发送中' })[value] || '-' },
    dispatchLabel(row) { return `${this.dispatchStatusLabel(row.lastDispatchStatus)} · ${row.lastSmsAttempted ? (row.lastSmsSuccess ? '短信成功' : '短信失败') : '短信未启用'}` },
    smsLabel(row) { return row.smsAttempted ? (row.smsSuccess ? '发送成功' : `发送失败${row.smsMessage ? `：${row.smsMessage}` : ''}`) : '未启用' }
  }
}
</script>

<style scoped>
.query-form { margin-bottom: 4px; }
.scope-alert { margin-bottom: 16px; }
.cell-primary { color: #303133; line-height: 20px; font-weight: 600; }
.cell-secondary, .channel-status { margin-top: 2px; color: #909399; font-size: 12px; line-height: 18px; }
.switch-wrap { display: inline-flex; padding: 4px; }
.action-button-wrap { display: inline-flex; }
.text-danger { color: #f56c6c; }
.period-drawer { padding: 20px; height: 100%; box-sizing: border-box; overflow: auto; }
.drawer-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.drawer-title { color: #303133; font-size: 16px; line-height: 24px; font-weight: 600; }
.repayment-reminder-page ::v-deep .el-table td { padding: 8px 0; }
.repayment-reminder-page ::v-deep .el-button--text[disabled] { color: #c0c4cc; }
</style>

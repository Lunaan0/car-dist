<template>
  <div class="app-container">
    <el-row :gutter="16" class="summary-row">
      <el-col v-for="item in cards" :key="item.label" :xs="12" :sm="8" :md="4"><div class="summary-card"><div>{{ item.label }}</div><strong>{{ item.value }}</strong></div></el-col>
    </el-row>
    <el-alert :title="overview.cashCaliberRemark" type="info" :closable="false" show-icon class="mb16" />
    <el-tabs v-model="activeTab" @tab-click="loadCurrentTab">
      <el-tab-pane label="现金台账" name="ledger">
        <el-form :inline="true" :model="query" size="small">
          <el-form-item label="账目"><el-select v-model="query.ledgerType" clearable placeholder="全部"><el-option label="常规佣金" value="commission" /><el-option label="交付服务费" value="delivery_service_fee" /></el-select></el-form-item>
          <el-form-item label="状态"><el-select v-model="query.ledgerStatus" clearable placeholder="全部"><el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="loadLedgers">查询</el-button><el-button icon="el-icon-refresh" @click="reset">重置</el-button></el-form-item>
          <el-form-item><el-button v-hasPermi="['dist:finance:settlement:add']" type="success" :disabled="!selected.length" @click="createSettlement">创建结算单</el-button><el-button v-hasPermi="['dist:finance:withdrawal:add']" type="warning" :disabled="!selected.length" @click="createWithdrawal">创建提现申请</el-button></el-form-item>
        </el-form>
        <el-table v-loading="loading" :data="ledgers" @selection-change="selected = $event"><el-table-column type="selection" width="50" /><el-table-column label="台账编号" prop="ledgerNo" min-width="180" /><el-table-column label="账目" prop="ledgerType" :formatter="formatType" width="120" /><el-table-column label="归属人" prop="beneficiaryName" /><el-table-column label="来源单号" prop="sourceNo" min-width="140" /><el-table-column label="金额" prop="amountCents" :formatter="formatCents" align="right" /><el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" /><el-table-column label="发生时间" prop="occurredTime" width="170" /></el-table>
        <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadLedgers" />
      </el-tab-pane>
      <el-tab-pane label="结算单" name="settlement"><el-table v-loading="settlementLoading" :data="settlements"><el-table-column label="结算单号" prop="settlementNo" min-width="180" /><el-table-column label="结算对象" prop="beneficiaryName" /><el-table-column label="金额" prop="totalAmountCents" :formatter="formatCents" align="right" /><el-table-column label="状态" prop="settlementStatus" /><el-table-column label="操作" width="180"><template slot-scope="scope"><el-button v-if="scope.row.settlementStatus === 'draft'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="auditSettlement(scope.row, 'confirm')">确认</el-button><el-button v-if="scope.row.settlementStatus === 'confirmed'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="auditSettlement(scope.row, 'pay')">登记结算</el-button><el-button v-if="scope.row.settlementStatus !== 'paid' && scope.row.settlementStatus !== 'cancelled'" v-hasPermi="['dist:finance:settlement:audit']" type="text" class="danger" @click="auditSettlement(scope.row, 'cancel')">取消</el-button></template></el-table-column></el-table></el-tab-pane>
      <el-tab-pane label="提现审核" name="withdrawal">
        <el-form ref="withdrawalQueryForm" :inline="true" :model="withdrawalQuery" size="small" class="query-form">
          <el-form-item label="申请单号" prop="withdrawalNo"><el-input v-model.trim="withdrawalQuery.withdrawalNo" clearable placeholder="请输入申请单号" @keyup.enter.native="handleWithdrawalQuery" /></el-form-item>
          <el-form-item label="申请人" prop="applicantName"><el-input v-model.trim="withdrawalQuery.applicantName" clearable placeholder="请输入申请人姓名" @keyup.enter.native="handleWithdrawalQuery" /></el-form-item>
          <el-form-item label="状态" prop="auditStatus"><el-select v-model="withdrawalQuery.auditStatus" clearable placeholder="全部状态"><el-option v-for="item in withdrawalStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleWithdrawalQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetWithdrawalQuery">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="withdrawalLoading" :data="withdrawals" border stripe empty-text="暂无提现申请">
          <el-table-column label="申请单号" prop="withdrawalNo" min-width="205" show-overflow-tooltip />
          <el-table-column label="申请人" prop="applicantName" min-width="110" show-overflow-tooltip />
          <el-table-column label="收款账户" min-width="175" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.bankName || '-' }}</div><span class="table-subtext">{{ scope.row.cardHolder || '-' }}</span></template></el-table-column>
          <el-table-column label="申请金额" prop="applyAmountCents" :formatter="formatCents" align="right" width="120" />
          <el-table-column label="申请时间" prop="createTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template></el-table-column>
          <el-table-column label="状态" prop="auditStatus" width="105" align="center"><template slot-scope="scope"><el-tag size="small" :type="withdrawalStatusMeta(scope.row.auditStatus).type">{{ withdrawalStatusMeta(scope.row.auditStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="处理信息" min-width="155" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.paidBy || scope.row.auditBy || '-' }}</div><span class="table-subtext">{{ parseTime(scope.row.paidTime || scope.row.auditTime) || '尚未处理' }}</span></template></el-table-column>
          <el-table-column label="备注/付款凭证" min-width="180" show-overflow-tooltip><template slot-scope="scope"><template v-if="scope.row.auditStatus === 'paid'"><div>{{ scope.row.paymentVoucherNo || '-' }}</div><span class="table-subtext">{{ paymentChannelLabel(scope.row.paymentChannel) }}</span></template><template v-else>{{ scope.row.auditRemark || '-' }}</template></template></el-table-column>
          <el-table-column label="操作" width="180" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-check" @click="auditWithdrawal(scope.row, 'approve')">通过</el-button><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-close" class="danger" @click="auditWithdrawal(scope.row, 'reject')">驳回</el-button><el-button v-if="scope.row.auditStatus === 'approved'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-wallet" @click="auditWithdrawal(scope.row, 'pay')">登记付款</el-button><span v-if="!['pending', 'approved'].includes(scope.row.auditStatus)" class="table-subtext">已处理</span></template></el-table-column>
        </el-table>
        <pagination v-show="withdrawalTotal > 0" :total="withdrawalTotal" :page.sync="withdrawalQuery.pageNum" :limit.sync="withdrawalQuery.pageSize" @pagination="loadWithdrawals" />
      </el-tab-pane>
    </el-tabs>
    <el-dialog title="登记提现付款" :visible.sync="paymentDialogVisible" width="480px" append-to-body @closed="resetPaymentForm">
      <el-alert :title="`申请单号：${paymentForm.withdrawalNo || '-'}`" type="info" :closable="false" show-icon class="mb16" />
      <el-form ref="paymentForm" :model="paymentForm" :rules="paymentRules" label-width="100px">
        <el-form-item label="付款凭证号" prop="paymentVoucherNo"><el-input v-model.trim="paymentForm.paymentVoucherNo" maxlength="64" show-word-limit clearable placeholder="请输入银行流水号或支付交易号" /></el-form-item>
        <el-form-item label="付款渠道" prop="paymentChannel"><el-select v-model="paymentForm.paymentChannel" filterable allow-create clearable placeholder="请选择或输入付款渠道" style="width:100%"><el-option v-for="item in paymentChannels" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="paymentDialogVisible = false">取消</el-button><el-button type="primary" :loading="paymentSubmitting" @click="submitWithdrawalPayment">确认付款</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { auditFinanceSettlement, auditFinanceWithdrawal, createFinanceSettlement, createFinanceWithdrawal, getFinanceOverview, listFinanceLedgers, listFinanceSettlements, listFinanceWithdrawals } from '@/api/dist/financeCenter'
export default {
  name: 'DistFinanceCenter',
  data() { return { activeTab: 'ledger', overview: {}, ledgers: [], settlements: [], withdrawals: [], selected: [], loading: false, settlementLoading: false, withdrawalLoading: false, paymentDialogVisible: false, paymentSubmitting: false, total: 0, withdrawalTotal: 0, query: { pageNum: 1, pageSize: 20 }, withdrawalQuery: { pageNum: 1, pageSize: 20, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }, paymentForm: { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' }, paymentRules: { paymentVoucherNo: [{ required: true, message: '请输入付款凭证号', trigger: 'blur' }, { max: 64, message: '付款凭证号不能超过64个字符', trigger: 'blur' }], paymentChannel: [{ max: 32, message: '付款渠道不能超过32个字符', trigger: 'change' }] }, paymentChannels: [{ label: '银行转账', value: 'bank_transfer' }, { label: '微信支付', value: 'wechat_pay' }, { label: '支付宝', value: 'alipay' }, { label: '其他', value: 'other' }], statuses: [{ label: '待入账', value: 'pending' }, { label: '可结算', value: 'available' }, { label: '结算中', value: 'settling' }, { label: '已结算', value: 'settled' }, { label: '提现中', value: 'withdrawing' }, { label: '已提现', value: 'withdrawn' }, { label: '已冲正', value: 'reversed' }], withdrawalStatuses: [{ label: '待审核', value: 'pending', type: 'warning' }, { label: '已通过', value: 'approved', type: 'primary' }, { label: '已驳回', value: 'rejected', type: 'danger' }, { label: '已付款', value: 'paid', type: 'success' }, { label: '已取消', value: 'cancelled', type: 'info' }] } },
  computed: { cards() { return [{ label: '全网营收', value: this.yuan(this.overview.totalRevenueYuan) }, { label: '现金支出', value: this.yuan(this.overview.cashExpenseYuan) }, { label: '现金净营收', value: this.yuan(this.overview.cashNetRevenueYuan) }, { label: '可结算', value: this.money(this.overview.availableAmountCents) }, { label: '结算中', value: this.money(this.overview.settlingAmountCents) }, { label: '待审核提现', value: this.overview.pendingWithdrawalCount || 0 }] } },
  created() { this.loadOverview(); this.loadLedgers() },
  methods: {
    money(value) { return `¥${((value || 0) / 100).toFixed(2)}` }, yuan(value) { return `¥${Number(value || 0).toFixed(2)}` }, formatCents(row, col, value) { return this.money(value) }, formatType(row, col, value) { return value === 'commission' ? '常规佣金' : value === 'delivery_service_fee' ? '交付服务费' : value }, formatStatus(row, col, value) { const item = this.statuses.find(s => s.value === value); return item ? item.label : value }, withdrawalStatusMeta(value) { return this.withdrawalStatuses.find(item => item.value === value) || { label: value || '未知', type: 'info' } }, paymentChannelLabel(value) { const item = this.paymentChannels.find(channel => channel.value === value); return item ? item.label : value || '-' },
    loadOverview() { getFinanceOverview().then(res => { this.overview = res.data || {} }) },
    loadLedgers() { this.loading = true; listFinanceLedgers(this.query).then(res => { const page = res.data || {}; this.ledgers = page.records || []; this.total = Number(page.total || 0) }).finally(() => { this.loading = false }) },
    loadSettlements() { this.settlementLoading = true; listFinanceSettlements({ pageNum: 1, pageSize: 100 }).then(res => { this.settlements = (res.data || {}).records || [] }).finally(() => { this.settlementLoading = false }) },
    loadWithdrawals() { this.withdrawalLoading = true; listFinanceWithdrawals(this.withdrawalQuery).then(res => { const page = res.data || {}; this.withdrawals = page.records || []; this.withdrawalTotal = Number(page.total || 0) }).finally(() => { this.withdrawalLoading = false }) },
    handleWithdrawalQuery() { this.withdrawalQuery.pageNum = 1; this.loadWithdrawals() },
    resetWithdrawalQuery() { this.$refs.withdrawalQueryForm && this.$refs.withdrawalQueryForm.resetFields(); this.withdrawalQuery = { pageNum: 1, pageSize: 20, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }; this.loadWithdrawals() },
    loadCurrentTab() { if (this.activeTab === 'settlement') this.loadSettlements(); else if (this.activeTab === 'withdrawal') this.loadWithdrawals() },
    reset() { this.query = { pageNum: 1, pageSize: 20 }; this.loadLedgers() },
    createSettlement() { if (this.selected.some(item => item.ledgerStatus !== 'available')) return this.$modal.msgError('结算单只能选择可结算台账'); createFinanceSettlement({ ledgerIds: this.selected.map(item => item.id) }).then(() => { this.$modal.msgSuccess('结算单已创建'); this.refresh(); this.activeTab = 'settlement'; this.loadSettlements() }) },
    createWithdrawal() { const rows = this.selected; if (rows.some(item => item.ledgerStatus !== 'available') || new Set(rows.map(item => item.beneficiaryUserId)).size !== 1) return this.$modal.msgError('提现只能选择同一申请人的可结算台账'); createFinanceWithdrawal({ applicantUserId: rows[0].beneficiaryUserId, applyAmountCents: rows.reduce((sum, item) => sum + Number(item.amountCents || 0), 0), ledgerIds: rows.map(item => item.id) }).then(() => { this.$modal.msgSuccess('提现申请已创建'); this.refresh(); this.activeTab = 'withdrawal'; this.loadWithdrawals() }) },
    auditSettlement(row, action) { auditFinanceSettlement(row.id, { action }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadSettlements() }) },
    auditWithdrawal(row, action) {
      const submit = remark => auditFinanceWithdrawal(row.id, { action, remark }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadWithdrawals() })
      if (action === 'pay') { this.openPaymentDialog(row); return }
      if (action !== 'reject') { submit(); return }
      this.$prompt(`确认驳回申请单 ${row.withdrawalNo}？请填写驳回原因。`, '驳回提现申请', {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '请输入驳回原因',
        inputValidator: value => {
          const reason = (value || '').trim()
          if (!reason) return '驳回原因不能为空'
          if (reason.length > 500) return '驳回原因不能超过500个字符'
          return true
        },
        closeOnClickModal: false
      }).then(({ value }) => submit(value.trim())).catch(() => {})
    },
    openPaymentDialog(row) { this.paymentForm = { id: row.id, withdrawalNo: row.withdrawalNo, paymentVoucherNo: '', paymentChannel: '' }; this.paymentDialogVisible = true; this.$nextTick(() => this.$refs.paymentForm && this.$refs.paymentForm.clearValidate()) },
    resetPaymentForm() { this.paymentForm = { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' }; this.paymentSubmitting = false; this.$refs.paymentForm && this.$refs.paymentForm.clearValidate() },
    submitWithdrawalPayment() { this.$refs.paymentForm.validate(valid => { if (!valid || this.paymentSubmitting) return; this.paymentSubmitting = true; const data = { action: 'pay', paymentVoucherNo: this.paymentForm.paymentVoucherNo.trim(), paymentChannel: this.paymentForm.paymentChannel || undefined }; auditFinanceWithdrawal(this.paymentForm.id, data).then(() => { this.$modal.msgSuccess('付款登记成功'); this.paymentDialogVisible = false; this.refresh(); this.loadWithdrawals() }).finally(() => { this.paymentSubmitting = false }) }) },
    refresh() { this.loadOverview(); this.loadLedgers() }
  }
}
</script>
<style scoped>.summary-row{margin-bottom:16px}.summary-card{min-height:76px;padding:14px;border:1px solid #dcdfe6;border-radius:4px}.summary-card strong{display:block;margin-top:10px;font-size:21px}.mb16{margin-bottom:16px}.query-form{padding:14px 14px 0;margin-bottom:14px;background:#f8f9fb;border:1px solid #ebeef5}.query-form .el-input{width:210px}.query-form .el-select{width:160px}.table-subtext{color:#909399;font-size:12px;line-height:20px}.danger{color:#f56c6c}</style>

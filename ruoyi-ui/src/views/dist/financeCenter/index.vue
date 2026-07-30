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
      <el-tab-pane label="提现审核" name="withdrawal"><el-table v-loading="withdrawalLoading" :data="withdrawals"><el-table-column label="申请单号" prop="withdrawalNo" min-width="180" /><el-table-column label="申请人" prop="applicantName" /><el-table-column label="申请金额" prop="applyAmountCents" :formatter="formatCents" align="right" /><el-table-column label="状态" prop="auditStatus" /><el-table-column label="操作" width="180"><template slot-scope="scope"><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" @click="auditWithdrawal(scope.row, 'approve')">通过</el-button><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" class="danger" @click="auditWithdrawal(scope.row, 'reject')">驳回</el-button><el-button v-if="scope.row.auditStatus === 'approved'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" @click="auditWithdrawal(scope.row, 'pay')">登记付款</el-button></template></el-table-column></el-table></el-tab-pane>
    </el-tabs>
  </div>
</template>

<script>
import { auditFinanceSettlement, auditFinanceWithdrawal, createFinanceSettlement, createFinanceWithdrawal, getFinanceOverview, listFinanceLedgers, listFinanceSettlements, listFinanceWithdrawals } from '@/api/dist/financeCenter'
export default {
  name: 'DistFinanceCenter',
  data() { return { activeTab: 'ledger', overview: {}, ledgers: [], settlements: [], withdrawals: [], selected: [], loading: false, settlementLoading: false, withdrawalLoading: false, total: 0, query: { pageNum: 1, pageSize: 20 }, statuses: [{ label: '待入账', value: 'pending' }, { label: '可结算', value: 'available' }, { label: '结算中', value: 'settling' }, { label: '已结算', value: 'settled' }, { label: '提现中', value: 'withdrawing' }, { label: '已提现', value: 'withdrawn' }, { label: '已冲正', value: 'reversed' }] } },
  computed: { cards() { return [{ label: '全网营收', value: this.yuan(this.overview.totalRevenueYuan) }, { label: '现金支出', value: this.yuan(this.overview.cashExpenseYuan) }, { label: '现金净营收', value: this.yuan(this.overview.cashNetRevenueYuan) }, { label: '可结算', value: this.money(this.overview.availableAmountCents) }, { label: '结算中', value: this.money(this.overview.settlingAmountCents) }, { label: '待审核提现', value: this.overview.pendingWithdrawalCount || 0 }] } },
  created() { this.loadOverview(); this.loadLedgers() },
  methods: {
    money(value) { return `¥${((value || 0) / 100).toFixed(2)}` }, yuan(value) { return `¥${Number(value || 0).toFixed(2)}` }, formatCents(row, col, value) { return this.money(value) }, formatType(row, col, value) { return value === 'commission' ? '常规佣金' : value === 'delivery_service_fee' ? '交付服务费' : value }, formatStatus(row, col, value) { const item = this.statuses.find(s => s.value === value); return item ? item.label : value },
    loadOverview() { getFinanceOverview().then(res => { this.overview = res.data || {} }) },
    loadLedgers() { this.loading = true; listFinanceLedgers(this.query).then(res => { const page = res.data || {}; this.ledgers = page.records || []; this.total = Number(page.total || 0) }).finally(() => { this.loading = false }) },
    loadSettlements() { this.settlementLoading = true; listFinanceSettlements({ pageNum: 1, pageSize: 100 }).then(res => { this.settlements = (res.data || {}).records || [] }).finally(() => { this.settlementLoading = false }) },
    loadWithdrawals() { this.withdrawalLoading = true; listFinanceWithdrawals({ pageNum: 1, pageSize: 100 }).then(res => { this.withdrawals = (res.data || {}).records || [] }).finally(() => { this.withdrawalLoading = false }) },
    loadCurrentTab() { if (this.activeTab === 'settlement') this.loadSettlements(); else if (this.activeTab === 'withdrawal') this.loadWithdrawals() },
    reset() { this.query = { pageNum: 1, pageSize: 20 }; this.loadLedgers() },
    createSettlement() { if (this.selected.some(item => item.ledgerStatus !== 'available')) return this.$modal.msgError('结算单只能选择可结算台账'); createFinanceSettlement({ ledgerIds: this.selected.map(item => item.id) }).then(() => { this.$modal.msgSuccess('结算单已创建'); this.refresh(); this.activeTab = 'settlement'; this.loadSettlements() }) },
    createWithdrawal() { const rows = this.selected; if (rows.some(item => item.ledgerStatus !== 'settled') || new Set(rows.map(item => item.beneficiaryUserId)).size !== 1) return this.$modal.msgError('提现只能选择同一申请人的已结算台账'); createFinanceWithdrawal({ applicantUserId: rows[0].beneficiaryUserId, applyAmountCents: rows.reduce((sum, item) => sum + Number(item.amountCents || 0), 0), ledgerIds: rows.map(item => item.id) }).then(() => { this.$modal.msgSuccess('提现申请已创建'); this.refresh(); this.activeTab = 'withdrawal'; this.loadWithdrawals() }) },
    auditSettlement(row, action) { auditFinanceSettlement(row.id, { action }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadSettlements() }) }, auditWithdrawal(row, action) { auditFinanceWithdrawal(row.id, { action }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadWithdrawals() }) }, refresh() { this.loadOverview(); this.loadLedgers() }
  }
}
</script>
<style scoped>.summary-row{margin-bottom:16px}.summary-card{min-height:76px;padding:14px;border:1px solid #dcdfe6;border-radius:4px}.summary-card strong{display:block;margin-top:10px;font-size:21px}.mb16{margin-bottom:16px}.danger{color:#f56c6c}</style>

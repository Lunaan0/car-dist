<template>
  <section class="team-dividend">
    <el-alert title="团队收益仅作参考，确认分红后实际到账金额才可提现。所有筛选条件均可留空。" type="info" :closable="false" show-icon />
    <el-tabs v-model="tab" @tab-click="loadTab">
      <el-tab-pane label="团队收益与结算" name="orders">
        <el-form :inline="true" :model="filters" size="small" @submit.native.prevent="search">
          <el-form-item label="收益生效时间"><el-date-picker v-model="dates" type="datetimerange" value-format="yyyy-MM-ddTHH:mm:ss" start-placeholder="开始（含）" end-placeholder="结束（不含）" /></el-form-item>
          <el-form-item label="代理名称"><el-input v-model.trim="filters.beneficiaryName" clearable placeholder="请输入代理名称" /></el-form-item>
          <el-form-item label="代理角色"><el-select v-model="filters.roleLevel" clearable><el-option v-for="(label, key) in roles" :key="key" :label="label" :value="key" /></el-select></el-form-item>
          <el-form-item label="订单类型"><el-select v-model="filters.sourceType" clearable><el-option v-for="(label, key) in sources" :key="key" :label="label" :value="key" /></el-select></el-form-item>
          <el-form-item label="门店名称"><el-input v-model.trim="filters.storeName" clearable placeholder="请输入门店名称" /></el-form-item>
          <el-form-item label="结算状态"><el-select v-model="filters.allocationStatus" clearable><el-option v-for="(label,key) in statuses" :key="key" :label="label" :value="key" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" :loading="loading" @click="search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
        </el-form>
        <div class="metrics">
          <div><span>总订单 / 订单金额</span><strong>{{ stats.orderCount || 0 }} 笔 / {{ money(stats.orderAmountCents) }}</strong></div>
          <div><span>参考团队收益</span><strong>{{ money(stats.referenceAmountCents) }}</strong></div>
          <div><span>待结算参考额</span><strong>{{ money(stats.pendingAmountCents) }}</strong></div>
          <div><span>关联批次已结算实际额</span><strong>{{ money(stats.settledAmountCents) }}</strong></div>
        </div>
        <p class="hint">已结算实际额按关联代理批次汇总；批次实际金额不拆分回单笔订单。</p>
        <div class="counts"><el-tag v-for="(label,key) in sources" :key="key">{{ label }} {{ (stats.orderCounts || {})[key] || 0 }} 笔</el-tag></div>
        <div class="actions"><el-button type="primary" :disabled="!selected.length || busy" :loading="busy" @click="preview(false)">结算已勾选 {{ selected.length }} 笔收益</el-button><el-button :disabled="busy" @click="preview(true)">结算全部筛选结果</el-button></div>
        <el-table ref="orders" v-loading="loading" :data="rows" border row-key="id" @selection-change="selected = $event">
          <el-table-column type="selection" width="50" :selectable="selectable" />
          <el-table-column label="订单号" prop="orderNo" min-width="170" />
          <el-table-column label="类型" min-width="85"><template slot-scope="s">{{ sourceLabel(s.row.sourceType) }}</template></el-table-column>
          <el-table-column label="代理" prop="beneficiaryName" min-width="95" />
          <el-table-column label="角色" width="85"><template slot-scope="s">{{ roles[s.row.roleLevel] || s.row.roleLevel }}</template></el-table-column>
          <el-table-column label="门店名称" prop="storeName" min-width="150" show-overflow-tooltip />
          <el-table-column label="订单金额" min-width="110"><template slot-scope="s">{{ money(s.row.orderAmountCents) }}</template></el-table-column>
          <el-table-column label="参考分红" min-width="110"><template slot-scope="s">{{ money(s.row.adjustedAmountCents) }}</template></el-table-column>
          <el-table-column label="状态" min-width="110"><template slot-scope="s">{{ s.row.sourceEligible ? statuses[s.row.allocationStatus] : '来源异常 / 未生效' }}</template></el-table-column>
        </el-table>
        <pagination v-show="total > 0" :total="total" :page.sync="pageNum" :limit.sync="pageSize" @pagination="loadOrders" />
      </el-tab-pane>
      <el-tab-pane label="历史分红批次" name="history">
        <el-table v-loading="loading" :data="history" border>
          <el-table-column label="批次编号" prop="batchNo" min-width="200" />
          <el-table-column label="收益条数" prop="allocationCount" width="90" />
          <el-table-column label="参考额" min-width="100"><template slot-scope="s">{{ money(s.row.referenceAmountCents == null ? s.row.grossAmountCents : s.row.referenceAmountCents) }}</template></el-table-column>
          <el-table-column label="税后入账" min-width="100"><template slot-scope="s">{{ money(s.row.netAmountCents) }}</template></el-table-column>
          <el-table-column label="结算人员" prop="settledBy" width="110" />
          <el-table-column label="结算时间" prop="settledTime" min-width="160" />
          <el-table-column label="状态" width="90"><template slot-scope="s">{{ batchStatus(s.row.batchStatus) }}</template></el-table-column>
          <el-table-column label="操作" width="100"><template slot-scope="s"><el-button type="text" @click="openBatch(s.row.id)">查看 / 处理</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="historyTotal > 0" :total="historyTotal" :page.sync="historyPage" :limit.sync="historySize" @pagination="loadHistory" />
      </el-tab-pane>
      <el-tab-pane label="退款追偿" name="recoveries">
        <el-alert title="退款不自动确定追偿金额。确认后仅从未被提现占用的分红资金扣回，不足部分等待后续分红抵扣。" :closable="false" />
        <el-table v-loading="loading" :data="recoveries" border>
          <el-table-column label="订单" prop="order_no" min-width="170" /><el-table-column label="代理" prop="beneficiary_name" />
          <el-table-column label="原批次" prop="batch_no" min-width="170" />
          <el-table-column label="确认追偿"><template slot-scope="s">{{ s.row.amount_cents == null ? '待确认' : money(s.row.amount_cents) }}</template></el-table-column>
          <el-table-column label="已扣回"><template slot-scope="s">{{ money(s.row.recovered_cents) }}</template></el-table-column>
          <el-table-column label="状态"><template slot-scope="s">{{ recoveryStatus(s.row.recovery_status) }}</template></el-table-column>
          <el-table-column label="操作"><template slot-scope="s"><el-button v-if="s.row.recovery_status === 'pending'" type="text" :disabled="busy" @click="confirmRecovery(s.row)">确认金额</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="recoveryTotal > 0" :total="recoveryTotal" :page.sync="recoveryPage" :limit.sync="recoverySize" @pagination="loadRecoveries" />
      </el-tab-pane>
    </el-tabs>

    <el-dialog title="选单结算预览" :visible.sync="previewVisible" width="min(860px, 94vw)" append-to-body :close-on-click-modal="false">
      <el-alert :title="`已冻结 ${quote.allocationCount || 0} 条收益；创建草稿后可修改每位代理的实际到账金额。`" :closable="false" />
      <el-table :data="quote.items || []"><el-table-column label="代理" prop="beneficiaryName" /><el-table-column label="角色"><template slot-scope="s">{{ roles[s.row.roleLevel] }}</template></el-table-column><el-table-column label="收益条数" prop="allocationCount" /><el-table-column label="参考分红"><template slot-scope="s">{{ money(s.row.referenceAmountCents) }}</template></el-table-column></el-table>
      <span slot="footer"><el-button :disabled="busy" @click="previewVisible = false">取消</el-button><el-button type="primary" :loading="busy" @click="create">创建草稿</el-button></span>
    </el-dialog>
    <el-dialog title="团队分红批次" :visible.sync="detailVisible" width="min(1100px, 96vw)" append-to-body :close-on-click-modal="false">
      <el-alert :title="`${detail.batchNo || ''} · ${batchStatus(detail.batchStatus)} · 实际到账 ${money(detail.netAmountCents)}`" :closable="false" />
      <p class="hint">批次金额先按税前金额核算，再按当月累计规则自动计算扣税；具备核税修正权限的人员可调整扣税金额，最终税后金额写入通用财务台账。旧批次保留原核税口径。</p>
      <el-table :data="detail.items || []" border>
        <el-table-column label="代理" prop="beneficiaryName" /><el-table-column label="角色" width="90"><template slot-scope="s">{{ roles[s.row.roleLevel] }}</template></el-table-column>
        <el-table-column label="参考金额"><template slot-scope="s">{{ money(s.row.referenceAmountCents == null ? s.row.grossAmountCents : s.row.referenceAmountCents) }}</template></el-table-column>
        <el-table-column label="税前金额（元）" min-width="170"><template slot-scope="s"><el-input-number v-if="editable" v-model="s.row.actualYuan" :min="0" :max="10000000000" :precision="2" :controls="false" /><span v-else>{{ money(s.row.grossAmountCents) }}</span></template></el-table-column>
        <el-table-column label="扣税金额（元）" min-width="170"><template slot-scope="s"><el-input-number v-if="editable && canTax" v-model="s.row.taxYuan" :min="0" :max="10000000000" :precision="2" :controls="false" /><span v-else>{{ money(s.row.finalTaxCents) }}</span></template></el-table-column>
      </el-table>
      <el-form v-if="editable" label-width="110px" class="reason"><el-form-item label="调整 / 取消原因"><el-input v-model.trim="reason" type="textarea" maxlength="500" show-word-limit /></el-form-item></el-form>
      <div v-if="editable" class="actions"><el-button :loading="busy" @click="saveAmounts">保存金额</el-button><el-button type="primary" :disabled="amountsDirty || busy" @click="settle">确认入账</el-button><el-button type="danger" plain :disabled="busy" @click="cancel">取消草稿</el-button><span v-if="amountsDirty" class="hint">请先保存金额再确认入账</span></div>
      <el-alert v-if="detail.batchMode !== 'flexible' && detail.batchStatus === 'draft'" title="历史月度草稿继续使用原月度结算入口完成，或先核对后迁移。" :closable="false" />
      <h4>关联订单（仅财务可见）</h4>
      <el-table :data="batchOrders" border><el-table-column label="订单" prop="orderNo" /><el-table-column label="类型"><template slot-scope="s">{{ sourceLabel(s.row.sourceType) }}</template></el-table-column><el-table-column label="门店" prop="storeName" min-width="150" show-overflow-tooltip /><el-table-column label="订单金额"><template slot-scope="s">{{ money(s.row.orderAmountCents) }}</template></el-table-column><el-table-column label="参考分红"><template slot-scope="s">{{ money(s.row.referenceAmountCents) }}</template></el-table-column></el-table>
      <pagination v-show="batchOrderTotal > 0" :total="batchOrderTotal" :page.sync="batchOrderPage" :limit.sync="batchOrderSize" @pagination="loadBatchOrders" />
      <h4>操作记录</h4><el-table :data="detail.audit || []"><el-table-column label="操作"><template slot-scope="s">{{ actionLabel(s.row.action) }}</template></el-table-column><el-table-column label="原因" prop="reason" /><el-table-column label="人员" prop="operatorName" /><el-table-column label="时间" prop="createTime" /></el-table>
    </el-dialog>
  </section>
</template>

<script>
import { teamGet, teamPost } from '@/api/dist/teamDividend'
export default {
  name: 'TeamDividend',
  data() { return {
    tab: 'orders', filters: {}, dates: [], rows: [], selected: [], stats: {}, total: 0, pageNum: 1, pageSize: 20,
    loading: false, busy: false, quote: {}, previewVisible: false, requestId: '', detail: {}, detailVisible: false, reason: '', savedAmounts: '',
    history: [], historyTotal: 0, historyPage: 1, historySize: 20, recoveries: [], recoveryTotal: 0, recoveryPage: 1, recoverySize: 20,
    batchOrders: [], batchOrderTotal: 0, batchOrderPage: 1, batchOrderSize: 20,
    roles: { province: '省代理', city: '市代理', district: '区县代理' },
    sources: { car_order_commission: '购车', insurance_policy_commission: '保险', accessory_order_commission: '配件', rescue_order_commission: '救援', maintenance_order_commission: '维保', charging_order_commission: '充电' },
    statuses: { pending: '待生效', eligible: '待结算', batched: '草稿占用', settled: '已结算', reversed: '已失效' }
  } },
  computed: {
    editable() { return this.detail.batchMode === 'flexible' && this.detail.batchStatus === 'draft' },
    canTax() { const p = this.$store.getters.permissions || []; return p.includes('*:*:*') || p.includes('dist:finance:tax:adjust') },
    amountsDirty() { return this.savedAmounts !== JSON.stringify(this.amounts()) }
  },
  mounted() { this.loadOrders() },
  methods: {
    money(c) { return `¥${(Number(c || 0) / 100).toFixed(2)}` },
    sourceLabel(s) { return this.sources[s || 'car_order_commission'] || s },
    batchStatus(s) { return ({ draft: '待确认', paid: '已入账', cancelled: '已取消' })[s] || s || '' },
    recoveryStatus(s) { return ({ pending: '待财务确认', confirmed: '待扣回', recovered: '已扣回', waived: '无需追偿' })[s] || s },
    // 兼容历史审计记录中的英文动作编码，新记录由后端直接保存中文动作。
    actionLabel(s) { return ({ create: '创建草稿', adjust: '保存金额', settle: '确认入账', cancel: '取消草稿' })[s] || s || '' },
    selectable(r) { return r.sourceEligible && r.allocationStatus === 'eligible' && !r.batchId },
    query() { return { ...this.filters, beginTime: this.dates && this.dates[0], endTime: this.dates && this.dates[1] } },
    async run(fn) { this.busy = true; try { await fn() } catch (e) { if (e !== 'cancel' && e !== 'close' && !e.__alreadyNotified) this.$message.error(e.message || '操作失败，请刷新后重试') } finally { this.busy = false } },
    search() { this.pageNum = 1; this.loadOrders() },
    reset() { this.filters = {}; this.dates = []; this.search() },
    async loadOrders() { this.loading = true; this.selected = []; try { const [r, s] = await Promise.all([teamPost('list', { ...this.query(), pageNum: this.pageNum, pageSize: this.pageSize }), teamPost('statistics', this.query())]); this.rows = r.data.records; this.total = Number(r.data.total); this.stats = s.data } finally { this.loading = false } },
    loadTab() { if (this.tab === 'orders') this.loadOrders(); else if (this.tab === 'history') this.loadHistory(); else this.loadRecoveries() },
    preview(all) { this.run(async () => { const r = await teamPost('preview', { ...this.query(), allocationIds: all ? undefined : this.selected.map(r => r.id) }); this.quote = r.data; this.requestId = `team-${Date.now()}-${Math.random().toString(36).slice(2)}`; this.previewVisible = true }) },
    create() { this.run(async () => { const r = await teamPost('create', { previewToken: this.quote.previewToken, requestId: this.requestId }); this.previewVisible = false; await this.openBatch(r.data); await this.loadOrders() }) },
    async loadHistory() { this.loading = true; try { const r = await teamPost('history', { pageNum: this.historyPage, pageSize: this.historySize }); this.history = r.data.records; this.historyTotal = Number(r.data.total) } finally { this.loading = false } },
    async openBatch(id) { const r = await teamGet(id); this.detail = { ...r.data, items: (r.data.items || []).map(i => ({ ...i, actualYuan: Number(i.actualAmountCents == null ? i.netAmountCents : i.actualAmountCents) / 100, taxYuan: Number(i.finalTaxCents || 0) / 100 })) }; this.savedAmounts = JSON.stringify(this.amounts()); this.reason = ''; this.detailVisible = true; this.batchOrderPage = 1; await this.loadBatchOrders() },
    async loadBatchOrders() { const r = await teamPost(`${this.detail.id}/orders`, { pageNum: this.batchOrderPage, pageSize: this.batchOrderSize }); this.batchOrders = r.data.records; this.batchOrderTotal = Number(r.data.total) },
    amounts() { return (this.detail.items || []).map(i => ({ itemId: i.id, actualAmountCents: Math.round(Number(i.actualYuan) * 100), taxAmountCents: Math.round(Number(i.taxYuan) * 100) })) },
    saveAmounts() { this.run(async () => { if (!this.reason) throw new Error('请填写调整原因'); await teamPost(`${this.detail.id}/adjust`, { version: this.detail.version, reason: this.reason, amounts: this.amounts() }); await this.openBatch(this.detail.id); this.$message.success('金额已保存') }) },
    settle() { this.run(async () => { await this.$confirm(`确认向代理入账 ${this.money(this.detail.netAmountCents)}？确认后仅能通过追偿记录处理退款。`, '确认团队分红', { closeOnClickModal: false }); await teamPost(`${this.detail.id}/settle`, { version: this.detail.version }); await this.openBatch(this.detail.id); this.$message.success('分红已入账'); this.loadTab() }) },
    cancel() { this.run(async () => { if (!this.reason) throw new Error('请填写取消原因'); await teamPost(`${this.detail.id}/cancel`, { version: this.detail.version, reason: this.reason }); await this.openBatch(this.detail.id); this.loadTab() }) },
    async loadRecoveries() { this.loading = true; try { const r = await teamGet('recoveries', { pageNum: this.recoveryPage, pageSize: this.recoverySize }); this.recoveries = r.data.records; this.recoveryTotal = Number(r.data.total) } finally { this.loading = false } },
    confirmRecovery(row) { this.run(async () => { const amount = await this.$prompt('输入实际追偿金额（元），0 表示无需追偿', '确认追偿', { inputPattern: /^\d+(\.\d{1,2})?$/, inputErrorMessage: '最多两位小数', closeOnClickModal: false }); const reason = await this.$prompt('填写处理原因', '追偿依据', { inputValidator: v => !!(v && v.trim()) || '请填写原因', closeOnClickModal: false }); await teamPost(`recoveries/${row.id}/confirm`, { amountCents: Math.round(Number(amount.value) * 100), reason: reason.value }); await this.loadRecoveries() }) }
  }
}
</script>
<style scoped>
.team-dividend .el-alert { margin-bottom: 16px; }.metrics { display: grid; grid-template-columns: repeat(auto-fit,minmax(210px,1fr)); gap: 12px; }.metrics > div { padding: 16px; background: #f5f7fa; border-radius: 6px; }.metrics span,.metrics strong { display: block; }.metrics span,.hint { color: #606266; font-size: 13px; }.metrics strong { margin-top: 8px; font-size: 18px; font-variant-numeric: tabular-nums; }.counts,.actions { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin: 16px 0; }.reason { margin-top: 16px; }.el-input-number { max-width: 100%; }
</style>

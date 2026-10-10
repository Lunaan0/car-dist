<template>
  <div class="app-container callback-monitor">
    <h2>资金回调监控</h2>
    <p class="scope-note">查看已接收通知和后台处理结果，定位需要查询恢复的原单。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <el-alert v-else-if="summary && !summary.enabled" title="当前环境已关闭资金回调处理；启用后才会接收并展示渠道通知。" type="warning" :closable="false" show-icon />
    <el-alert v-else-if="attention" title="存在积压、过期租约或较多拒绝通知，请核查渠道配置和后台任务。" type="warning" :closable="false" show-icon />
    <el-row :gutter="16" class="metric-row" aria-live="polite">
      <el-col v-for="card in cards" :key="card.key" :xs="12" :sm="8" :lg="4">
        <div class="metric-card"><span>{{ card.label }}</span><strong>{{ summary && summary.enabled ? summary[card.key] : '—' }}</strong></div>
      </el-col>
    </el-row>
    <el-tabs v-model="tab" @tab-click="switchTab">
      <el-tab-pane label="有效事件" name="events" />
      <el-tab-pane label="接收与验签" name="receipts" />
    </el-tabs>
    <el-form class="callback-filters" :inline="true" size="small" :model="query" @submit.native.prevent="search">
      <el-form-item label="渠道"><el-select v-model="query.provider" clearable placeholder="全部"><el-option label="微信" value="WECHAT" /><el-option label="支付宝" value="ALIPAY" /></el-select></el-form-item>
      <el-form-item label="类型"><el-select v-model="query.notificationKind" clearable placeholder="全部"><el-option v-for="item in kinds" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部"><el-option v-for="item in states" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="配置版本"><el-input v-model.trim="query.channelProfileId" maxlength="64" clearable placeholder="选填" /></el-form-item>
      <el-form-item v-if="tab === 'events'" label="原单号"><el-input v-model.trim="query.targetNo" maxlength="64" clearable placeholder="完整商户单号" /></el-form-item>
      <el-form-item label="事件编号"><el-input v-model.trim="query.eventId" maxlength="19" clearable placeholder="选填" /></el-form-item>
      <el-form-item label="接收时间"><el-date-picker v-model="range" type="datetimerange" value-format="yyyy-MM-dd'T'HH:mm:ss" start-placeholder="开始" end-placeholder="结束" range-separator="至" /></el-form-item>
      <el-form-item><el-button native-type="submit" type="primary" icon="el-icon-search" :loading="loading">查询</el-button><el-button icon="el-icon-refresh" :disabled="loading" @click="reset">重置</el-button></el-form-item>
    </el-form>
    <p class="scope-note">默认最近 7 天，单次查询最多 31 天。接收拒绝记录不会触发资金处理。</p>
    <el-table v-loading="loading" :data="rows" row-key="id" empty-text="当前条件下没有记录">
      <el-table-column label="编号" prop="id" width="90" />
      <el-table-column label="渠道 / 类型" width="140"><template slot-scope="s">{{ s.row.provider === 'WECHAT' ? '微信' : '支付宝' }} / {{ label(kinds, s.row.notificationKind) }}</template></el-table-column>
      <el-table-column label="配置版本" prop="profileId" min-width="140" />
      <el-table-column v-if="tab === 'events'" label="原单号" prop="targetNo" min-width="180" />
      <el-table-column v-else label="关联事件" prop="eventId" width="100" />
      <el-table-column label="状态" min-width="120"><template slot-scope="s"><el-tag :type="tagType(s.row.status)" size="small">{{ label(states, s.row.status) }}</el-tag></template></el-table-column>
      <el-table-column label="处理说明" min-width="180"><template slot-scope="s">{{ resultLabel(s.row.resultCode) }}</template></el-table-column>
      <el-table-column label="接收时间" prop="receivedAt" min-width="170" />
      <el-table-column v-if="tab === 'events'" label="投递 / 尝试" width="100"><template slot-scope="s">{{ s.row.deliveries }} / {{ s.row.attempts }}</template></el-table-column>
      <el-table-column v-if="tab === 'events'" label="下次处理 / 租约期限" min-width="180"><template slot-scope="s"><div>{{ s.row.nextAttemptAt || '—' }}</div><div>{{ s.row.leaseUntil || '—' }}</div></template></el-table-column>
      <el-table-column v-if="tab === 'events'" label="操作" width="130" fixed="right"><template slot-scope="s"><el-button v-if="s.row.canRequeue" v-hasPermi="['dist:finance:callback:retry']" type="text" :loading="!!busy[s.row.id]" @click="requeue(s.row)">重新排队</el-button><span v-else>{{ s.row.status === 'PROCESSED' ? '已完成' : '后台处理' }}</span></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />
  </div>
</template>

<script>
import { getCallbackSummary, listCallbackEvents, listCallbackReceipts, requeueCallbackEvent } from '@/api/dist/moneyCallbacks'

const defaults = () => ({ pageNum: 1, pageSize: 20, provider: undefined, notificationKind: undefined, status: undefined, channelProfileId: undefined, targetNo: undefined, eventId: undefined })
export default {
  name: 'MoneyCallbacks',
  data() {
    return { tab: 'events', query: defaults(), range: [], summary: null, rows: [], total: 0, loading: false, error: '', busy: {}, requestId: 0,
      kinds: [{ label: '收款', value: 'PAYMENT' }, { label: '退款', value: 'REFUND' }, { label: '出款', value: 'PAYOUT' }],
      cards: [{ key: 'unresolved', label: '待完成' }, { key: 'retries', label: '待重试' }, { key: 'expiredLeases', label: '过期租约' }, { key: 'overdue', label: '超过 15 分钟' }, { key: 'rejectedRecent', label: '近 15 分钟拒绝' }] }
  },
  computed: {
    states() { return this.tab === 'events' ? [{ label: '待处理', value: 'PENDING' }, { label: '待重试', value: 'RETRY' }, { label: '处理中', value: 'PROCESSING' }, { label: '已完成', value: 'PROCESSED' }] : [{ label: '未验证', value: 'NOT_VERIFIED' }, { label: '已验证', value: 'VERIFIED' }, { label: '已拒绝', value: 'REJECTED' }] },
    attention() { const s = this.summary; return s && s.enabled && (s.expiredLeases > 0 || s.overdue > 0 || s.rejectedRecent >= 20) }
  },
  created() { this.load() },
  beforeDestroy() { this.requestId += 1 },
  methods: {
    label(items, value) { const item = items.find(i => i.value === value); return item ? item.label : value || '—' },
    tagType(status) { return ['PROCESSED', 'VERIFIED'].includes(status) ? 'success' : status === 'REJECTED' ? 'danger' : 'warning' },
    resultLabel(code) { return ({ ACCEPTED: '已可靠接收', DUPLICATE_ACCEPTED: '重复投递已接收', RECEIVED: '接收后待验证', SIGNATURE_INVALID: '签名或解密未通过', IDENTITY_MISMATCH: '商户或身份不匹配', AMOUNT_MISMATCH: '金额不匹配', TARGET_NOT_FOUND: '未匹配本地原单', EVENT_INVALID: '事件内容无效', EVENT_COLLISION: '同事件资金内容冲突', INPUT_INVALID: '请求格式无效', CONFIG_OR_STORAGE_ERROR: '配置或存储异常', TARGET_PENDING: '原单未完成，继续查询', QUERY_OR_SETTLEMENT_ERROR: '查询或核销待恢复', OPERATOR_REQUEUED: '已人工重新排队', PAYMENT_FINAL: '收款处理完成', REFUND_SUCCESS: '退款处理完成', REFUND_FAILED: '退款最终失败', PAYOUT_FINAL: '出款处理完成' })[code] || '—' },
    search() { this.query.pageNum = 1; this.load() },
    reset() { this.query = defaults(); this.range = []; this.load() },
    switchTab() { this.query.status = undefined; this.query.targetNo = undefined; this.query.pageNum = 1; this.load() },
    async load() {
      const id = ++this.requestId; this.loading = true; this.error = ''
      const params = { ...this.query }
      Object.keys(params).forEach(key => { if (params[key] === '') delete params[key] })
      if (this.range && this.range.length === 2) { params.from = this.range[0]; params.to = this.range[1] }
      try {
        const summary = await getCallbackSummary()
        if (id !== this.requestId) return
        this.summary = summary.data
        if (!this.summary || !this.summary.enabled) {
          this.rows = []
          this.total = 0
          return
        }
        const result = await (this.tab === 'events' ? listCallbackEvents : listCallbackReceipts)(params)
        if (id !== this.requestId) return
        const page = result.data || {}; this.rows = page.records || []; this.total = Number(page.total || 0)
      } catch (_) { if (id === this.requestId) { this.rows = []; this.total = 0; this.summary = null; this.error = '加载失败，请检查权限、查询条件和回调配置后重试。' } }
      finally { if (id === this.requestId) this.loading = false }
    },
    async requeue(row) {
      if (this.busy[row.id]) return
      this.$set(this.busy, row.id, true)
      try {
        await this.$confirm('将原事件重新排队，后台查询原单并恢复核销。该操作不会新建支付或打款。', '重新排队', { type: 'warning', confirmButtonText: '重新排队', cancelButtonText: '取消' })
        await requeueCallbackEvent(row.id); this.$modal.msgSuccess('已重新排队，请稍后刷新处理结果'); await this.load()
      } catch (_) { /* 取消不改变状态；接口错误由统一请求层反馈。 */ }
      finally { this.$delete(this.busy, row.id) }
    }
  }
}
</script>

<style scoped>
.callback-monitor h2 { margin-top: 0; font-size: 20px; }
.scope-note { color: #606266; line-height: 1.6; }
.metric-row { margin: 20px 0; }
.metric-card { padding: 16px; margin-bottom: 12px; border: 1px solid #dcdfe6; border-radius: 6px; }
.metric-card span { display: block; color: #606266; }
.metric-card strong { display: block; margin-top: 8px; font-size: 24px; color: #303133; }
@media (max-width: 600px) {
  .callback-filters ::v-deep .el-form-item { display: block; margin-right: 0; }
  .callback-filters ::v-deep .el-form-item__label { float: none; display: block; text-align: left; }
  .callback-filters ::v-deep .el-form-item__content { display: block; width: 100%; }
  .callback-filters ::v-deep .el-select,
  .callback-filters ::v-deep .el-date-editor { width: 100%; max-width: 100%; }
  .callback-monitor ::v-deep .el-pagination { white-space: normal; padding-left: 0; }
  .callback-monitor ::v-deep .el-pagination__sizes,
  .callback-monitor ::v-deep .el-pagination__jump { display: none; }
}
</style>

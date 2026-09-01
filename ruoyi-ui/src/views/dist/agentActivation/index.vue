<template>
  <div class="app-container agent-activation-page">
    <el-card shadow="never" class="guide-card">
      <div class="guide-title">代理开通与签约</div>
      <el-steps :active="4" simple>
        <el-step title="绑定公司" /><el-step title="企业身份就绪" />
        <el-step title="选择三级模板" /><el-step title="APP 签约生效" />
      </el-steps>
      <p>省、市、区县代理分别绑定同级分公司。开通后代理首次进入 APP 主动完成“集团 + 代理公司”双企业签署。</p>
    </el-card>
    <el-card shadow="never">
      <el-form :inline="true" size="small">
        <el-form-item label="代理级别"><el-select v-model="query.agentLevel" clearable><el-option label="省代" value="province" /><el-option label="市代" value="city" /><el-option label="区县代" value="district" /></el-select></el-form-item>
        <el-form-item label="开通状态"><el-select v-model="query.status" clearable><el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" icon="el-icon-search" @click="load">查询</el-button><el-button icon="el-icon-refresh" @click="reset">重置</el-button></el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column label="代理" min-width="130"><template slot-scope="s"><div>{{ s.row.userName }}</div><small>{{ s.row.phone }}</small></template></el-table-column>
        <el-table-column label="级别" width="90"><template slot-scope="s"><el-tag size="mini">{{ levelLabel(s.row.agentLevel) }}</el-tag></template></el-table-column>
        <el-table-column label="代表分公司" prop="companyName" min-width="190" />
        <el-table-column label="企业身份" width="115"><template slot-scope="s"><el-tag size="mini" :type="s.row.companyTencentStatus === 'ready' ? 'success' : 'warning'">{{ s.row.companyTencentStatus === 'ready' ? '已就绪' : '待配置' }}</el-tag></template></el-table-column>
        <el-table-column label="合同" min-width="170"><template slot-scope="s"><div>{{ s.row.contractNo || '尚未生成' }}</div><small>{{ contractStatusLabel(s.row.contractStatus, s.row.contractStatusText) }}</small></template></el-table-column>
        <el-table-column label="开通状态" width="110"><template slot-scope="s"><el-tag :type="statusType(s.row.activationStatus)" size="mini">{{ statusLabel(s.row.activationStatus) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="190" fixed="right"><template slot-scope="s">
          <el-button type="text" size="mini" :disabled="s.row.activationStatus === 'effective'" @click="start(s.row)" v-hasPermi="['dist:agentActivation:start']">{{ s.row.contractRecordId ? '重试发起' : '发起开通' }}</el-button>
          <el-button v-if="s.row.activationStatus === 'effective'" type="text" size="mini" class="danger" @click="suspend(s.row)" v-hasPermi="['dist:agentActivation:suspend']">暂停</el-button>
        </template></el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />
    </el-card>
  </div>
</template>

<script>
import { listAgentActivation, startAgentActivation, suspendAgentActivation } from '@/api/dist/agentActivation'
export default {
  name: 'DistAgentActivation',
  data() { return { loading: false, rows: [], total: 0, query: { pageNum: 1, pageSize: 10, status: undefined, agentLevel: undefined }, statuses: [{ label: '待配置', value: 'preparing' }, { label: '待签约', value: 'pending_sign' }, { label: '签署中', value: 'signing' }, { label: '已生效', value: 'effective' }, { label: '已暂停', value: 'suspended' }] } },
  created() { this.load() },
  methods: {
    load() { this.loading = true; listAgentActivation(this.query).then(r => { const d = r.data || {}; this.rows = d.records || []; this.total = d.total || 0 }).finally(() => { this.loading = false }) },
    reset() { this.query = { pageNum: 1, pageSize: 10, status: undefined, agentLevel: undefined }; this.load() },
    levelLabel(v) { return { province: '省代', city: '市代', district: '区县代' }[v] || v },
    statusLabel(v) { const x = this.statuses.find(i => i.value === v); return x ? x.label : (v ? '未知开通状态' : '-') },
    contractStatusLabel(v, text) { return text || ({ unsigned: '未签约', pending: '待审核', pending_sign: '待签署', waiting_sign: '待签署', signing: '签署中', signed: '已签署', completed: '已完成', rejected: '已拒签', expired: '已过期', cancelled: '已取消' }[v] || (v ? '未知合同状态' : '-')) },
    statusType(v) { return v === 'effective' ? 'success' : (v === 'suspended' ? 'danger' : 'warning') },
    start(row) { startAgentActivation(row.userId).then(() => { this.$modal.msgSuccess('已生成待签经营协议'); this.load() }) },
    suspend(row) { this.$prompt('请填写暂停原因', '暂停代理', { inputValue: '后台暂停' }).then(({ value }) => suspendAgentActivation(row.userId, value)).then(() => { this.$modal.msgSuccess('已暂停'); this.load() }).catch(() => {}) }
  }
}
</script>

<style scoped>
.agent-activation-page { background: #f5f7fa; min-height: calc(100vh - 84px); }.guide-card { margin-bottom: 14px; }.guide-title { font-size: 18px; font-weight: 600; margin-bottom: 14px; }.guide-card p { margin: 12px 0 0; color: #606266; }.danger { color: #f56c6c; }small { color: #909399; }
</style>

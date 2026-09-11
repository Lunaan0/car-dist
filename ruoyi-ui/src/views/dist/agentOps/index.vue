<template>
  <div class="app-container ops-page">
    <el-alert title="SLA 预警每 5 分钟扫描；状态推进后自动关闭当前预警，历史记录继续留存。" type="info" :closable="false" show-icon />
    <el-card shadow="never" class="card">
      <div slot="header"><b>七类业务 SLA</b></div>
      <el-table :data="sla" border v-loading="loading">
        <el-table-column label="业务" prop="ruleName" min-width="220" />
        <el-table-column label="类型" width="130"><template slot-scope="s">{{ businessTypeLabel(s.row.businessType) }}</template></el-table-column>
        <el-table-column label="阶段" width="130"><template slot-scope="s">{{ stageLabel(s.row.stageCode) }}</template></el-table-column>
        <el-table-column label="阈值（分钟）" width="170"><template slot-scope="s"><el-input-number v-model="s.row.thresholdMinutes" :min="1" :max="525600" size="small" /></template></el-table-column>
        <el-table-column label="启用" width="90"><template slot-scope="s"><el-switch v-model="s.row.enabled" active-value="1" inactive-value="0" /></template></el-table-column>
        <el-table-column label="操作" width="90"><template slot-scope="s"><el-button type="text" @click="saveSla(s.row)" v-hasPermi="['dist:agentOps:edit']">保存</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-card shadow="never" class="card">
      <div slot="header"><b>股权期权参考估值</b><span class="disclaimer">仅供参考，不构成收益承诺</span></div>
      <el-form :inline="true" :model="valuation" size="small">
        <el-form-item label="估值日"><el-date-picker v-model="valuation.valuationDate" type="date" value-format="yyyy-MM-dd" /></el-form-item>
        <el-form-item label="参考单价"><el-input-number v-model="valuation.referenceUnitPrice" :min="0" :precision="6" /></el-form-item>
        <el-form-item label="币种"><el-input v-model="valuation.currency" style="width:100px" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="valuation.valuationNote" style="width:320px" /></el-form-item>
        <el-form-item><el-button type="primary" @click="saveValuation" v-hasPermi="['dist:agentOps:valuation']">发布新估值</el-button></el-form-item>
      </el-form>
      <el-table :data="valuations" border><el-table-column label="估值日" prop="valuationDate" /><el-table-column label="参考单价" prop="referenceUnitPrice" /><el-table-column label="币种" prop="currency" /><el-table-column label="说明" prop="valuationNote" /><el-table-column label="当前生效"><template slot-scope="s"><el-tag :type="s.row.enabled === '1' ? 'success' : 'info'">{{ s.row.enabled === '1' ? '是' : '否' }}</el-tag></template></el-table-column></el-table>
    </el-card>
  </div>
</template>
<script>
import { listAgentSla, saveAgentSla, listEquityValuation, saveEquityValuation } from '@/api/dist/agentOps'
export default { name: 'DistAgentOps', data() { return { loading: false, sla: [], valuations: [], valuation: { valuationDate: '', referenceUnitPrice: 0, currency: 'CNY', valuationNote: '', enabled: '1' } } }, created() { this.load() }, methods: { load() { this.loading = true; Promise.all([listAgentSla(), listEquityValuation()]).then(([a, b]) => { this.sla = a.data || []; this.valuations = b.data || [] }).finally(() => { this.loading = false }) }, businessTypeLabel(value) { return ({ new_car: '新车订单', finance: '金融', insurance: '保险', license: '牌证', accessory: '配件', charging: '充电', after_sale: '售后' })[value] || value || '-' }, stageLabel(value) { return ({ stagnant: '未推进', review: '审核', issue: '待出单', processing: '办理中', shipment: '待发货', unfinished: '未完成', dispatch: '待派单' })[value] || value || '-' }, saveSla(row) { saveAgentSla(row).then(() => this.$modal.msgSuccess('SLA 已保存')) }, saveValuation() { saveEquityValuation(this.valuation).then(() => { this.$modal.msgSuccess('参考估值已发布'); this.load() }) } } }
</script>
<style scoped>.ops-page{background:#f5f7fa;min-height:calc(100vh - 84px)}.card{margin-top:14px}.disclaimer{margin-left:18px;color:#e6a23c;font-weight:normal;font-size:12px}</style>

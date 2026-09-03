<template>
  <el-descriptions :column="2" border size="small" :class="{ 'delivery-summary--compact': compact }" class="delivery-summary">
    <el-descriptions-item label="提交轮次">第 {{ record.revisionNo }} 轮</el-descriptions-item>
    <el-descriptions-item label="状态">{{ statusText(record.status) }}</el-descriptions-item>
    <el-descriptions-item label="交车工作人员">{{ record.deliveryEmployeeName || '-' }}</el-descriptions-item>
    <el-descriptions-item label="实际交车时间">{{ record.actualDeliveryTime || '-' }}</el-descriptions-item>
    <el-descriptions-item label="门店提交时间">{{ record.submittedTime || '-' }}</el-descriptions-item>
    <el-descriptions-item label="客户确认时间">{{ record.customerConfirmedTime || '-' }}</el-descriptions-item>
    <el-descriptions-item v-if="record.rejectedTime" label="退回时间">{{ record.rejectedTime }}</el-descriptions-item>
    <el-descriptions-item v-if="record.rejectedReason" label="退回原因" :span="2"><span class="reason-text">{{ record.rejectedReason }}</span></el-descriptions-item>
  </el-descriptions>
</template>

<script>
export default {
  name: 'DeliveryRevisionSummary',
  props: {
    record: { type: Object, required: true },
    compact: { type: Boolean, default: false }
  },
  methods: {
    statusText(status) {
      return ({ DRAFT: '草稿', PENDING_OWNER_CONFIRMATION: '待客户确认', OWNER_REJECTED: '客户已退回', OWNER_CONFIRMED: '客户已确认' })[String(status || '').trim().toUpperCase()] || '状态同步中'
    }
  }
}
</script>

<style scoped>
.delivery-summary { margin-bottom: 12px; }
.delivery-summary--compact { margin-top: 4px; }
.reason-text { white-space: normal; overflow-wrap: anywhere; line-height: 20px; }
</style>

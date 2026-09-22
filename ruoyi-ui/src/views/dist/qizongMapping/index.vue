<template>
  <div class="mapping-page">
    <el-alert
      title="企宗模板映射已迁移"
      type="warning"
      :closable="false"
      show-icon
      description="为避免重复维护和主体错配，新合同不再使用本页的独立映射。请在“分公司管理 → 电子合同模板”选择集团总公司，调用 DescribeTemplates 获取模板参数，并维护字段映射。企宗后台仍是模板、控件和签署流程的唯一配置来源。"
    />
    <el-card shadow="never" class="migration-card">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="签约模式">企业自有应用集成；当前七类合同均由集团类型的总公司作为甲方发起。</el-descriptions-item>
        <el-descriptions-item label="签署方式">原生 App 直接跳转企宗微信小程序；不使用 H5，也不经过本系统小程序。</el-descriptions-item>
        <el-descriptions-item label="历史数据">已发起或已签署合同继续按冻结快照审计，不受本次页面迁移影响。</el-descriptions-item>
      </el-descriptions>
      <div class="actions"><el-button type="primary" @click="goToCompanyTemplates">前往分公司管理的模板配置</el-button></div>
    </el-card>
  </div>
</template>

<script>
import { findAuthorizedRoute } from '@/utils/businessNotificationNavigation'

export default {
  name: 'DistQizongMappingLegacy',
  methods: {
    goToCompanyTemplates() {
      const routes = this.$store && this.$store.state && this.$store.state.permission
        ? this.$store.state.permission.routes : []
      const routeName = ['DistCompany', 'DistCompanyAdmin'].find(name => findAuthorizedRoute(routes, name))
      if (!routeName) {
        this.$modal.msgError('分公司主体维护页面未注册，请刷新页面或联系管理员配置菜单权限')
        return
      }
      this.$router.push({ name: routeName, query: { tab: 'templates' } }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.mapping-page { min-height: calc(100vh - 84px); padding: 16px; background: #f5f7fa; }
.migration-card { margin-top: 14px; }
.actions { margin-top: 18px; }
</style>

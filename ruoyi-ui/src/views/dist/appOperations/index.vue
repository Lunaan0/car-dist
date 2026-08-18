<template>
  <div class="app-container">
    <el-tabs v-model="activeTab" @tab-click="loadTab">
      <el-tab-pane label="关于我们" name="config">
        <el-form ref="configForm" :model="config" :rules="configRules" label-width="120px" class="config-form">
          <el-form-item label="应用名称" prop="appName"><el-input v-model.trim="config.appName" maxlength="100" show-word-limit /></el-form-item>
          <el-form-item label="应用简介" prop="appDescription"><el-input v-model.trim="config.appDescription" type="textarea" :rows="4" maxlength="1000" show-word-limit /></el-form-item>
          <el-form-item label="客服电话" prop="customerServicePhone"><el-input v-model.trim="config.customerServicePhone" maxlength="32" /></el-form-item>
          <el-form-item label="用户协议" prop="userAgreementUrl"><el-input v-model.trim="config.userAgreementUrl" placeholder="https://" /></el-form-item>
          <el-form-item label="隐私政策" prop="privacyPolicyUrl"><el-input v-model.trim="config.privacyPolicyUrl" placeholder="https://" /></el-form-item>
          <el-form-item><el-button v-hasPermi="['dist:appOperations:edit']" type="primary" :loading="configSaving" @click="submitConfig">保存配置</el-button></el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="版本发布" name="versions">
        <el-form :inline="true" size="small"><el-form-item label="平台"><el-select v-model="versionQuery.platform" clearable><el-option label="Android" value="android"/><el-option label="iOS" value="ios"/></el-select></el-form-item><el-form-item label="状态"><el-select v-model="versionQuery.status" clearable><el-option v-for="s in versionStatuses" :key="s.value" :label="s.label" :value="s.value"/></el-select></el-form-item><el-form-item><el-button type="primary" icon="el-icon-search" @click="loadVersions">查询</el-button><el-button v-hasPermi="['dist:appOperations:edit']" icon="el-icon-plus" type="success" @click="openVersion()">新增版本</el-button></el-form-item></el-form>
        <el-table v-loading="versionLoading" :data="versions" border stripe>
          <el-table-column label="平台" prop="platform" width="90"/><el-table-column label="版本" min-width="150"><template slot-scope="s">{{ s.row.versionName }}（{{ s.row.versionCode }}）</template></el-table-column>
          <el-table-column label="更新说明" prop="releaseNotes" min-width="220" show-overflow-tooltip/><el-table-column label="强制" width="75"><template slot-scope="s"><el-tag :type="s.row.forceUpdate ? 'danger' : 'info'">{{ s.row.forceUpdate ? '是' : '否' }}</el-tag></template></el-table-column>
          <el-table-column label="状态" width="100"><template slot-scope="s"><el-tag :type="statusMeta(s.row.status).type">{{ statusMeta(s.row.status).label }}</el-tag></template></el-table-column>
          <el-table-column label="发布时间" prop="updateTime" width="165"/><el-table-column label="操作" width="90"><template slot-scope="s"><el-button v-hasPermi="['dist:appOperations:edit']" type="text" @click="openVersion(s.row)">编辑</el-button></template></el-table-column>
        </el-table><pagination v-show="versionTotal>0" :total="versionTotal" :page.sync="versionQuery.pageNum" :limit.sync="versionQuery.pageSize" @pagination="loadVersions"/>
      </el-tab-pane>

      <el-tab-pane label="意见反馈" name="feedback">
        <el-form :inline="true" size="small"><el-form-item label="关键词"><el-input v-model.trim="feedbackQuery.keyword" clearable placeholder="用户/内容/联系方式"/></el-form-item><el-form-item label="状态"><el-select v-model="feedbackQuery.status" clearable><el-option v-for="s in feedbackStatuses" :key="s.value" :label="s.label" :value="s.value"/></el-select></el-form-item><el-form-item><el-button type="primary" @click="loadFeedback">查询</el-button></el-form-item></el-form>
        <el-table v-loading="feedbackLoading" :data="feedback" border stripe><el-table-column label="用户" prop="username" width="120"/><el-table-column label="角色" prop="roleType" width="100"/><el-table-column label="门店" prop="storeName" min-width="150"/><el-table-column label="分类" prop="category" width="110"/><el-table-column label="反馈内容" prop="content" min-width="260" show-overflow-tooltip/><el-table-column label="状态" width="100"><template slot-scope="s"><el-tag :type="feedbackMeta(s.row.status).type">{{ feedbackMeta(s.row.status).label }}</el-tag></template></el-table-column><el-table-column label="提交时间" prop="createTime" width="165"/><el-table-column label="操作" width="90"><template slot-scope="s"><el-button type="text" @click="openFeedback(s.row)">查看处理</el-button></template></el-table-column></el-table>
        <pagination v-show="feedbackTotal>0" :total="feedbackTotal" :page.sync="feedbackQuery.pageNum" :limit.sync="feedbackQuery.pageSize" @pagination="loadFeedback"/>
      </el-tab-pane>
    </el-tabs>

    <el-dialog title="App版本" :visible.sync="versionOpen" width="620px" append-to-body @closed="resetVersion">
      <el-form ref="versionForm" :model="versionForm" :rules="versionRules" label-width="110px">
        <el-form-item label="平台" prop="platform"><el-radio-group v-model="versionForm.platform"><el-radio label="android">Android</el-radio><el-radio label="ios">iOS</el-radio></el-radio-group></el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="版本名称" prop="versionName"><el-input v-model.trim="versionForm.versionName" placeholder="1.1.0"/></el-form-item></el-col><el-col :span="12"><el-form-item label="版本号" prop="versionCode"><el-input-number v-model="versionForm.versionCode" :min="1" :precision="0"/></el-form-item></el-col></el-row>
        <el-form-item label="更新说明" prop="releaseNotes"><el-input v-model.trim="versionForm.releaseNotes" type="textarea" :rows="4" maxlength="2000" show-word-limit/></el-form-item>
        <el-form-item v-if="versionForm.platform==='android'" label="APK安装包" prop="packageObjectKey"><el-upload :show-file-list="false" accept=".apk" :http-request="uploadPackage"><el-button icon="el-icon-upload" :loading="packageUploading">上传 APK</el-button></el-upload><div class="file-meta">{{ versionForm.packageObjectKey || '尚未上传' }}</div></el-form-item>
        <el-form-item v-else label="商店地址" prop="storeUrl"><el-input v-model.trim="versionForm.storeUrl" placeholder="https://apps.apple.com/..."/></el-form-item>
        <el-form-item label="发布策略"><el-switch v-model="versionForm.forceUpdate" active-text="强制更新" inactive-text="普通更新"/></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="versionForm.status"><el-option v-for="s in versionStatuses" :key="s.value" :label="s.label" :value="s.value"/></el-select></el-form-item>
      </el-form><div slot="footer"><el-button @click="versionOpen=false">取消</el-button><el-button type="primary" :loading="versionSaving" @click="submitVersion">保存</el-button></div>
    </el-dialog>

    <el-dialog title="意见反馈详情" :visible.sync="feedbackOpen" width="680px" append-to-body>
      <el-descriptions v-if="feedbackDetail.id" :column="2" border><el-descriptions-item label="用户">{{ feedbackDetail.username }}</el-descriptions-item><el-descriptions-item label="门店">{{ feedbackDetail.storeName || '-' }}</el-descriptions-item><el-descriptions-item label="分类">{{ feedbackDetail.category }}</el-descriptions-item><el-descriptions-item label="联系方式">{{ feedbackDetail.contact || '-' }}</el-descriptions-item><el-descriptions-item label="内容" :span="2">{{ feedbackDetail.content }}</el-descriptions-item></el-descriptions>
      <div v-if="feedbackDetail.attachmentUrls && feedbackDetail.attachmentUrls.length" class="images"><el-image v-for="url in feedbackDetail.attachmentUrls" :key="url" :src="url" :preview-src-list="feedbackDetail.attachmentUrls" fit="cover"/></div>
      <el-form label-width="90px" class="handle-form"><el-form-item label="处理状态"><el-select v-model="handleForm.status"><el-option v-for="s in feedbackStatuses" :key="s.value" :label="s.label" :value="s.value"/></el-select></el-form-item><el-form-item label="处理回复"><el-input v-model.trim="handleForm.reply" type="textarea" :rows="4" maxlength="1000" show-word-limit/></el-form-item></el-form>
      <div slot="footer"><el-button @click="feedbackOpen=false">关闭</el-button><el-button v-hasPermi="['dist:appFeedback:handle']" type="primary" :loading="feedbackSaving" @click="submitFeedback">保存处理结果</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { getAppConfig, saveAppConfig, listAppVersions, saveAppVersion, uploadAppPackage, listAppFeedback, getAppFeedback, handleAppFeedback } from '@/api/dist/appOperations'
export default {
  name: 'DistAppOperations',
  data() { return { activeTab: 'config', config: {}, configSaving: false, configRules: { appName: [{ required: true, message: '请输入应用名称', trigger: 'blur' }] }, versionLoading: false, versions: [], versionTotal: 0, versionQuery: { pageNum: 1, pageSize: 20 }, versionStatuses: [{ label: '草稿', value: 'draft', type: 'info' }, { label: '已发布', value: 'published', type: 'success' }, { label: '已下架', value: 'offline', type: 'danger' }], versionOpen: false, versionSaving: false, packageUploading: false, versionForm: {}, versionRules: { platform: [{ required: true, message: '请选择平台', trigger: 'change' }], versionName: [{ required: true, message: '请输入版本名称', trigger: 'blur' }], versionCode: [{ required: true, message: '请输入版本号', trigger: 'change' }], status: [{ required: true, message: '请选择状态', trigger: 'change' }] }, feedbackLoading: false, feedback: [], feedbackTotal: 0, feedbackQuery: { pageNum: 1, pageSize: 20 }, feedbackStatuses: [{ label: '待处理', value: 'pending', type: 'warning' }, { label: '处理中', value: 'processing', type: 'primary' }, { label: '已解决', value: 'resolved', type: 'success' }, { label: '已关闭', value: 'closed', type: 'info' }], feedbackOpen: false, feedbackDetail: {}, handleForm: {}, feedbackSaving: false } },
  created() { this.loadConfig() },
  methods: {
    loadTab() { if (this.activeTab === 'config') this.loadConfig(); else if (this.activeTab === 'versions') this.loadVersions(); else this.loadFeedback() },
    loadConfig() { getAppConfig().then(r => { this.config = r.data || {} }) },
    submitConfig() { this.$refs.configForm.validate(ok => { if (!ok) return; this.configSaving = true; saveAppConfig(this.config).then(() => this.$modal.msgSuccess('配置已保存')).finally(() => { this.configSaving = false }) }) },
    statusMeta(v) { return this.versionStatuses.find(i => i.value === v) || { label: v, type: 'info' } }, feedbackMeta(v) { return this.feedbackStatuses.find(i => i.value === v) || { label: v, type: 'info' } },
    loadVersions() { this.versionLoading = true; listAppVersions(this.versionQuery).then(r => { const p = r.data || {}; this.versions = p.records || []; this.versionTotal = Number(p.total || 0) }).finally(() => { this.versionLoading = false }) },
    resetVersion() { this.versionForm = { platform: 'android', versionName: '', versionCode: 1, releaseNotes: '', packageObjectKey: '', packageSize: null, sha256: '', storeUrl: '', forceUpdate: false, status: 'draft' }; this.$refs.versionForm && this.$refs.versionForm.clearValidate() },
    openVersion(row) { this.resetVersion(); if (row) this.versionForm = { ...row }; this.versionOpen = true },
    uploadPackage(option) { this.packageUploading = true; uploadAppPackage(option.file).then(r => { const d = r.data || {}; this.versionForm.packageObjectKey = d.objectKey; this.versionForm.packageSize = d.size; this.versionForm.sha256 = d.sha256; this.$modal.msgSuccess('APK上传成功') }).finally(() => { this.packageUploading = false }) },
    submitVersion() { this.$refs.versionForm.validate(ok => { if (!ok) return; if (this.versionForm.platform === 'android' && !this.versionForm.packageObjectKey) return this.$modal.msgError('请上传APK'); if (this.versionForm.platform === 'ios' && !this.versionForm.storeUrl) return this.$modal.msgError('请填写App Store地址'); this.versionSaving = true; saveAppVersion(this.versionForm).then(() => { this.$modal.msgSuccess('版本已保存'); this.versionOpen = false; this.loadVersions() }).finally(() => { this.versionSaving = false }) }) },
    loadFeedback() { this.feedbackLoading = true; listAppFeedback(this.feedbackQuery).then(r => { const p = r.data || {}; this.feedback = p.records || []; this.feedbackTotal = Number(p.total || 0) }).finally(() => { this.feedbackLoading = false }) },
    openFeedback(row) { getAppFeedback(row.id).then(r => { this.feedbackDetail = r.data || {}; this.handleForm = { status: this.feedbackDetail.status || 'processing', reply: this.feedbackDetail.handleReply || '' }; this.feedbackOpen = true }) },
    submitFeedback() { this.feedbackSaving = true; handleAppFeedback(this.feedbackDetail.id, this.handleForm).then(() => { this.$modal.msgSuccess('处理结果已保存'); this.feedbackOpen = false; this.loadFeedback() }).finally(() => { this.feedbackSaving = false }) }
  }
}
</script>
<style scoped>.config-form{max-width:760px;padding:24px 10px}.file-meta{margin-top:8px;color:#909399;word-break:break-all}.images{display:flex;gap:12px;margin:18px 0}.images .el-image{width:110px;height:110px;border-radius:4px}.handle-form{margin-top:20px}</style>

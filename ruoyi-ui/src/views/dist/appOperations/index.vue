<template>
  <div class="app-container">
    <el-tabs v-model="activeTab" @tab-click="loadTab">
      <el-tab-pane label="关于我们" name="config">
        <el-form ref="configForm" :model="config" :rules="configRules" label-width="120px" class="config-form">
          <el-form-item label="应用名称" prop="appName"><el-input v-model.trim="config.appName" maxlength="100" show-word-limit /></el-form-item>
          <el-form-item label="应用简介" prop="appDescription"><el-input v-model.trim="config.appDescription" type="textarea" :rows="4" maxlength="1000" show-word-limit /></el-form-item>
          <el-form-item label="客服电话" prop="customerServicePhone"><el-input v-model.trim="config.customerServicePhone" maxlength="32" /></el-form-item>
          <el-form-item label="法律与隐私信息" class="legal-config-item">
            <section class="legal-entry">
              <div class="legal-entry__head">
                <span class="legal-entry__title">用户协议</span>
                <el-radio-group v-model="config.userAgreementType" size="small">
                  <el-radio-button label="url">网页地址</el-radio-button>
                  <el-radio-button label="text">文本内容</el-radio-button>
                </el-radio-group>
              </div>
              <template v-if="config.userAgreementType === 'text'">
                <div class="legal-entry__field-label">协议正文</div>
                <editor v-model="config.userAgreementContent" :min-height="270" :toolbar="legalEditorToolbar" :show-format-selectors="true" />
                <div class="legal-entry__hint">字号和标题1–6只作用于选中文字；标题样式通过加粗和字号区分。列表、对齐仍作用于所在段落。</div>
              </template>
              <template v-else>
                <div class="legal-entry__field-label">协议页面地址</div>
                <el-input v-model.trim="config.userAgreementUrl" maxlength="500" placeholder="https://" />
                <div class="legal-entry__hint">用户点击 App 内“用户协议”时，将打开此网页。</div>
              </template>
            </section>
            <section class="legal-entry">
              <div class="legal-entry__head">
                <span class="legal-entry__title">隐私政策</span>
                <el-radio-group v-model="config.privacyPolicyType" size="small">
                  <el-radio-button label="url">网页地址</el-radio-button>
                  <el-radio-button label="text">文本内容</el-radio-button>
                </el-radio-group>
              </div>
              <template v-if="config.privacyPolicyType === 'text'">
                <div class="legal-entry__field-label">隐私政策正文</div>
                <editor v-model="config.privacyPolicyContent" :min-height="270" :toolbar="legalEditorToolbar" :show-format-selectors="true" />
                <div class="legal-entry__hint">字号和标题1–6只作用于选中文字；标题样式通过加粗和字号区分。列表、对齐仍作用于所在段落。</div>
              </template>
              <template v-else>
                <div class="legal-entry__field-label">隐私政策页面地址</div>
                <el-input v-model.trim="config.privacyPolicyUrl" maxlength="500" placeholder="https://" />
                <div class="legal-entry__hint">用户点击 App 内“隐私政策”时，将打开此网页。</div>
              </template>
            </section>
          </el-form-item>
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
        <el-table v-loading="feedbackLoading" :data="feedback" border stripe><el-table-column label="用户" prop="username" width="120"/><el-table-column label="角色" width="100"><template slot-scope="s">{{ roleTypeLabel(s.row.roleType) }}</template></el-table-column><el-table-column label="门店" prop="storeName" min-width="150"/><el-table-column label="分类" prop="category" width="110"/><el-table-column label="反馈内容" prop="content" min-width="260" show-overflow-tooltip/><el-table-column label="状态" width="100"><template slot-scope="s"><el-tag :type="feedbackMeta(s.row.status).type">{{ feedbackMeta(s.row.status).label }}</el-tag></template></el-table-column><el-table-column label="提交时间" prop="createTime" width="165"/><el-table-column label="操作" width="90"><template slot-scope="s"><el-button type="text" @click="openFeedback(s.row)">查看处理</el-button></template></el-table-column></el-table>
        <pagination v-show="feedbackTotal>0" :total="feedbackTotal" :page.sync="feedbackQuery.pageNum" :limit.sync="feedbackQuery.pageSize" @pagination="loadFeedback"/>
      </el-tab-pane>
    </el-tabs>

    <el-dialog title="App版本" :visible.sync="versionOpen" width="700px" top="5vh" custom-class="app-version-dialog" append-to-body @closed="resetVersion">
      <el-form ref="versionForm" :model="versionForm" :rules="versionRules" label-position="top" class="version-form">
        <section class="version-section">
          <div class="version-section__title">版本信息</div>
          <el-form-item label="发布平台" prop="platform">
            <el-radio-group v-model="versionForm.platform" class="platform-choice">
              <el-radio-button label="android">Android</el-radio-button>
              <el-radio-button label="ios">iOS</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-row :gutter="20">
            <el-col :span="12"><el-form-item label="版本名称" prop="versionName"><el-input v-model.trim="versionForm.versionName" placeholder="例如 1.2.0"/><div class="version-field-tip">面向用户展示的版本名称，对应安装包 versionName。</div></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="版本号（versionCode）" prop="versionCode"><el-input-number v-model="versionForm.versionCode" :min="1" :precision="0" controls-position="right" class="version-code-input"/><div class="version-field-tip">必须与本次 APK 的 versionCode 一致，且大于用户当前安装包的版本号；例如当前为 101，新包填 102。此项不是 1.2 这样的版本名称。</div></el-form-item></el-col>
          </el-row>
        </section>

        <section class="version-section">
          <div class="version-section__title">更新内容</div>
          <el-form-item label="更新说明" prop="releaseNotes" class="section-last-item">
            <el-input v-model.trim="versionForm.releaseNotes" type="textarea" :rows="3" maxlength="2000" show-word-limit placeholder="填写本次版本的主要更新内容"/>
          </el-form-item>
        </section>

        <section class="version-section">
          <div class="version-section__title">安装来源</div>
          <el-form-item v-if="versionForm.platform==='android'" label="APK 安装包" prop="packageObjectKey" :required="true" class="section-last-item">
            <div class="package-upload">
              <el-upload :show-file-list="false" accept=".apk" :http-request="uploadPackage">
                <el-button icon="el-icon-upload2" :loading="packageUploading">选择 APK 文件</el-button>
              </el-upload>
              <div class="package-status" :class="{ 'is-ready': versionForm.packageObjectKey }">
                <i :class="versionForm.packageObjectKey ? 'el-icon-success' : 'el-icon-info'"></i>
                <span v-if="versionForm.packageObjectKey">安装包已上传</span>
                <span v-else>尚未上传，请选择 APK 文件</span>
                <el-tooltip v-if="versionForm.packageObjectKey" :content="versionForm.packageObjectKey" placement="top">
                  <span class="package-key">{{ versionForm.packageObjectKey }}</span>
                </el-tooltip>
              </div>
            </div>
            <div class="version-field-tip">发布 Android 版本前，后台对象存储公开地址必须配置为 App 可访问的 HTTPS 域名；HTTP/localhost 地址会被拒绝。</div>
          </el-form-item>
          <el-form-item v-else label="App Store 地址" prop="storeUrl" :required="true" class="section-last-item">
            <el-input v-model.trim="versionForm.storeUrl" placeholder="https://apps.apple.com/..."/>
          </el-form-item>
        </section>

        <section class="version-section version-section--settings">
          <div class="version-section__title">发布设置</div>
          <el-row :gutter="20">
            <el-col :span="12">
              <el-form-item label="版本状态" prop="status" class="section-last-item">
                <el-select v-model="versionForm.status" class="status-select"><el-option v-for="s in versionStatuses" :key="s.value" :label="s.label" :value="s.value"/></el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <div class="force-update-setting">
                <div class="force-update-copy">
                  <span class="force-update-title">强制更新</span>
                  <span class="force-update-hint">用户需升级后继续使用</span>
                </div>
                <el-switch v-model="versionForm.forceUpdate" active-text="开启" inactive-text="关闭"/>
              </div>
            </el-col>
          </el-row>
        </section>
      </el-form>
      <div slot="footer"><el-button @click="versionOpen=false">取消</el-button><el-button type="primary" :loading="versionSaving" @click="submitVersion">保存</el-button></div>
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
const createLegalEditorToolbar = () => [
  ['bold', 'italic', 'underline', 'strike'],
  ['blockquote', 'code-block'],
  [{ list: 'ordered' }, { list: 'bullet' }],
  [{ indent: '-1' }, { indent: '+1' }],
  [{ color: [] }, { background: [] }],
  [{ align: [] }],
  ['clean'],
  ['link', 'image']
]
export default {
  name: 'DistAppOperations',
  data() { return { activeTab: 'config', legalEditorToolbar: createLegalEditorToolbar(), config: {}, configSaving: false, configRules: { appName: [{ required: true, message: '请输入应用名称', trigger: 'blur' }] }, versionLoading: false, versions: [], versionTotal: 0, versionQuery: { pageNum: 1, pageSize: 20 }, versionStatuses: [{ label: '草稿', value: 'draft', type: 'info' }, { label: '已发布', value: 'published', type: 'success' }, { label: '已下架', value: 'offline', type: 'danger' }], versionOpen: false, versionSaving: false, packageUploading: false, versionForm: {}, versionRules: { platform: [{ required: true, message: '请选择平台', trigger: 'change' }], versionName: [{ required: true, message: '请输入版本名称', trigger: 'blur' }], versionCode: [{ required: true, message: '请输入版本号', trigger: 'change' }], status: [{ required: true, message: '请选择状态', trigger: 'change' }] }, feedbackLoading: false, feedback: [], feedbackTotal: 0, feedbackQuery: { pageNum: 1, pageSize: 20 }, feedbackStatuses: [{ label: '待处理', value: 'pending', type: 'warning' }, { label: '处理中', value: 'processing', type: 'primary' }, { label: '已解决', value: 'resolved', type: 'success' }, { label: '已关闭', value: 'closed', type: 'info' }], feedbackOpen: false, feedbackDetail: {}, handleForm: {}, feedbackSaving: false } },
  created() { this.loadConfig() },
  methods: {
    loadTab() { if (this.activeTab === 'config') this.loadConfig(); else if (this.activeTab === 'versions') this.loadVersions(); else this.loadFeedback() },
    loadConfig() { getAppConfig().then(r => { const data = r.data || {}; this.config = { ...data, userAgreementType: data.userAgreementType || 'url', privacyPolicyType: data.privacyPolicyType || 'url' } }) },
    submitConfig() {
      this.$refs.configForm.validate(ok => {
        if (!ok) return
        const entries = [
          { type: this.config.userAgreementType, url: this.config.userAgreementUrl, label: '用户协议' },
          { type: this.config.privacyPolicyType, url: this.config.privacyPolicyUrl, label: '隐私政策' }
        ]
        const invalidUrl = entries.find(item => item.type === 'url' && item.url && !/^https:\/\/.+/.test(item.url.trim()))
        if (invalidUrl) return this.$modal.msgError(`${invalidUrl.label}链接必须使用 HTTPS`)
        this.configSaving = true
        saveAppConfig(this.config).then(r => {
          if (r.data) this.config = { ...r.data }
          this.$modal.msgSuccess('配置已保存')
        }).finally(() => { this.configSaving = false })
      })
    },
    statusMeta(v) { return this.versionStatuses.find(i => i.value === v) || { label: v, type: 'info' } }, feedbackMeta(v) { return this.feedbackStatuses.find(i => i.value === v) || { label: v, type: 'info' } },
    roleTypeLabel(v) { return ({ owner: '车主', salesman: '业务员', store: '门店人员', district_agent: '区县代理', city_agent: '市级代理', province_agent: '省级代理', admin: '管理员' })[v] || v || '-' },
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
<style scoped>
.config-form{max-width:760px;padding:24px 10px}
.legal-config-item ::v-deep .el-form-item__content{line-height:normal}
.legal-entry{padding:0 0 20px}
.legal-entry + .legal-entry{padding-top:19px;border-top:1px solid #ebeef5}
.legal-entry__head{display:flex;align-items:center;justify-content:space-between;gap:16px;margin-bottom:14px}
.legal-entry__title{color:#414957;font-size:14px;font-weight:600}
.legal-entry__field-label{margin-bottom:7px;color:#687180;font-size:13px;line-height:20px}
.legal-entry__hint{margin-top:7px;color:#9098a6;font-size:12px;line-height:18px}
.images{display:flex;gap:12px;margin:18px 0}
.images .el-image{width:110px;height:110px;border-radius:4px}
.handle-form{margin-top:20px}

.version-section + .version-section{margin-top:4px}
.version-section__title{margin:0 0 14px;padding-bottom:10px;border-bottom:1px solid #ebeef5;color:#303133;font-size:14px;font-weight:600;line-height:20px}
.version-form ::v-deep .el-form-item{margin-bottom:16px}
.version-form ::v-deep .el-form-item__label{padding:0 0 7px;color:#606266;font-weight:500;line-height:20px}
.version-form ::v-deep .el-form-item__content{line-height:normal}
.version-form ::v-deep .el-input__inner,.version-form ::v-deep .el-input-number{width:100%}
.version-form ::v-deep .el-input-number .el-input__inner{text-align:left}
.version-field-tip{margin-top:6px;color:#909399;font-size:12px;line-height:18px}
.version-form ::v-deep .el-textarea__inner{min-height:88px;line-height:1.55}
.version-form ::v-deep .el-input__count{line-height:20px}
.platform-choice{display:flex}
.platform-choice ::v-deep .el-radio-button__inner{min-width:94px;text-align:center}
.section-last-item{margin-bottom:0!important}
.package-upload{display:flex;align-items:center;gap:14px;min-height:40px}
.package-status{display:flex;align-items:center;gap:6px;min-width:0;color:#909399;font-size:13px}
.package-status i{font-size:15px;flex:none}
.package-status.is-ready{color:#67c23a}
.package-key{max-width:210px;overflow:hidden;color:#909399;text-overflow:ellipsis;white-space:nowrap}
.force-update-setting{display:flex;align-items:center;justify-content:space-between;min-height:68px;padding-top:21px}
.force-update-copy{display:flex;flex-direction:column;gap:5px;min-width:0}
.force-update-title{color:#606266;font-size:14px;font-weight:500}
.force-update-hint{color:#909399;font-size:12px;line-height:18px}
.status-select{width:100%}
@media screen and (max-width: 740px){
  .legal-entry__head{align-items:flex-start;flex-direction:column;gap:10px}
}
</style>
<style>
.app-version-dialog{max-height:calc(100vh - 48px);margin:24px auto!important;display:flex;flex-direction:column}
.app-version-dialog .el-dialog__header{flex:none;padding:22px 28px 10px}
.app-version-dialog .el-dialog__body{flex:1;min-height:0;overflow-y:auto;padding:14px 28px 8px}
.app-version-dialog .el-dialog__footer{flex:none;padding:12px 28px 22px}
@media screen and (max-width: 740px){
  .app-version-dialog{width:calc(100vw - 32px)!important}
  .app-version-dialog .el-dialog__header{padding:20px 20px 10px}
  .app-version-dialog .el-dialog__body{padding:14px 20px 8px}
  .app-version-dialog .el-dialog__footer{padding:12px 20px 20px}
}
</style>
<style scoped>
@media screen and (max-width: 740px){
  .version-form .el-row{display:block}
  .version-form .el-col{width:100%}
  .force-update-setting{min-height:60px;padding-top:0}
}
</style>

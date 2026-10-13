<template>
  <div class="app-container system-prompt-page">
    <el-card shadow="never" class="summary-card">
      <div class="summary-head">
        <div>
          <h2>AI客服系统提示词</h2>
          <span class="muted">管理 agent-system-prompt.md；审核通过后立即用于新发起的 AI 对话</span>
        </div>
        <el-button icon="el-icon-refresh" :loading="loading" @click="loadAll">刷新</el-button>
      </div>
    </el-card>

    <el-card shadow="never" class="prompt-card">
      <div slot="header" class="active-header">
        <div>
          <b v-if="current">当前生效版本 · V{{ current.versionNo }}</b>
          <b v-else>尚未初始化系统提示词</b>
          <el-tag v-if="current" size="mini" type="success" class="status-tag">已生效</el-tag>
        </div>
        <el-button v-if="current" type="primary" size="mini" icon="el-icon-edit" v-hasPermi="['agent:prompt:edit']" @click="createDraft">编辑为新草稿</el-button>
      </div>
      <template v-if="current">
        <div class="metadata-row">
          <span>正文 {{ current.contentLength || 0 }} 字</span>
          <span>发布人 {{ current.updateBy || current.createBy || '-' }}</span>
          <span>发布时间 {{ current.publishedAt || '-' }}</span>
          <span>最近更新 {{ current.updateTime || '-' }}</span>
        </div>
        <el-collapse v-model="previewOpen" class="active-preview">
          <el-collapse-item name="active">
            <template slot="title">查看当前生效提示词预览</template>
            <article class="knowledge-markdown-body prompt-preview" v-html="renderMarkdown(current.content)" />
          </el-collapse-item>
        </el-collapse>
      </template>
      <el-empty v-else description="应用启动后会从 agent-system-prompt.md 初始化 V1" :image-size="56" />
    </el-card>

    <el-card shadow="never" class="history-card">
      <el-tabs v-model="activeTab" @tab-click="handleTabClick">
        <el-tab-pane label="版本历史" name="versions">
          <el-table v-loading="versionsLoading" :data="versions" border size="small">
            <el-table-column label="版本" prop="versionNo" width="75" />
            <el-table-column label="来源版本" width="95">
              <template slot-scope="scope">{{ scope.row.sourceVersionId || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.status)">{{ statusLabel(scope.row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="正文长度" prop="contentLength" width="100" />
            <el-table-column label="创建人" prop="createBy" width="120" />
            <el-table-column label="创建时间" prop="createTime" min-width="150" />
            <el-table-column label="审核意见" prop="reviewOpinion" min-width="170" show-overflow-tooltip />
            <el-table-column label="审核时间" prop="reviewedAt" min-width="150" />
            <el-table-column label="生效时间" prop="publishedAt" min-width="150" />
            <el-table-column label="操作" width="310" fixed="right">
              <template slot-scope="scope">
                <el-button type="text" size="mini" v-hasPermi="['agent:prompt:query']" @click="viewVersion(scope.row.id)">查看</el-button>
                <el-button type="text" size="mini" v-if="current && scope.row.id !== current.id" v-hasPermi="['agent:prompt:query']" @click="compareVersion(scope.row.id)">对比</el-button>
                <el-button type="text" size="mini" v-if="scope.row.status === 'draft'" v-hasPermi="['agent:prompt:edit']" @click="editDraft(scope.row)">继续编辑</el-button>
                <el-button type="text" size="mini" v-if="scope.row.status === 'draft'" v-hasPermi="['agent:prompt:submit']" @click="submitVersion(scope.row)">提交审核</el-button>
                <el-button type="text" size="mini" v-if="scope.row.status === 'reviewing'" v-hasPermi="['agent:prompt:review']" @click="openReview(scope.row)">审核</el-button>
                <el-button type="text" size="mini" v-if="scope.row.status === 'published' && current && scope.row.id !== current.id" v-hasPermi="['agent:prompt:rollback']" @click="rollbackVersion(scope.row)">回滚</el-button>
              </template>
            </el-table-column>
          </el-table>
          <pagination v-show="versionTotal > 0" :total="versionTotal" :page.sync="versionQuery.pageNum" :limit.sync="versionQuery.pageSize" @pagination="loadVersions" />
        </el-tab-pane>

        <el-tab-pane v-hasPermi="['agent:prompt:log']" label="操作日志" name="logs">
          <el-table v-loading="logsLoading" :data="logs" border size="small">
            <el-table-column label="操作" prop="operationType" width="170">
              <template slot-scope="scope">{{ operationLabel(scope.row.operationType) }}</template>
            </el-table-column>
            <el-table-column label="版本" prop="versionId" width="90" />
            <el-table-column label="切换前版本" prop="beforeVersionId" width="110" />
            <el-table-column label="切换后版本" prop="afterVersionId" width="110" />
            <el-table-column label="结果" prop="operationResult" width="95">
              <template slot-scope="scope"><el-tag size="mini" :type="scope.row.operationResult === 'success' ? 'success' : 'danger'">{{ scope.row.operationResult === 'success' ? '成功' : '失败' }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作人" prop="operatorName" width="130" />
            <el-table-column label="时间" prop="createTime" min-width="160" />
          </el-table>
          <pagination v-show="logTotal > 0" :total="logTotal" :page.sync="logQuery.pageNum" :limit.sync="logQuery.pageSize" @pagination="loadLogs" />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog :title="editorTitle" :visible.sync="editorVisible" width="1200px" top="4vh" append-to-body custom-class="system-prompt-editor-dialog">
      <div class="editor-guidance">保存内容会保留原始 Markdown/HTML 标记；审核通过后立即切换新对话的基础提示词。</div>
      <el-row :gutter="18">
        <el-col :span="12">
          <div class="panel-title">提示词原文 <span>{{ editorContent.length }} / 200000</span></div>
          <el-input v-model="editorContent" type="textarea" :rows="26" maxlength="200000" show-word-limit class="prompt-source" />
        </el-col>
        <el-col :span="12">
          <div class="panel-title">安全预览</div>
          <div class="preview-scroll knowledge-markdown-body" v-html="editorPreview" />
        </el-col>
      </el-row>
      <div slot="footer">
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button v-hasPermi="['agent:prompt:edit']" :loading="saving" @click="saveDraft">保存草稿</el-button>
        <el-button v-hasPermi="['agent:prompt:submit']" type="primary" :loading="saving" @click="saveAndSubmit">保存并提交审核</el-button>
      </div>
    </el-dialog>

    <el-dialog title="审核系统提示词" :visible.sync="reviewVisible" width="640px" append-to-body>
      <el-alert title="审核通过后此版本会立即生效，并用于之后发起的 AI 对话。" type="warning" :closable="false" class="review-warning" />
      <el-input v-model="reviewOpinion" type="textarea" :rows="4" maxlength="2000" show-word-limit placeholder="审核意见（可选）" />
      <div slot="footer">
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="danger" v-hasPermi="['agent:prompt:review']" :loading="reviewing" @click="rejectCurrent">退回草稿</el-button>
        <el-button type="primary" v-hasPermi="['agent:prompt:review']" :loading="reviewing" @click="approveCurrent">审核通过并生效</el-button>
      </div>
    </el-dialog>

    <el-dialog title="提示词版本预览" :visible.sync="viewerVisible" width="1000px" append-to-body>
      <div class="viewer-meta">V{{ viewer.versionNo }} · {{ statusLabel(viewer.status) }} · {{ viewer.contentLength || 0 }} 字 · {{ viewer.createTime || '-' }}</div>
      <article class="knowledge-markdown-body viewer-content" v-html="viewerHtml" />
    </el-dialog>

    <el-dialog title="与当前生效版本对比" :visible.sync="compareVisible" width="1200px" top="5vh" append-to-body>
      <el-row :gutter="16">
        <el-col :span="12">
          <div class="panel-title">当前生效 · V{{ compareCurrent.versionNo }}</div>
          <pre class="compare-source">{{ compareCurrent.content }}</pre>
        </el-col>
        <el-col :span="12">
          <div class="panel-title">历史版本 · V{{ compareTarget.versionNo }}</div>
          <pre class="compare-source">{{ compareTarget.content }}</pre>
        </el-col>
      </el-row>
    </el-dialog>
  </div>
</template>

<script>
import {
  approvePromptVersion,
  createPromptDraft,
  getCurrentPrompt,
  getPromptVersion,
  listPromptOperationLogs,
  listPromptVersions,
  rejectPromptVersion,
  rollbackPromptVersion,
  submitPromptVersion as submitVersionRequest,
  updatePromptDraft,
} from '@/api/agent/systemPrompt'
import { renderKnowledgeMarkdown } from '@/utils/markdown'

export default {
  name: 'AgentSystemPrompt',
  data() {
    return {
      current: null,
      versions: [],
      versionTotal: 0,
      versionQuery: { pageNum: 1, pageSize: 10 },
      logs: [],
      logTotal: 0,
      logQuery: { pageNum: 1, pageSize: 10 },
      activeTab: 'versions',
      loading: false,
      versionsLoading: false,
      logsLoading: false,
      saving: false,
      reviewing: false,
      previewOpen: [],
      editorVisible: false,
      editorTitle: '',
      editorVersionId: null,
      editorContent: '',
      reviewVisible: false,
      reviewVersion: null,
      reviewOpinion: '',
      viewerVisible: false,
      viewer: {},
      compareVisible: false,
      compareCurrent: {},
      compareTarget: {},
    }
  },
  computed: {
    editorPreview() {
      return renderKnowledgeMarkdown(this.editorContent)
    },
    viewerHtml() {
      return renderKnowledgeMarkdown(this.viewer.content || '')
    },
  },
  created() {
    this.loadAll()
  },
  methods: {
    loadAll() {
      this.loading = true
      return Promise.all([this.loadCurrent(), this.loadVersions()]).finally(() => { this.loading = false })
    },
    loadCurrent() {
      return getCurrentPrompt().then(response => { this.current = response.data || null })
    },
    loadVersions() {
      this.versionsLoading = true
      return listPromptVersions(this.versionQuery).then(response => {
        this.versions = response.rows || []
        this.versionTotal = response.total || 0
      }).finally(() => { this.versionsLoading = false })
    },
    loadLogs() {
      this.logsLoading = true
      return listPromptOperationLogs(this.logQuery).then(response => {
        this.logs = response.rows || []
        this.logTotal = response.total || 0
      }).finally(() => { this.logsLoading = false })
    },
    handleTabClick(tab) {
      if (tab.name === 'logs') this.loadLogs()
    },
    createDraft() {
      createPromptDraft().then(response => {
        const draft = response.data || {}
        this.openEditor(draft.id, draft.versionNo, draft.content || '')
        this.$modal.msgSuccess(`已创建草稿 V${draft.versionNo}`)
        this.loadVersions()
      })
    },
    editDraft(version) {
      getPromptVersion(version.id).then(response => {
        const draft = response.data || {}
        this.openEditor(draft.id, draft.versionNo, draft.content || '')
      })
    },
    openEditor(id, versionNo, content) {
      this.editorVersionId = id
      this.editorContent = content
      this.editorTitle = `编辑系统提示词草稿 V${versionNo}`
      this.editorVisible = true
    },
    saveDraft() {
      return this.persistDraft().then(() => {
        this.$modal.msgSuccess('提示词草稿已保存')
        this.loadVersions()
      })
    },
    saveAndSubmit() {
      this.persistDraft().then(() => submitVersionRequest(this.editorVersionId)).then(() => {
        this.editorVisible = false
        this.$modal.msgSuccess('已提交审核')
        this.loadVersions()
      })
    },
    persistDraft() {
      if (!this.editorContent.trim()) {
        this.$modal.msgError('系统提示词不能为空')
        return Promise.reject(new Error('系统提示词不能为空'))
      }
      if (this.editorContent.length > 200000) {
        this.$modal.msgError('系统提示词不能超过 200000 个字符')
        return Promise.reject(new Error('系统提示词过长'))
      }
      if (this.saving) return Promise.reject(new Error('正在保存'))
      this.saving = true
      return updatePromptDraft(this.editorVersionId, { content: this.editorContent }).finally(() => { this.saving = false })
    },
    submitVersion(version) {
      this.$modal.confirm(`确认提交系统提示词 V${version.versionNo} 审核？`).then(() => submitVersionRequest(version.id)).then(() => {
        this.$modal.msgSuccess('已提交审核')
        this.loadVersions()
      }).catch(() => {})
    },
    openReview(version) {
      this.reviewVersion = version
      this.reviewOpinion = ''
      this.reviewVisible = true
    },
    approveCurrent() {
      if (!this.reviewVersion || this.reviewing) return
      this.reviewing = true
      approvePromptVersion(this.reviewVersion.id, { opinion: this.reviewOpinion }).then(() => {
        this.reviewVisible = false
        this.$modal.msgSuccess('审核通过，系统提示词已立即生效')
        return this.loadAll()
      }).finally(() => { this.reviewing = false })
    },
    rejectCurrent() {
      if (!this.reviewVersion || this.reviewing) return
      this.reviewing = true
      rejectPromptVersion(this.reviewVersion.id, { opinion: this.reviewOpinion }).then(() => {
        this.reviewVisible = false
        this.$modal.msgSuccess('已退回草稿')
        return this.loadVersions()
      }).finally(() => { this.reviewing = false })
    },
    viewVersion(id) {
      getPromptVersion(id).then(response => {
        this.viewer = response.data || {}
        this.viewerVisible = true
      })
    },
    compareVersion(id) {
      if (!this.current) return
      Promise.all([getPromptVersion(this.current.id), getPromptVersion(id)]).then(([currentResponse, targetResponse]) => {
        this.compareCurrent = currentResponse.data || {}
        this.compareTarget = targetResponse.data || {}
        this.compareVisible = true
      })
    },
    rollbackVersion(version) {
      this.$modal.confirm(`确认回滚到系统提示词 V${version.versionNo}？新发起的对话将立即使用该版本。`)
        .then(() => rollbackPromptVersion(version.id))
        .then(() => {
          this.$modal.msgSuccess(`已回滚到 V${version.versionNo}`)
          return this.loadAll()
        }).catch(() => {})
    },
    renderMarkdown(source) {
      return renderKnowledgeMarkdown(source || '')
    },
    statusLabel(status) {
      return ({ draft: '草稿', reviewing: '审核中', published: '已发布' })[status] || status || '-'
    },
    statusType(status) {
      return ({ draft: 'info', reviewing: 'warning', published: 'success' })[status] || 'info'
    },
    operationLabel(type) {
      return ({ bootstrap: '从文件初始化', create_draft: '创建草稿', update_draft: '保存草稿', submit: '提交审核', approve_publish: '审核通过并生效', reject: '退回草稿', rollback: '回滚版本' })[type] || type || '-'
    },
  },
}
</script>

<style lang="scss" scoped>
.summary-card, .prompt-card, .history-card { margin-bottom: 16px; }
.summary-head, .active-header { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.summary-head h2 { margin: 0 0 8px; font-size: 20px; font-weight: 500; }
.muted { color: #909399; font-size: 13px; }
.status-tag { margin-left: 8px; }
.metadata-row { display: flex; flex-wrap: wrap; gap: 20px; padding: 14px 0; color: #606266; font-size: 13px; }
.active-preview { margin-top: 8px; }
.prompt-preview { max-height: 58vh; overflow: auto; padding: 8px 12px; }
.editor-guidance { margin-bottom: 14px; color: #606266; }
.panel-title { display: flex; justify-content: space-between; margin-bottom: 8px; color: #303133; font-weight: 600; }
.panel-title span { color: #909399; font-size: 12px; font-weight: 400; }
.prompt-source ::v-deep textarea { font-family: Consolas, Monaco, monospace; font-size: 13px; line-height: 1.55; }
.preview-scroll { height: 520px; overflow: auto; border: 1px solid #ebeef5; border-radius: 4px; padding: 12px; }
.review-warning { margin-bottom: 16px; }
.viewer-meta { margin-bottom: 12px; color: #909399; }
.viewer-content { max-height: 65vh; overflow: auto; padding: 8px 12px; }
.compare-source { height: 62vh; overflow: auto; margin: 0; padding: 12px; border: 1px solid #ebeef5; background: #fafafa; white-space: pre-wrap; overflow-wrap: anywhere; font-family: Consolas, Monaco, monospace; font-size: 12px; line-height: 1.5; }
</style>

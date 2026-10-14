<template>
  <div class="app-container knowledge-page">
    <el-card shadow="never" class="summary-card">
      <div class="summary-head">
        <div>
          <h2>AI客服知识库</h2>
          <span class="muted">后台编辑、审核、索引与版本发布 customer-service-business-knowledge.md</span>
        </div>
        <el-button icon="el-icon-refresh" @click="loadAll">刷新</el-button>
      </div>
    </el-card>

    <el-card v-for="doc in documents" :key="doc.id" shadow="never" class="doc-card">
      <div slot="header" class="doc-header">
        <div><b>{{ doc.documentName }}</b><span class="muted"> {{ doc.documentKey }}</span></div>
        <div><el-tag size="mini" :type="statusType(doc.status)">{{ statusLabel(doc.status) }}</el-tag></div>
      </div>
      <el-row :gutter="16">
        <el-col :span="8"><div class="metric">生产版本 <strong>{{ doc.publishedVersionId || '-' }}</strong></div></el-col>
        <el-col :span="8"><div class="metric">发布策略 <strong>全量发布</strong></div></el-col>
        <el-col :span="8"><div class="metric">更新时间 <strong>{{ doc.updateTime || '-' }}</strong></div></el-col>
      </el-row>
      <div v-if="activeVersion(doc)" class="active-version-panel">
        <div class="active-version-head">
          <div>
            <b>当前已启用版本 · V{{ activeVersion(doc).versionNo }}</b>
            <el-tag size="mini" :type="statusType(activeVersion(doc).status)">{{ statusLabel(activeVersion(doc).status) }}</el-tag>
            <el-tag size="mini" effect="plain">{{ indexStatusLabel(activeVersion(doc).indexStatus) }}</el-tag>
          </div>
          <el-button size="mini" type="primary" icon="el-icon-edit" v-hasPermi="['agent:knowledge:edit']" @click="editPublished(doc)">编辑为新草稿</el-button>
        </div>
        <div class="active-version-metadata">
          <span>运行状态 {{ runtimeStatusLabel() }}</span><span>全量发布</span><span>分段数 {{ activeVersion(doc).chunkCount || 0 }}</span><span>正文 {{ activeVersion(doc).contentLength || 0 }} 字</span><span>发布时间 {{ activeVersion(doc).publishedAt || '-' }}</span><span>最近更新 {{ activeVersion(doc).updateTime || '-' }}</span>
        </div>
        <el-collapse v-model="activePreviewIds" class="active-version-preview">
          <el-collapse-item :name="String(doc.id)">
            <template slot="title">查看当前启用版本正文预览</template>
            <article class="knowledge-markdown-body active-version-content" v-html="renderMarkdown(activeVersion(doc).content)" />
          </el-collapse-item>
        </el-collapse>
      </div>
      <el-empty v-else description="当前尚未启用知识库版本" :image-size="52" class="active-version-empty" />
      <div class="actions">
        <el-button size="mini" type="primary" icon="el-icon-plus" v-hasPermi="['agent:knowledge:add']" @click="openNew(doc)">新建草稿</el-button>
        <el-button size="mini" icon="el-icon-time" v-hasPermi="['agent:knowledge:query']" @click="openVersions(doc)">版本历史</el-button>
        <el-button size="mini" icon="el-icon-info" v-hasPermi="['agent:knowledge:query']" @click="openRetentionPreview(doc)">向量保留预览</el-button>
        <el-button size="mini" icon="el-icon-search" v-hasPermi="['agent:knowledge:query']" @click="openSearch(doc)">检索测试</el-button>
        <el-button size="mini" icon="el-icon-document" v-hasPermi="['agent:knowledge:log']" @click="openLogs(doc)">操作日志</el-button>
      </div>
    </el-card>

    <el-dialog title="知识库版本历史" :visible.sync="versionsVisible" width="1080px" append-to-body>
      <el-table :data="versions" border size="small">
        <el-table-column label="版本" prop="versionNo" width="70" />
        <el-table-column label="来源版本" width="100"><template slot-scope="s">{{ sourceVersionLabel(s.row.sourceVersionId) }}</template></el-table-column>
        <el-table-column label="状态" width="110"><template slot-scope="s"><el-tag size="mini" :type="statusType(s.row.status)">{{ statusLabel(s.row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="索引" width="100"><template slot-scope="s">{{ indexStatusLabel(s.row.indexStatus) }}</template></el-table-column>
        <el-table-column label="内容长度" prop="contentLength" width="100" />
        <el-table-column label="创建时间" prop="createTime" />
        <el-table-column label="操作" width="470">
          <template slot-scope="s">
            <el-button type="text" size="mini" @click="viewVersion(s.row.id)">查看</el-button>
            <el-button type="text" size="mini" v-if="s.row.status === 'draft'" v-hasPermi="['agent:knowledge:edit']" @click="editVersion(s.row)">编辑</el-button>
            <el-button type="text" size="mini" v-hasPermi="['agent:knowledge:add']" @click="copy(s.row.id)">复制为新草稿</el-button>
            <el-button type="text" size="mini" v-if="s.row.status === 'draft'" v-hasPermi="['agent:knowledge:submit']" @click="submit(s.row.id)">提交审核</el-button>
            <el-button type="text" size="mini" v-if="s.row.status === 'reviewing'" v-hasPermi="['agent:knowledge:review']" @click="review(s.row)">审核</el-button>
            <el-button type="text" size="mini" v-if="s.row.status === 'approved' || s.row.status === 'failed'" v-hasPermi="['agent:knowledge:index']" @click="buildIndex(s.row.id)">构建索引</el-button>
            <el-button type="text" size="mini" v-if="s.row.status === 'indexed'" v-hasPermi="['agent:knowledge:release']" @click="release(s.row)">发布</el-button>
            <template v-if="releaseFor(s.row)">
              <el-button type="text" size="mini" v-hasPermi="['agent:knowledge:rollback']" @click="rollback(releaseFor(s.row))">回滚</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog :title="editorTitle" :visible.sync="editorVisible" width="1000px" append-to-body>
      <el-form :model="editor" label-width="90px">
        <el-form-item label="文档名称"><el-input v-model="editor.documentName" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="editor.description" /></el-form-item>
        <el-form-item label="Markdown"><el-input v-model="editor.content" class="knowledge-editor-textarea" type="textarea" :rows="22" maxlength="2000000" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="editorVisible = false">取消</el-button><el-button type="primary" v-hasPermi="['agent:knowledge:edit']" @click="saveEditor">保存草稿</el-button></div>
    </el-dialog>

    <el-dialog title="审核知识库版本" :visible.sync="reviewVisible" width="600px" append-to-body>
      <el-input v-model="reviewOpinion" type="textarea" :rows="4" placeholder="审核意见（拒绝时必填）" />
      <div slot="footer"><el-button @click="reviewVisible = false">取消</el-button><el-button type="danger" v-hasPermi="['agent:knowledge:review']" @click="reject">拒绝</el-button><el-button type="primary" v-hasPermi="['agent:knowledge:review']" @click="approve">通过</el-button></div>
    </el-dialog>

    <el-dialog title="发布知识库版本" :visible.sync="releaseVisible" width="430px" append-to-body>
      <div class="release-confirm-text">此版本将立即发布给全部用户，并替换当前生效版本。</div>
      <div slot="footer"><el-button @click="releaseVisible = false">取消</el-button><el-button type="primary" @click="doRelease">确认发布</el-button></div>
    </el-dialog>

    <el-dialog title="检索测试" :visible.sync="searchVisible" width="920px" top="5vh" append-to-body custom-class="knowledge-search-dialog">
      <el-input v-model="question" placeholder="输入用户问题" @keyup.enter.native="search"><el-button slot="append" icon="el-icon-search" @click="search">检索</el-button></el-input>
      <el-empty v-if="searched && !hits.length" description="暂无命中内容" :image-size="80" />
      <el-table v-else :data="hits" border size="small" class="search-table" max-height="560">
        <el-table-column label="标题" prop="title" width="180" />
        <el-table-column label="相似度" prop="score" width="90" />
        <el-table-column label="版本" width="90"><template slot-scope="s">V{{ s.row.versionNo || '-' }}</template></el-table-column>
        <el-table-column label="命中内容" min-width="320"><template slot-scope="s"><div class="knowledge-hit-content" v-html="renderMarkdown(s.row.content)" /></template></el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog title="操作日志" :visible.sync="logsVisible" width="950px" append-to-body>
      <el-table :data="logs" border size="small">
        <el-table-column label="操作" width="140"><template slot-scope="s">{{ operationLabel(s.row.operationType) }}</template></el-table-column>
        <el-table-column label="结果" width="100"><template slot-scope="s">{{ operationResultLabel(s.row.operationResult) }}</template></el-table-column>
        <el-table-column label="操作人" prop="operatorName" width="120" />
        <el-table-column label="变更前状态" min-width="230"><template slot-scope="s">{{ operationSummaryLabel(s.row.beforeSummary) }}</template></el-table-column>
        <el-table-column label="变更后状态" min-width="230"><template slot-scope="s">{{ operationSummaryLabel(s.row.afterSummary) }}</template></el-table-column>
        <el-table-column label="时间" prop="createTime" width="160" />
      </el-table>
      <pagination v-show="logTotal > 0" :total="logTotal" :page.sync="logQuery.pageNum" :limit.sync="logQuery.pageSize" :auto-scroll="false" @pagination="getLogs" />
    </el-dialog>

    <el-dialog title="知识库向量保留预览" :visible.sync="retentionVisible" width="900px" append-to-body>
      <div v-loading="retentionLoading">
        <el-alert
          :title="retentionPreview.cleanupEnabled ? '定时清理已启用' : '当前仅预览，定时清理未启用'"
          :description="`保留最近 ${retentionPreview.keepPublishedVersions || 3} 个发布版本；版本退出线上满 ${retentionPreview.minimumSupersededAgeDays || 30} 天后进入候选。此页面只读，不会删除向量。`"
          :type="retentionPreview.cleanupEnabled ? 'warning' : 'info'"
          :closable="false"
          show-icon
        />
        <el-table :data="retentionNamespaceRows" border size="small" class="retention-table">
          <el-table-column label="Redis 命名空间" prop="label" />
          <el-table-column label="Key 数" prop="count" width="120" />
        </el-table>
        <el-table :data="retentionPreview.candidates || []" border size="small" class="retention-table">
          <el-table-column label="候选版本" min-width="180"><template slot-scope="s">{{ candidateVersionLabel(s.row) }}</template></el-table-column>
          <el-table-column label="向量前缀" prop="indexPrefix" min-width="180" />
          <el-table-column label="预计切片数" prop="vectorCount" width="110" />
          <el-table-column label="最早退出时间" prop="oldestReleaseEnd" min-width="160" />
        </el-table>
        <el-empty v-if="!retentionLoading && !(retentionPreview.candidates || []).length" description="当前没有可清理的历史向量" :image-size="72" />
      </div>
      <div slot="footer"><el-button @click="retentionVisible = false">关闭</el-button></div>
    </el-dialog>

    <el-dialog
      :visible.sync="viewerVisible"
      :title="viewerTitle"
      width="1000px"
      top="5vh"
      append-to-body
      custom-class="knowledge-viewer-dialog"
      destroy-on-close
      @closed="closeViewer"
    >
      <div class="knowledge-viewer" v-loading="viewerLoading" element-loading-text="正在加载版本内容">
        <div v-if="viewerError" class="knowledge-viewer-state knowledge-viewer-error">
          <i class="el-icon-warning-outline" />
          <span>{{ viewerError }}</span>
        </div>
        <div v-else-if="!viewerLoading && !viewer.html" class="knowledge-viewer-state">
          <i class="el-icon-document-delete" />
          <span>当前版本暂无可展示的 Markdown 内容</span>
        </div>
        <template v-else>
          <div class="knowledge-viewer-scroll" tabindex="0" aria-label="Markdown 文档内容">
            <article class="knowledge-markdown-body" v-html="viewer.html" />
          </div>
        </template>
      </div>
      <div slot="footer" class="knowledge-viewer-footer">
        <span v-if="viewer.versionNo" class="knowledge-viewer-version">版本 {{ viewer.versionNo }} · {{ viewer.contentLength || 0 }} 字</span>
        <el-button @click="viewerVisible = false">关闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { listDocuments, listVersions, listReleases, getVersion, addVersion, updateVersion, copyVersion, createDraftFromPublished, submitVersion, approveVersion, rejectVersion, indexVersion, releaseVersion, rollbackRelease, runtimeStatus, testSearch, listOperationLogs, getRetentionPreview } from '@/api/agent/knowledge'
import { parseKnowledgeMarkdown, renderKnowledgeMarkdown } from '@/utils/markdown'

export default {
  name: 'AgentKnowledge',
  data() {
    return {
      documents: [], versions: [], releases: [], currentDoc: null, activeVersions: {}, activePreviewIds: [], runtime: null,
      versionsVisible: false, editorVisible: false, reviewVisible: false, releaseVisible: false, searchVisible: false, logsVisible: false,
      retentionVisible: false, retentionLoading: false,
      retentionPreview: { cleanupEnabled: false, keepPublishedVersions: 3, minimumSupersededAgeDays: 30, redisNamespaceCounts: {}, candidates: [] },
      viewerVisible: false, viewerLoading: false, viewerError: '', viewer: { meta: {}, html: '', versionNo: '', contentLength: 0 },
      editor: {}, editorTitle: '', reviewVersion: null, reviewOpinion: '', releaseVersionRow: null,
      question: '', hits: [], searched: false, logs: [], logTotal: 0, logQuery: { pageNum: 1, pageSize: 10 }
    }
  },
  computed: {
    viewerTitle() { return this.viewer.versionNo ? `版本 ${this.viewer.versionNo} · Markdown 阅读` : 'Markdown 阅读' },
    retentionNamespaceRows() {
      const labels = { active: '当前配置前缀', 'legacy-v2': '旧前缀 v2', 'legacy-v3': '旧前缀 v3', 'legacy-unversioned': '无版本前缀' }
      return Object.keys(this.retentionPreview.redisNamespaceCounts || {}).map(key => ({
        label: labels[key] || key,
        count: this.retentionPreview.redisNamespaceCounts[key]
      }))
    }
  },
  created() { this.loadAll() },
  methods: {
    loadAll() {
      listDocuments().then(r => {
        const documents = r.data || []
        this.documents = documents
        this.activeVersions = {}
        Promise.all([runtimeStatus(), ...documents.filter(d => d.publishedVersionId).map(d => getVersion(d.publishedVersionId))]).then(([runtime, ...versions]) => {
          this.runtime = runtime.data || null
          documents.filter(d => d.publishedVersionId).forEach((d, index) => this.$set(this.activeVersions, d.id, versions[index].data || null))
        })
      })
    },
    openVersions(d) { this.currentDoc = d; Promise.all([listVersions(d.id), listReleases(d.id)]).then(([v, rel]) => { this.versions = v.data || []; this.releases = rel.data || []; this.versionsVisible = true }) },
    openRetentionPreview(d) {
      this.currentDoc = d
      this.retentionVisible = true
      this.retentionLoading = true
      getRetentionPreview().then(r => { this.retentionPreview = r.data || this.retentionPreview })
        .finally(() => { this.retentionLoading = false })
    },
    candidateVersionLabel(candidate) {
      const versions = candidate.versionNumbers || []
      return versions.length ? versions.map(versionNo => `V${versionNo}`).join('、') : (candidate.versionIds || []).join('、')
    },
    openNew(d) { this.currentDoc = d; this.editor = { documentName: d.documentName, description: d.description, content: '## 新主题\n\n' }; this.editorTitle = '新建知识库草稿'; this.editorVisible = true },
    editVersion(v) { getVersion(v.id).then(r => { this.editor = { versionId: v.id, documentName: this.currentDoc.documentName, description: this.currentDoc.description, content: r.data.content }; this.editorTitle = `编辑版本 ${v.versionNo}`; this.editorVisible = true }) },
    saveEditor() { const fn = this.editor.versionId ? updateVersion(this.editor.versionId, this.editor) : addVersion(this.currentDoc.id, this.editor); fn.then(() => { this.$modal.msgSuccess('草稿已保存'); this.editorVisible = false; this.openVersions(this.currentDoc); this.loadAll() }) },
    viewVersion(id) {
      this.viewer = { meta: {}, html: '', versionNo: '', contentLength: 0 }
      this.viewerError = ''
      this.viewerLoading = true
      this.viewerVisible = true
      getVersion(id).then(r => {
        const version = r.data || {}
        const rendered = parseKnowledgeMarkdown(version.content)
        this.viewer = { ...rendered, versionNo: version.versionNo, contentLength: version.contentLength || (version.content && version.content.length) || 0 }
      }).catch(error => {
        this.viewerError = error && error.__alreadyNotified ? '版本内容加载失败，请稍后重试' : (error.message || '版本内容加载失败，请稍后重试')
      }).finally(() => { this.viewerLoading = false })
    },
    closeViewer() { this.viewerLoading = false; this.viewerError = ''; this.viewer = { meta: {}, html: '', versionNo: '', contentLength: 0 } },
    renderMarkdown(content) { return renderKnowledgeMarkdown(content) },
    activeVersion(d) { return this.activeVersions[d.id] },
    sourceVersionLabel(sourceVersionId) { const source = this.versions.find(v => v.id === sourceVersionId); return source ? `V${source.versionNo}` : (sourceVersionId ? `记录 #${sourceVersionId}` : '-') },
    editPublished(d) {
      createDraftFromPublished(d.id).then(r => {
        const version = r.data || {}
        this.currentDoc = d
        this.editor = { versionId: version.id, documentName: d.documentName, description: d.description, content: version.content }
        this.editorTitle = `编辑当前启用版本 V${version.sourceVersionId || d.publishedVersionId}（新草稿 V${version.versionNo}）`
        this.editorVisible = true
        this.$modal.msgSuccess('已基于当前启用版本创建新草稿')
        this.loadAll()
      })
    },
    copy(id) { copyVersion(id).then(() => { this.$modal.msgSuccess('已复制为新草稿'); this.openVersions(this.currentDoc) }) },
    submit(id) { submitVersion(id).then(() => { this.$modal.msgSuccess('已提交审核'); this.openVersions(this.currentDoc) }) },
    review(v) { this.reviewVersion = v; this.reviewOpinion = ''; this.reviewVisible = true },
    approve() { approveVersion(this.reviewVersion.id, { opinion: this.reviewOpinion }).then(() => { this.reviewVisible = false; this.$modal.msgSuccess('审核通过'); this.openVersions(this.currentDoc) }) },
    reject() { rejectVersion(this.reviewVersion.id, { opinion: this.reviewOpinion }).then(() => { this.reviewVisible = false; this.$modal.msgSuccess('已退回草稿'); this.openVersions(this.currentDoc) }) },
    buildIndex(id) { indexVersion(id).then(() => { this.$modal.msgSuccess('索引构建完成'); this.openVersions(this.currentDoc) }) },
    release(v) { this.releaseVersionRow = v; this.releaseVisible = true },
    doRelease() { releaseVersion(this.releaseVersionRow.id, { rolloutPercent: 100 }).then(() => { this.releaseVisible = false; this.$modal.msgSuccess('已全量发布'); this.openVersions(this.currentDoc); this.loadAll() }) },
    releaseFor(v) { return this.releases.find(r => r.versionId === v.id && r.status === 'published') },
    rollback(r) { this.$modal.confirm('确认回滚到发布前的稳定版本？').then(() => rollbackRelease(r.id, {})).then(() => { this.$modal.msgSuccess('已回滚'); this.openVersions(this.currentDoc); this.loadAll() }).catch(() => {}) },
    openSearch(d) { this.currentDoc = d; this.question = ''; this.hits = []; this.searched = false; this.searchVisible = true },
    search() { if (!this.question || !this.currentDoc) return; if (!this.currentDoc.publishedVersionId) { this.$modal.msgWarning('当前知识库尚未启用可检索版本'); return }; testSearch({ question: this.question, documentId: this.currentDoc.id, versionId: this.currentDoc.publishedVersionId }).then(r => { this.hits = r.data || []; this.searched = true }) },
    openLogs(d) { this.currentDoc = d; this.logQuery = { pageNum: 1, pageSize: 10 }; this.logsVisible = true; this.getLogs() },
    getLogs() { if (!this.currentDoc) return; listOperationLogs({ documentId: this.currentDoc.id, ...this.logQuery }).then(r => { this.logs = r.rows || []; this.logTotal = r.total || 0 }) },
    operationLabel(type) { return ({ create_draft: '新建草稿', edit_draft: '编辑草稿', copy_version: '复制为新草稿', edit_published_as_draft: '编辑当前启用版本', submit: '提交审核', approve: '审核通过', reject: '审核驳回', index: '构建索引', release: '发布版本', promote: '扩大灰度', pause: '暂停灰度', rollback: '回滚版本', vector_cleanup: '清理历史向量' })[type] || '未知操作' },
    operationResultLabel(result) { return ({ success: '操作成功', failed: '操作失败' })[result] || '结果未知' },
    operationSummaryLabel(summary) {
      if (!summary) return '-'
      if (Object.prototype.hasOwnProperty.call({ draft: true, reviewing: true, approved: true, indexing: true, indexed: true, canary: true, published: true, failed: true, paused: true, rolled_back: true }, summary)) return `链路状态：${this.statusLabel(summary)}`
      const versionSummary = /^([a-z_]+):([0-9a-f]+):(\d+)$/.exec(summary)
      if (versionSummary) return `链路状态：${this.statusLabel(versionSummary[1])}；内容长度：${versionSummary[3]} 字`
      const rolloutSummary = /^([a-z_]+):(\d+)$/.exec(summary)
      if (rolloutSummary && this.statusLabel(rolloutSummary[1]) !== rolloutSummary[1]) return `链路状态：${this.statusLabel(rolloutSummary[1])}；灰度比例：${rolloutSummary[2]}%`
      if (/^\d+$/.test(summary)) return `关联版本：${summary}`
      return summary
    },
    indexStatusLabel(status) { return ({ not_indexed: '未构建索引', indexing: '索引构建中', indexed: '索引已完成', failed: '索引失败', cleaning: '向量清理中', cleanup_failed: '向量清理失败', cleaned: '向量已清理' })[status] || '索引状态未知' },
    runtimeStatusLabel() { return this.runtime && this.runtime.indexed ? '运行中' : '未就绪' },
     statusLabel(s) { return ({ draft: '草稿', reviewing: '审核中', approved: '已通过', indexing: '索引中', indexed: '已索引', canary: '灰度中', published: '已发布', failed: '失败', paused: '已暂停', rolled_back: '已回滚', superseded: '已被新版本替代' })[s] || s || '-' },
    statusType(s) { return ({ published: 'success', canary: 'warning', approved: 'primary', failed: 'danger', paused: 'info', rolled_back: 'info' })[s] || '' }
  }
}
</script>

<style scoped>
.knowledge-page { background: #f5f7fa; min-height: calc(100vh - 84px); }
.summary-card, .doc-card { margin-bottom: 14px; }
.summary-head, .doc-header { display: flex; justify-content: space-between; align-items: center; gap: 16px; }
.summary-head h2 { margin: 0 0 8px; }
.muted { color: #909399; font-size: 12px; }
.release-confirm-text { color: #606266; line-height: 1.7; }
.metric { padding: 12px; background: #f8fafc; color: #606266; }
.metric strong { float: right; color: #303133; }
.active-version-panel { margin-top: 16px; padding: 14px 16px; background: #f8fafc; border: 1px solid #dfe6ee; border-radius: 6px; }
.active-version-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.active-version-head b { margin-right: 8px; color: #303133; }
.active-version-head .el-tag + .el-tag { margin-left: 6px; }
.active-version-metadata { display: flex; flex-wrap: wrap; gap: 8px 18px; margin-top: 12px; color: #606266; font-size: 12px; line-height: 1.7; }
.active-version-preview { margin-top: 12px; border-top: 1px solid #e4e7ed; border-bottom: 0; }
.active-version-preview >>> .el-collapse-item__header { height: 36px; color: #409eff; background: transparent; border-bottom: 0; }
.active-version-preview >>> .el-collapse-item__wrap { background: transparent; border-bottom: 0; }
.active-version-preview >>> .el-collapse-item__content { padding-bottom: 0; }
.active-version-content { max-width: none; max-height: 460px; padding: 12px 4px 0; overflow: auto; }
.active-version-empty { padding: 8px 0 0; }
.actions { padding-top: 16px; }
.search-table { margin-top: 18px; }
.retention-table { margin-top: 12px; }
@media screen and (max-width: 768px) {
  .active-version-head { align-items: flex-start; flex-direction: column; }
}
</style>

<style>
.knowledge-viewer-dialog { max-width: calc(100vw - 32px); margin-bottom: 0 !important; }
.knowledge-editor-textarea .el-textarea__inner { padding-bottom: 32px; }
.knowledge-editor-textarea .el-input__count { right: 12px; bottom: 7px; }
.knowledge-viewer-dialog .el-dialog__body { padding: 0 24px; }
.knowledge-viewer { min-height: 180px; }
.knowledge-viewer-scroll { box-sizing: border-box; height: min(64vh, 680px); overflow: auto; padding: 2px 12px 24px 2px; outline: none; }
.knowledge-viewer-scroll:focus-visible { box-shadow: inset 0 0 0 2px rgba(64, 158, 255, .35); }
.knowledge-markdown-body { max-width: 75ch; margin: 0 auto; color: #303133; font-size: 14px; line-height: 1.8; overflow-wrap: anywhere; word-break: break-word; }
.knowledge-markdown-body h1, .knowledge-markdown-body h2, .knowledge-markdown-body h3, .knowledge-markdown-body h4 { color: #1f2d3d; line-height: 1.35; margin: 1.5em 0 .65em; font-weight: 600; }
.knowledge-markdown-body h1 { font-size: 24px; margin-top: .25em; }
.knowledge-markdown-body h2 { font-size: 20px; padding-bottom: 6px; border-bottom: 1px solid #ebeef5; }
.knowledge-markdown-body h3 { font-size: 16px; }
.knowledge-markdown-body p, .knowledge-markdown-body ul, .knowledge-markdown-body ol, .knowledge-markdown-body blockquote, .knowledge-markdown-body pre, .knowledge-markdown-body table { margin: 0 0 14px; }
.knowledge-markdown-body ul, .knowledge-markdown-body ol { padding-left: 26px; }
.knowledge-markdown-body li + li { margin-top: 4px; }
.knowledge-markdown-body blockquote { padding: 8px 16px; color: #606266; background: #f8fafc; border-left: 3px solid #c0c4cc; }
.knowledge-markdown-body a { color: #409eff; text-decoration: underline; text-underline-offset: 2px; }
.knowledge-markdown-body a:focus, .knowledge-markdown-body a:hover { color: #337ecc; }
.knowledge-markdown-body hr { margin: 24px 0; border: 0; border-top: 1px solid #ebeef5; }
.knowledge-markdown-body table { display: block; width: 100%; overflow-x: auto; border-collapse: collapse; }
.knowledge-markdown-body th, .knowledge-markdown-body td { min-width: 100px; padding: 8px 12px; border: 1px solid #ebeef5; text-align: left; vertical-align: top; }
.knowledge-markdown-body th { color: #303133; background: #f5f7fa; font-weight: 600; }
.knowledge-markdown-body code { padding: 2px 5px; color: #c03639; background: #fef0f0; border-radius: 3px; font-family: Consolas, Monaco, monospace; font-size: 12px; }
.knowledge-markdown-body pre { max-width: 100%; padding: 14px 16px; overflow-x: auto; color: #e6edf3; background: #24292f; border-radius: 4px; white-space: pre-wrap; word-break: break-word; }
.knowledge-markdown-body pre code { padding: 0; color: inherit; background: transparent; border-radius: 0; white-space: inherit; }
.knowledge-markdown-body img { max-width: 100%; height: auto; }
.knowledge-viewer-state { display: flex; min-height: 180px; align-items: center; justify-content: center; gap: 8px; color: #909399; }
.knowledge-viewer-error { color: #f56c6c; }
.knowledge-viewer-footer { display: flex; align-items: center; justify-content: space-between; }
.knowledge-viewer-version { color: #909399; font-size: 12px; }
.knowledge-search-dialog .el-dialog__body { max-height: calc(90vh - 130px); overflow: auto; }
.knowledge-hit-content { padding: 4px 0; color: #606266; line-height: 1.6; overflow-wrap: anywhere; word-break: break-word; }
.knowledge-hit-content .knowledge-markdown-body { max-width: none; font-size: 13px; }
.knowledge-hit-content .knowledge-markdown-body h1, .knowledge-hit-content .knowledge-markdown-body h2, .knowledge-hit-content .knowledge-markdown-body h3 { margin: 4px 0 8px; font-size: 14px; border: 0; padding: 0; }
.knowledge-hit-content .knowledge-markdown-body p, .knowledge-hit-content .knowledge-markdown-body ul, .knowledge-hit-content .knowledge-markdown-body ol { margin-bottom: 6px; }
@media screen and (max-width: 768px) {
  .knowledge-viewer-dialog { width: calc(100vw - 20px) !important; margin-top: 5vh !important; }
  .knowledge-viewer-dialog .el-dialog__body { padding: 0 14px; }
  .knowledge-viewer-scroll { height: 68vh; padding-right: 6px; }
  .knowledge-markdown-body { font-size: 14px; }
  .knowledge-viewer-footer { gap: 8px; }
  .knowledge-viewer-version { max-width: 65%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
}
</style>

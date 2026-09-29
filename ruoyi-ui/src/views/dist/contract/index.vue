<template>
  <div class="app-container contract-center">
    <div class="summary-strip" aria-label="合同状态统计">
      <button class="summary-item" :class="{ active: !query.contractStatus }" type="button" @click="switchStatus()">
        <span>全部</span><strong>{{ summary.total || 0 }}</strong>
      </button>
      <button v-for="item in statusOptions" :key="item.value" class="summary-item" :class="{ active: query.contractStatus === item.value }" type="button" @click="switchStatus(item.value)">
        <span>{{ item.label }}</span><strong>{{ countStatus(item.value) }}</strong>
      </button>
      <button class="summary-item summary-item--warning" :class="{ active: query.archiveStatus === 'failed' }" type="button" @click="switchArchiveFailed">
        <span>归档异常</span><strong>{{ countArchive('failed') }}</strong>
      </button>
    </div>

    <el-tabs v-model="activeType" class="contract-tabs" @tab-click="changeType">
      <el-tab-pane label="全部类型" name="__all__" />
      <el-tab-pane v-for="item in typeOptions" :key="item.value" :label="item.label" :name="item.value" />
    </el-tabs>

    <el-form ref="queryForm" :inline="true" :model="query" class="query-form" size="small">
      <el-form-item label="关键词" prop="keyword">
        <el-input v-model="query.keyword" clearable placeholder="编号、标题、签署人或业务编号" @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="状态" prop="contractStatus">
        <el-select v-model="query.contractStatus" clearable placeholder="全部状态">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="归档" prop="archiveStatus">
        <el-select v-model="query.archiveStatus" clearable placeholder="全部归档状态">
          <el-option v-for="item in archiveOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="签署服务" prop="providerCode">
        <el-select v-model="query.providerCode" clearable placeholder="全部签署服务">
          <el-option label="本地模拟签署" value="local_simulation" />
          <el-option label="企宗电子签" value="qizong" />
          <el-option label="线下签约证明" value="offline_proof" />
        </el-select>
      </el-form-item>
      <el-form-item label="签署来源" prop="confirmSource">
        <el-select v-model="query.confirmSource" clearable placeholder="全部签署来源">
          <el-option label="本地模拟签署" value="local_simulation" />
          <el-option label="企宗电子签回调" value="qizong_callback" />
          <el-option label="历史人工确认" value="app_manual_confirm" />
          <el-option label="后台审核" value="admin_review" />
          <el-option label="企宗状态查询" value="qizong_reconciliation" />
          <el-option label="企宗历史合同补录" value="qizong_history_import" />
        </el-select>
      </el-form-item>
      <el-form-item label="签约主体" prop="companyId">
        <el-select v-model="query.companyId" clearable filterable placeholder="全部主体">
          <el-option v-for="item in companies" :key="item.id" :label="item.companyName" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="签署时间" prop="signedRange">
        <el-date-picker v-model="signedRange" type="datetimerange" value-format="yyyy-MM-dd HH:mm:ss" range-separator="至" start-placeholder="开始时间" end-placeholder="结束时间" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
        <el-button icon="el-icon-connection" v-hasPermi="['dist:contract:resource']" @click="openResources">电子签资源</el-button>
        <el-button icon="el-icon-document-add" v-hasPermi="['dist:contract:import']" @click="openHistoryImport">补录企宗历史合同</el-button>
        <el-button icon="el-icon-download" v-hasPermi="['dist:contract:export']" @click="handleExport">导出台账</el-button>
      </el-form-item>
    </el-form>

    <div class="readiness" :class="{ 'readiness--blocked': readiness && !readiness.ready }">
      <span>当前默认签署服务：{{ providerLabel(readiness && readiness.defaultProvider) }}</span>
      <span v-if="readiness && readiness.ready" class="readiness-state">配置可用</span>
      <span v-else-if="readiness && readiness.blockers && readiness.blockers.length">{{ readiness.blockers.join('；') }}</span>
    </div>

    <el-table v-loading="loading" :data="rows" border class="contract-table">
      <el-table-column label="合同编号" min-width="178" show-overflow-tooltip>
        <template slot-scope="scope"><div>{{ scope.row.contractNo }}</div><small>{{ scope.row.contractTitle || '-' }}</small></template>
      </el-table-column>
      <el-table-column label="类型" width="118"><template slot-scope="scope"><el-tag size="mini">{{ typeLabel(scope.row.contractType) }}</el-tag></template></el-table-column>
      <el-table-column label="甲乙方" min-width="190" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.partyAName || '-' }}</div><small>{{ scope.row.partyBName || '-' }}</small></template></el-table-column>
      <el-table-column label="签署人" min-width="118"><template slot-scope="scope"><div>{{ scope.row.signerName || '-' }}</div><small>{{ scope.row.signerPhoneMasked || '-' }}</small></template></el-table-column>
      <el-table-column label="业务关联" min-width="118"><template slot-scope="scope"><div>{{ scope.row.bizId ? bizLabel(scope.row.bizType) : '待关联' }}</div><small v-if="scope.row.bizId">#{{ scope.row.bizId }}</small></template></el-table-column>
      <el-table-column label="签署进度" width="122"><template slot-scope="scope"><el-tag size="mini" :type="signatureProgressType(scope.row.signatureProgressStatus, scope.row.contractStatus)">{{ scope.row.signProgressText || statusLabel(scope.row.contractStatus, scope.row.contractStatusText) }}</el-tag></template></el-table-column>
      <el-table-column label="签署服务" width="142"><template slot-scope="scope"><el-tag size="mini" effect="plain">{{ providerLabel(scope.row.providerCode) }}</el-tag><small v-if="scope.row.electronicSignChannelVersion">渠道 V{{ scope.row.electronicSignChannelVersion }}</small></template></el-table-column>
      <el-table-column label="签署时间" width="166"><template slot-scope="scope">{{ parseTime(scope.row.signedAt) || '-' }}</template></el-table-column>
      <el-table-column label="归档" width="98"><template slot-scope="scope"><el-tag size="mini" :type="archiveType(scope.row.archiveStatus)">{{ archiveLabel(scope.row.archiveStatus) }}</el-tag></template></el-table-column>
      <el-table-column label="操作" fixed="right" width="305">
        <template slot-scope="scope">
          <el-button type="text" size="mini" v-hasPermi="['dist:contract:query']" @click="openDetail(scope.row)">详情</el-button>
          <el-button v-if="canAssociateBusiness(scope.row)" type="text" size="mini" v-hasPermi="['dist:contract:import']" @click="openBusinessAssociation(scope.row)">补充关联</el-button>
          <el-button v-if="scope.row.providerCode === 'qizong' && scope.row.providerFlowId" type="text" size="mini" v-hasPermi="['dist:contract:sync']" @click="refreshQizongStatus(scope.row)">查询企宗</el-button>
          <el-button v-if="scope.row.archiveStatus === 'ready'" type="text" size="mini" v-hasPermi="['dist:contract:preview']" @click="preview(scope.row)">预览</el-button>
          <el-button v-if="scope.row.archiveStatus === 'ready'" type="text" size="mini" v-hasPermi="['dist:contract:download']" @click="downloadContract(scope.row)">下载</el-button>
          <el-button v-if="scope.row.providerCode === 'qizong' && scope.row.contractStatus === 'signed' && ['pending', 'failed'].includes(scope.row.archiveStatus)" type="text" size="mini" :class="{ danger: scope.row.archiveStatus === 'failed' }" v-hasPermi="['dist:contract:archive']" @click="retryArchive(scope.row)">{{ scope.row.archiveStatus === 'failed' ? '重试归档' : '立即归档' }}</el-button>
          <el-button v-if="scope.row.contractStatus === 'pending_sign' && scope.row.providerCode === 'qizong'" type="text" size="mini" v-hasPermi="['dist:contract:cancel']" @click="cancelPending(scope.row)">撤销</el-button>
          <el-button v-if="canRebuildRegionPromotion(scope.row)" type="text" size="mini" class="danger" v-hasPermi="['dist:contract:rebuild']" @click="rebuildRegionPromotion(scope.row)">重建区域协议</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="getList" />

    <el-drawer title="合同详情" :visible.sync="detailVisible" size="650px" append-to-body>
      <div v-if="detail" class="detail-body">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="合同编号">{{ detail.contractNo }}</el-descriptions-item>
          <el-descriptions-item label="合同类型">{{ typeLabel(detail.contractType) }}</el-descriptions-item>
          <el-descriptions-item label="合同状态">{{ statusLabel(detail.contractStatus, detail.contractStatusText) }}</el-descriptions-item>
          <el-descriptions-item label="签署进度">{{ detail.signProgressText || statusLabel(detail.contractStatus, detail.contractStatusText) }}</el-descriptions-item>
          <el-descriptions-item label="签署进度状态">{{ detail.confirmSource === 'qizong_history_import' && detail.signatureProgressStatus === 'unknown' ? providerStatusLabel(detail.providerStatus) : signatureProgressLabel(detail.signatureProgressStatus) }}</el-descriptions-item>
          <el-descriptions-item label="签约主体">{{ detail.partyAName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="签约相对方">{{ detail.partyBName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="签署人">{{ detail.signerName || '-' }} {{ detail.signerPhoneMasked || '' }}</el-descriptions-item>
          <el-descriptions-item label="业务关联">{{ detail.bizId ? `${bizLabel(detail.bizType)} #${detail.bizId}` : '待关联' }}</el-descriptions-item>
          <el-descriptions-item label="模板版本">{{ detail.templateCode || '-' }} {{ detail.templateVersion || '' }}</el-descriptions-item>
          <el-descriptions-item label="签署服务">{{ providerLabel(detail.providerCode) }}</el-descriptions-item>
          <el-descriptions-item label="冻结渠道版本">{{ detail.electronicSignChannelVersion ? 'V' + detail.electronicSignChannelVersion : (detail.providerCode === 'local_simulation' ? '测试模拟' : '-') }}</el-descriptions-item>
          <el-descriptions-item label="模板快照">{{ detail.templateSnapshotComplete ? '完整' : '不完整' }}</el-descriptions-item>
          <el-descriptions-item label="主体快照">{{ detail.subjectSnapshotComplete ? '完整' : '不完整' }}</el-descriptions-item>
          <el-descriptions-item label="签署可用性"><el-tag size="mini" :type="detail.signingAllowed ? 'success' : 'danger'">{{ detail.signingAllowed ? '允许发起' : '已阻断' }}</el-tag></el-descriptions-item>
          <el-descriptions-item v-if="detail.blockingReason" label="阻断原因">{{ detail.blockingReason }}（{{ detail.suggestedAction || '请联系管理员' }}）</el-descriptions-item>
          <el-descriptions-item label="流程状态">{{ providerStatusLabel(detail.providerStatus) }}</el-descriptions-item>
          <el-descriptions-item label="签署流程号">{{ detail.providerFlowId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="企宗文档号">{{ detail.providerDocumentId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="流程更新时间">{{ parseTime(detail.providerStatusChangedAt) || '-' }}</el-descriptions-item>
          <el-descriptions-item label="最近请求编号">{{ detail.providerRequestId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="最近回调编号">{{ detail.providerCallbackMessageId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="签署时间">{{ parseTime(detail.signedAt) || '-' }}</el-descriptions-item>
          <el-descriptions-item label="归档">{{ archiveLabel(detail.archiveStatus) }} {{ detail.archivedAt ? ' / ' + parseTime(detail.archivedAt) : '' }}</el-descriptions-item>
          <el-descriptions-item label="归档重试">{{ detail.archiveRetryCount || 0 }} 次{{ detail.archiveNextRetryAt ? ' / 下次 ' + parseTime(detail.archiveNextRetryAt) : '' }}</el-descriptions-item>
          <el-descriptions-item label="文件摘要"><span class="hash">{{ detail.archiveFileSha256 || '-' }}</span></el-descriptions-item>
          <el-descriptions-item v-if="detail.archiveError" label="归档异常">{{ detail.archiveError }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="canAssociateBusiness(detail)" class="detail-actions"><el-button size="small" type="primary" plain v-hasPermi="['dist:contract:import']" @click="openBusinessAssociation(detail)">补充业务关联</el-button></div>
        <section class="detail-section"><h3>参与方</h3><el-table :data="detail.participants || []" size="mini" border><el-table-column label="名称" prop="participantName" min-width="120" /><el-table-column label="参与方类型" width="98"><template slot-scope="scope">{{ participantTypeLabel(scope.row.participantType) }}</template></el-table-column><el-table-column label="角色" width="108"><template slot-scope="scope">{{ participantRoleLabel(scope.row.participantRole) }}</template></el-table-column><el-table-column label="签署状态" width="96"><template slot-scope="scope">{{ participantStatusLabel(scope.row.signStatus) }}</template></el-table-column><el-table-column label="签署时间" width="150"><template slot-scope="scope">{{ parseTime(scope.row.signedAt) || '-' }}</template></el-table-column></el-table></section>
        <section class="detail-section"><h3>冻结业务快照</h3><div v-if="detail.snapshot && detail.snapshot.parseStatus === 'normal'" class="snapshot-groups"><section v-for="(section, index) in detail.snapshot.sections" :key="index" class="snapshot-section"><h4>{{ section.title }}</h4><el-descriptions v-if="section.layout === 'descriptions'" :column="1" border size="small"><el-descriptions-item v-for="(field, fieldIndex) in section.fields" :key="fieldIndex" :label="field.label">{{ field.value || '-' }}</el-descriptions-item></el-descriptions><div v-else class="snapshot-table-wrap"><table class="snapshot-table"><thead><tr><th v-for="(header, headerIndex) in section.tableHeaders" :key="headerIndex">{{ header }}</th></tr></thead><tbody><tr v-for="(row, rowIndex) in section.tableRows" :key="rowIndex"><td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell || '-' }}</td></tr></tbody></table></div></section></div><el-alert v-else :title="detail.snapshot && detail.snapshot.message ? detail.snapshot.message : '该合同未保存可展示的冻结业务快照。'" type="info" :closable="false" show-icon /></section>
      </div>
    </el-drawer>
    <el-dialog title="补充合同业务关联" :visible.sync="businessAssociationVisible" width="560px" append-to-body @closed="resetBusinessAssociation">
      <el-form ref="businessAssociationForm" :model="businessAssociation" :rules="businessAssociationRules" label-width="110px" size="small">
        <el-form-item label="合同类型"><el-tag size="small">{{ typeLabel(detail && detail.contractType) }}</el-tag></el-form-item>
        <el-form-item v-if="isRegionalAssociationType" label="关联类型" prop="bizType"><el-select v-model="businessAssociation.bizType" placeholder="选择关联类型" @change="loadAssociationOptions"><el-option label="代理账号" value="DIST_USER_ROLE" /><el-option v-if="detail && detail.contractType !== 'region_operation'" label="区域资格申请" value="REGION_PROMOTION_APPLICATION" /></el-select></el-form-item>
        <el-form-item label="业务对象" prop="bizId"><el-select v-model="businessAssociation.bizId" filterable remote reserve-keyword :remote-method="searchAssociationOptions" :loading="associationOptionsLoading" placeholder="搜索并选择本地业务对象"><el-option v-for="item in associationOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item>
      </el-form>
      <span slot="footer"><el-button @click="businessAssociationVisible = false">取消</el-button><el-button type="primary" :loading="businessAssociationSaving" @click="submitBusinessAssociation">保存关联</el-button></span>
    </el-dialog>
    <el-dialog title="企宗电子签资源状态" :visible.sync="resourceVisible" width="860px" append-to-body>
      <div v-loading="resourceLoading" class="resource-panel">
        <el-alert :title="resourceMessage()" :type="resourceReady() ? 'success' : 'warning'" :closable="false" show-icon />
        <h3>企业与签署配置</h3>
        <el-table :data="resources.companies || []" size="mini" border><el-table-column label="主体" prop="companyName" min-width="160" /><el-table-column label="企宗主体" prop="organizationName" min-width="160" /><el-table-column label="印章" width="86"><template slot-scope="scope">{{ scope.row.sealConfigured ? '已配置' : '未配置' }}</template></el-table-column><el-table-column label="签署人" width="86"><template slot-scope="scope">{{ scope.row.signerConfigured ? '已配置' : '未配置' }}</template></el-table-column><el-table-column label="状态" prop="status" width="100" /></el-table>
        <h3>已引用流程配置</h3>
        <el-table :data="resources.flowConfigs || []" size="mini" border><el-table-column label="配置编码" prop="configCode" min-width="170" /><el-table-column label="合同类型" prop="contractType" min-width="120" /><el-table-column label="企宗模板" prop="templateCode" min-width="180" /><el-table-column label="版本" prop="templateVersion" width="90" /><el-table-column label="状态" prop="status" width="100" /></el-table>
        <h3>当前模板主体关联</h3>
        <el-table :data="resources.templateMappings || []" size="mini" border>
          <el-table-column label="合同类型" prop="contractType" min-width="150" />
          <el-table-column label="主体" prop="companyName" min-width="150" />
          <el-table-column label="模板编码" prop="templateCode" min-width="170" />
          <el-table-column label="版本" prop="templateVersion" width="100" />
          <el-table-column label="绑定数" prop="bindingCount" width="70" />
          <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.ready ? 'success' : 'danger'">{{ scope.row.ready ? '可用' : '不可用' }}</el-tag></template></el-table-column>
        </el-table>
        <el-alert v-if="resources.pendingRepairCount" :title="`有 ${resources.pendingRepairCount} 份待签合同缺少模板或主体快照，请逐条撤销后重新生成。`" type="warning" :closable="false" show-icon />
        <p class="resource-note">新合同只读取“分公司管理 → 电子合同模板”的主体关联；旧流程配置和渠道配置仅供历史审计，不参与运行时路由。</p>
      </div>
    </el-dialog>

    <el-dialog title="补录企宗历史合同" :visible.sync="historyImportVisible" width="680px" append-to-body @closed="resetHistoryImport">
      <el-form ref="historyImportForm" :model="historyImport" :rules="historyImportRules" label-width="110px" size="small">
        <el-form-item label="签约主体" prop="companyId"><el-select v-model="historyImport.companyId" filterable placeholder="选择已配置企宗企业身份的主体" style="width: 100%" @change="historyPreview = null"><el-option v-for="item in historyCompanyOptions" :key="item.id" :label="`${item.companyName}（${item.companyType}）`" :value="item.id"><span>{{ item.companyName }}（{{ item.companyType }}）</span><span class="history-company-openid">{{ item.qizongOrganizationOpenId }}</span></el-option></el-select></el-form-item>
        <el-form-item label="企宗 FlowId" prop="flowId"><el-input v-model.trim="historyImport.flowId" maxlength="64" placeholder="粘贴企宗合同流程编号" @input="historyPreview = null" /></el-form-item>
        <el-form-item label="合同类型" prop="contractType"><el-select v-model="historyImport.contractType" placeholder="请选择合同类型" @change="historyPreview = null"><el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      </el-form>
      <div v-if="historyPreview" class="history-preview">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="企宗合同名称">{{ historyPreview.flowName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="企宗流程状态">{{ providerStatusLabel(historyPreview.flowStatus) }}</el-descriptions-item>
          <el-descriptions-item label="实际企宗主体">{{ historyPreview.companyName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="本地业务关联">补录后可补充</el-descriptions-item>
          <el-descriptions-item label="本地记录">{{ historyPreview.alreadyImported ? `已关联 #${historyPreview.existingRecordId}` : '尚未补录' }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="historyPreview.participants || []" size="mini" border class="history-preview-table">
          <el-table-column label="签署方" prop="participantRoleName" width="100" />
          <el-table-column label="名称" prop="participantName" min-width="130" />
          <el-table-column label="手机号" prop="participantMobileMasked" width="120" />
          <el-table-column label="签署状态" width="100"><template slot-scope="scope">{{ participantStatusLabel(scope.row.signStatus) }}</template></el-table-column>
          <el-table-column label="签署时间" width="150"><template slot-scope="scope">{{ parseTime(scope.row.signedAt) || '-' }}</template></el-table-column>
        </el-table>
        <el-alert class="history-import-note" title="查询将使用所选主体后台保存的企宗企业 OpenId 和经办人 ID；确认后登记企宗合同及状态，本地业务对象可在合同详情中补充。" type="info" :closable="false" show-icon />
      </div>
      <span slot="footer">
        <el-button @click="historyImportVisible = false">取消</el-button>
        <el-button :loading="historyPreviewLoading" @click="loadHistoryPreview">查询并核对</el-button>
        <el-button v-if="historyPreview && !historyPreview.alreadyImported" type="primary" :loading="historyImporting" @click="submitHistoryImport">确认补录</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { getContractSummary, listContract, getContract, getContractPreviewUrl, getContractDownloadUrl, retryContractArchive, getContractProviderReadiness, getQizongResources, cancelContract, rebuildRegionPromotionContract, refreshQizongContractStatus, previewQizongHistory, importQizongHistory, completeContractBusinessAssociation } from '@/api/dist/contract'
import { listDistCompanyOptions } from '@/api/dist/company'
import { listCarOrder } from '@/api/dist/order'
import { listDistStoreAll } from '@/api/dist/store'
import { listDistUser } from '@/api/dist/user'
import request from '@/utils/request'

const defaultQuery = () => ({ pageNum: 1, pageSize: 20, keyword: undefined, contractType: undefined, contractStatus: 'signed', providerCode: undefined, confirmSource: undefined, archiveStatus: undefined, companyId: undefined, signedBegin: undefined, signedEnd: undefined })

export default {
  name: 'DistContract',
  data() {
    return {
      loading: false, rows: [], total: 0, query: defaultQuery(), signedRange: [], activeType: '__all__', companies: [], detail: null, detailVisible: false, readiness: null, resourceVisible: false, resourceLoading: false, resources: {},
      historyImportVisible: false, historyPreviewLoading: false, historyImporting: false,
      historyImport: { flowId: '', contractType: '', companyId: null }, historyPreview: null,
      businessAssociationVisible: false, businessAssociationSaving: false, businessAssociation: { bizType: '', bizId: null }, associationOptions: [], associationOptionsLoading: false,
      historyImportRules: {
        companyId: [{ required: true, message: '请选择企宗签约主体', trigger: 'change' }],
        flowId: [{ required: true, message: '请输入企宗 FlowId', trigger: 'blur' }],
        contractType: [{ required: true, message: '请选择合同类型', trigger: 'change' }]
      },
      businessAssociationRules: { bizType: [{ required: true, message: '请选择关联类型', trigger: 'change' }], bizId: [{ required: true, message: '请选择业务对象', trigger: 'change' }] },
      summary: { total: 0, contractStatusCounts: {}, archiveStatusCounts: {} },
      statusOptions: [{ label: '待签署', value: 'pending_sign' }, { label: '已签署', value: 'signed' }, { label: '已取消', value: 'cancelled' }],
      typeOptions: [{ label: '车辆购车买卖合同', value: 'car_purchase' }, { label: '分销商授权及转介绍奖励合同', value: 'distributor_authorization' }, { label: '劳务合同', value: 'marketing_manager' }, { label: '城市标准门店合作服务协议', value: 'store_cooperation' }, { label: '区域授权书', value: 'area_authorization' }, { label: '区域运营协议', value: 'region_operation' }, { label: '区县级事业合伙人服务协议', value: 'district_operation' }, { label: '市级事业合伙人服务协议', value: 'city_operation' }, { label: '省级事业合伙人服务协议', value: 'province_operation' }],
      archiveOptions: [{ label: '等待签署', value: 'waiting_signature' }, { label: '待归档', value: 'pending' }, { label: '处理中', value: 'processing' }, { label: '已归档', value: 'ready' }, { label: '归档失败', value: 'failed' }, { label: '无需归档', value: 'not_required' }]
    }
  },
  computed: {
    isRegionalAssociationType() { return this.detail && ['region_operation', 'province_operation', 'city_operation', 'district_operation'].includes(this.detail.contractType) },
    historyCompanyOptions() { return this.companies.filter(item => item.qizongStatus === 'ready') },
  },
  created() { this.getList(); this.getSummary(); this.getCompanies(); this.getReadiness() },
  methods: {
    currentQuery(includePage = true) { const query = { ...this.query }; const range = this.signedRange || []; query.signedBegin = range[0]; query.signedEnd = range[1]; if (!query.contractType || query.contractType === '__all__') delete query.contractType; if (!includePage) { delete query.pageNum; delete query.pageSize } return query },
    getList() { this.loading = true; listContract(this.currentQuery()).then(res => { const page = res.data || {}; this.rows = page.records || []; this.total = Number(page.total || 0) }).finally(() => { this.loading = false }) },
    getSummary() { getContractSummary(this.currentQuery(false)).then(res => { this.summary = res.data || { total: 0, contractStatusCounts: {}, archiveStatusCounts: {} } }) },
    getCompanies() { listDistCompanyOptions().then(res => { this.companies = res.data || [] }) },
    getReadiness() { getContractProviderReadiness().then(res => { this.readiness = res.data || null }) },
    handleQuery() { this.query.pageNum = 1; this.getList(); this.getSummary() },
    resetQuery() { this.query = defaultQuery(); this.signedRange = []; this.activeType = '__all__'; this.handleQuery() },
    changeType() { this.query.contractType = this.activeType === '__all__' ? undefined : this.activeType; this.handleQuery() },
    switchStatus(status) { this.query.contractStatus = status || undefined; this.query.archiveStatus = undefined; this.handleQuery() },
    switchArchiveFailed() { this.query.archiveStatus = this.query.archiveStatus === 'failed' ? undefined : 'failed'; this.handleQuery() },
    countStatus(value) { return Number((this.summary.contractStatusCounts || {})[value] || 0) },
    countArchive(value) { return Number((this.summary.archiveStatusCounts || {})[value] || 0) },
    typeLabel(value) { const item = this.typeOptions.find(x => x.value === value); return item ? item.label : (value ? '其他合同' : '-') },
    statusLabel(value, text) { if (text) return text; const item = this.statusOptions.find(x => x.value === value); return item ? item.label : (value ? '未知合同状态' : '-') },
    signatureProgressLabel(value) { return ({ waiting_owner: '待车主签署', waiting_party_a: '待甲方签署', partially_signed: '部分签署', completed: '签署完成', terminal: '签署终止', unknown: '待核对', conflict: '状态待核对' })[value] || (value ? '待核对' : '-') },
    signatureProgressType(value, contractStatus) { return value === 'completed' || contractStatus === 'signed' ? 'success' : (value === 'conflict' ? 'danger' : 'warning') },
    providerLabel(value) { return { local_simulation: '本地模拟签署', qizong: '企宗电子签', offline_proof: '线下签约证明' }[value] || (value ? '未知签署服务' : '-') },
    providerStatusLabel(value) { return { not_started: '未发起', creating: '创建中', signing: '签署中', init: '待签署', part: '签署中', all: '已签署', willexpire: '即将过期', reject: '已拒签', cancel: '已撤回', deadline: '已过期', relieved: '已解除', invalid: '已失效', exception: '流程异常', completed: '已完成', deposit_refunded: '定金已退回', qualification_lost: '资格失效', manager_qualification_lost: '营销经理资格失效', store_application_replaced: '门店申请已替换', termination_required: '需人工终止' }[value] || (value ? '未知流程状态' : '-') },
    participantTypeLabel(value) { return { organization: '企业', person: '个人' }[value] || (value ? '未知参与方类型' : '-') },
    participantRoleLabel(value) { return { company: '签约主体', buyer: '购车人', applicant: '申请人', marketing_manager: '营销经理', party_a_company: '甲方企业', party_b_company: '乙方企业' }[value] || (value ? '未知参与方角色' : '-') },
    participantStatusLabel(value) { return { pending: '待签署', signing: '签署中', signed: '已签署', rejected: '已拒签', failed: '签署失败', cancelled: '已取消' }[value] || (value ? '未知签署状态' : '-') },
    archiveLabel(value) { const item = this.archiveOptions.find(x => x.value === value); return item ? item.label : (value || '-') },
    archiveType(value) { return { ready: 'success', failed: 'danger', processing: 'warning', pending: 'warning', waiting_signature: 'info', not_required: 'info' }[value] || 'info' },
    bizLabel(value) { return { car_order: '购车订单', dist_user_role: '用户角色', dist_store: '门店', region_operation: '区域运营', region_promotion_application: '区域资格申请', province_operation: '省级事业合伙人', city_operation: '市级事业合伙人', district_operation: '区县级事业合伙人', marketing_manager: '营销经理', store_cooperation: '门店合作', area_authorization: '区域授权', distributor_authorization: '分销商授权', test_electronic_sign: '电子签测试' }[value] || (value ? '其他业务' : '待关联') },
    openDetail(row) { getContract(row.id).then(res => { this.detail = res.data || null; this.detailVisible = true }) },
    refreshQizongStatus(row) {
      this.$modal.confirm(`将按企宗流程 ${row.providerFlowId} 查询最新签署状态并同步本地参与方。`).then(() => refreshQizongContractStatus(row.id))
        .then(res => { this.$modal.msgSuccess('企宗签署状态已查询'); this.getList(); this.getSummary(); if (this.detail && this.detail.id === row.id) this.openDetail(row) })
        .catch(() => {})
    },
    openHistoryImport() { this.historyImportVisible = true },
    resetHistoryImport() {
      this.historyImport = { flowId: '', contractType: '', companyId: null }
      this.historyPreview = null
      if (this.$refs.historyImportForm) this.$refs.historyImportForm.resetFields()
    },
    loadHistoryPreview() {
      this.$refs.historyImportForm.validate(valid => {
        if (!valid) return
        this.historyPreviewLoading = true
        previewQizongHistory(this.historyImportPayload())
          .then(res => { this.historyPreview = res.data || null })
          .finally(() => { this.historyPreviewLoading = false })
      })
    },
    submitHistoryImport() {
      if (!this.historyPreview || this.historyPreview.alreadyImported) return
      this.$modal.confirm(`确认将企宗流程 ${this.historyImport.flowId} 登记到合同台账？业务关联可稍后补充。`)
        .then(() => { this.historyImporting = true; return importQizongHistory(this.historyImportPayload()) })
        .then(res => { this.$modal.msgSuccess('企宗历史合同已补录'); this.historyImportVisible = false; this.getList(); this.getSummary(); this.detail = res.data || null; this.detailVisible = true })
        .catch(() => {})
        .finally(() => { this.historyImporting = false })
    },
    historyImportPayload() { return { ...this.historyImport, contractType: (this.historyImport.contractType || '').toUpperCase() } },
    canAssociateBusiness(row) { return row && row.providerCode === 'qizong' && row.confirmSource === 'qizong_history_import' && !row.bizId },
    openBusinessAssociation(row) {
      this.detail = row
      this.businessAssociation = { bizType: ({ car_purchase: 'CAR_ORDER', distributor_authorization: 'CAR_ORDER', store_cooperation: 'DIST_STORE', marketing_manager: 'DIST_USER_ROLE', area_authorization: 'DIST_USER_ROLE' })[row.contractType] || '', bizId: null }
      this.businessAssociationVisible = true
      this.associationOptions = []
      if (this.businessAssociation.bizType) this.loadAssociationOptions()
    },
    resetBusinessAssociation() {
      this.businessAssociation = { bizType: '', bizId: null }
      this.associationOptions = []
      if (this.$refs.businessAssociationForm) this.$refs.businessAssociationForm.resetFields()
    },
    searchAssociationOptions(keyword) { this.loadAssociationOptions(keyword) },
    loadAssociationOptions(keyword) {
      const type = this.detail && this.detail.contractType
      const bizType = this.businessAssociation.bizType
      if (!type || !bizType) { this.associationOptions = []; return }
      this.associationOptionsLoading = true
      let task
      if (bizType === 'CAR_ORDER') {
        task = listCarOrder({ pageNum: 1, pageSize: 50, orderNo: keyword || '', orderType: 'new_car' }).then(res => ((res.data || {}).records || []).map(x => ({ id: x.id, label: `${x.orderNo || x.id} · ${x.customerName || ''}` })))
      } else if (bizType === 'DIST_STORE') {
        task = listDistStoreAll().then(res => (res.data || []).map(x => ({ id: x.id, label: x.storeName || String(x.id) })))
      } else if (bizType === 'REGION_PROMOTION_APPLICATION') {
        task = request({ url: '/dist-region-promotion/applications', method: 'get', params: { status: 'approved' } }).then(res => (res.data || []).filter(x => x.targetLevel && x.targetLevel.toLowerCase() === type.replace('_operation', '')).map(x => ({ id: x.id, label: `#${x.id} ${x.targetLevel} ${x.applicantName || ''} ${x.storeName || ''}` })))
      } else {
        task = listDistUser({ pageNum: 1, pageSize: 100, keyword: keyword || '' }).then(res => { const data = res.data || {}; return (data.records || []).map(x => ({ id: x.id || x.userId, label: `${x.realName || x.username || x.id} · ${x.phone || ''}` })) })
      }
      Promise.resolve(task).then(options => { this.associationOptions = options || [] }).finally(() => { this.associationOptionsLoading = false })
    },
    submitBusinessAssociation() {
      this.$refs.businessAssociationForm.validate(valid => {
        if (!valid || !this.detail) return
        this.businessAssociationSaving = true
        const payload = { ...this.businessAssociation, bizType: String(this.businessAssociation.bizType || '').toUpperCase() }
        completeContractBusinessAssociation(this.detail.id, payload)
          .then(res => { this.$modal.msgSuccess('业务关联已补充'); this.businessAssociationVisible = false; this.detail = res.data || this.detail; this.detailVisible = true; this.getList(); this.getSummary() })
          .catch(() => {})
          .finally(() => { this.businessAssociationSaving = false })
      })
    },
    cancelPending(row) { this.$modal.confirm(`确认撤销合同 ${row.contractNo}？撤销后将不能继续签署。`).then(() => cancelContract(row.id)).then(() => { this.$modal.msgSuccess('合同已撤销'); this.getList(); this.getSummary(); this.getReadiness() }).catch(() => {}) },
    canRebuildRegionPromotion(row) { return row && row.bizType === 'region_promotion_application' && ['pending_sign', 'cancelled'].includes(row.contractStatus) },
    rebuildRegionPromotion(row) {
        this.$prompt(`请输入重建原因。系统将先撤销合同 ${row.contractNo} 的企宗流程，并永久保留旧合同审计记录。`, '重建区域经营协议', {
        confirmButtonText: '确认重建',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '请输入 1-500 字恢复原因',
        inputValidator: value => {
          const reason = String(value || '').trim()
          if (!reason) return '重建原因不能为空'
          if (reason.length > 500) return '重建原因不能超过500个字符'
          return true
        }
      }).then(({ value }) => rebuildRegionPromotionContract(row.id, String(value).trim()))
        .then(res => {
          const result = res.data || {}
          this.$modal.msgSuccess(`区域协议已重建，新合同记录 #${result.newRecordId || '-'}`)
          this.detailVisible = false
          this.detail = null
          this.getList()
          this.getSummary()
          this.getReadiness()
        }).catch(() => {})
    },
    openResources() { this.resourceVisible = true; this.resourceLoading = true; getQizongResources().then(res => { this.resources = res.data || {} }).finally(() => { this.resourceLoading = false }) },
    resourceReady() { return !!(this.resources.readiness && this.resources.readiness.ready) },
    resourceMessage() { const readiness = this.resources.readiness || {}; return readiness.ready ? '企宗电子签配置可用。' : ((readiness.blockers || []).join('；') || '正在读取企宗电子签配置状态。') },
    preview(row) { const previewWindow = window.open('about:blank', '_blank'); if (!previewWindow) { this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试'); return } previewWindow.opener = null; getContractPreviewUrl(row.id).then(res => { previewWindow.location.replace(res.data) }).catch(() => previewWindow.close()) },
    downloadContract(row) { getContractDownloadUrl(row.id).then(res => { const link = document.createElement('a'); link.href = res.data; link.style.display = 'none'; document.body.appendChild(link); link.click(); document.body.removeChild(link) }) },
    retryArchive(row) { this.$modal.confirm(`确认重新归档合同 ${row.contractNo}？`).then(() => retryContractArchive(row.id)).then(() => { this.$modal.msgSuccess('已加入归档队列'); this.getList(); this.getSummary() }).catch(() => {}) },
    handleExport() { this.download('/dist-contract/export', this.currentQuery(false), '合同台账.xlsx') }
  }
}
</script>

<style scoped>
.contract-center { min-width: 0; }
.history-preview-table { margin-top: 12px; }.history-import-note { margin-top: 12px; }.history-company-openid { float: right; margin-left: 18px; color: #909399; font-size: 12px; }
.summary-strip { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin-bottom: 14px; border: 1px solid #e4e7ed; background: #fff; }
.summary-item { display: flex; min-width: 0; align-items: center; justify-content: space-between; min-height: 58px; padding: 10px 14px; border: 0; border-right: 1px solid #ebeef5; background: #fff; color: #606266; cursor: pointer; text-align: left; transition: background-color .18s ease, color .18s ease; }
.summary-item:last-child { border-right: 0; }.summary-item:hover,.summary-item.active { background: #ecf5ff; color: #409eff; }.summary-item strong { color: #303133; font-size: 22px; font-variant-numeric: tabular-nums; }.summary-item--warning strong { color: #e6a23c; }
.contract-tabs { margin-bottom: 10px; }.query-form { margin-bottom: 12px; padding: 12px 12px 0; border: 1px solid #ebeef5; background: #fafbfc; }.query-form .el-input,.query-form .el-select { width: 178px; }.query-form .el-date-editor { width: 322px; }
.readiness { display: flex; gap: 10px; align-items: center; min-height: 32px; margin-bottom: 10px; padding: 0 10px; border: 1px solid #e1f3d8; background: #f0f9eb; color: #529b2e; font-size: 12px; }.readiness--blocked { border-color: #fde2e2; background: #fef0f0; color: #f56c6c; }.readiness-state { font-weight: 600; }
.contract-table small { display: block; overflow: hidden; color: #909399; font-size: 12px; line-height: 18px; text-overflow: ellipsis; white-space: nowrap; }.danger { color: #f56c6c; }.detail-body { padding: 0 20px 24px; }.detail-section { margin-top: 20px; }.detail-section h3,.resource-panel h3 { margin: 0 0 10px; color: #303133; font-size: 14px; }.hash { word-break: break-all; }.snapshot-groups { display: grid; gap: 16px; }.snapshot-section { min-width: 0; }.snapshot-section h4 { margin: 0 0 8px; color: #606266; font-size: 13px; font-weight: 600; }.snapshot-table-wrap { max-height: 300px; overflow: auto; border: 1px solid #ebeef5; }.snapshot-table { width: 100%; min-width: 460px; border-collapse: collapse; color: #606266; font-size: 12px; line-height: 1.55; }.snapshot-table th,.snapshot-table td { padding: 8px 10px; border-right: 1px solid #ebeef5; border-bottom: 1px solid #ebeef5; text-align: left; vertical-align: top; word-break: break-word; }.snapshot-table th { position: sticky; top: 0; background: #f5f7fa; color: #303133; font-weight: 600; }.snapshot-table th:last-child,.snapshot-table td:last-child { border-right: 0; }.snapshot-table tr:last-child td { border-bottom: 0; }.resource-panel { display: grid; gap: 16px; }.resource-panel h3 { margin-bottom: -6px; }.resource-note { margin: 0; color: #909399; font-size: 12px; line-height: 1.6; }.sign-url-input { margin-top: 14px; }
@media (max-width: 992px) { .summary-strip { grid-template-columns: repeat(3, minmax(0, 1fr)); }.summary-item:nth-child(3) { border-right: 0; }.query-form .el-input,.query-form .el-select,.query-form .el-date-editor { width: 100%; } }
@media (max-width: 768px) { .summary-strip { grid-template-columns: repeat(2, minmax(0, 1fr)); }.summary-item { border-bottom: 1px solid #ebeef5; }.summary-item:nth-child(2n) { border-right: 0; }.contract-table { width: max-content; min-width: 100%; }.detail-body { padding: 0 12px 20px; } }
</style>

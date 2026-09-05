<template>
  <div class="app-container">
    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch" label-width="92px">
      <el-form-item label="门店名称" prop="storeName">
        <el-input v-model="queryParams.storeName" placeholder="请输入门店名称" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="合同状态" prop="contractStatus">
        <el-select v-model="queryParams.contractStatus" placeholder="请选择合同状态" clearable>
          <el-option v-for="item in contractStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="门店状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择门店状态" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:user:add']">新增门店</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" v-hasPermi="['dist:store:export']">导出</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-badge :value="pendingCount" :hidden="pendingCount === 0" class="pending-audit-badge">
          <el-button type="danger" plain icon="el-icon-s-check" size="mini" @click="filterPending">待审核</el-button>
        </el-badge>
      </el-col>
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="storeList">
      <el-table-column label="门店ID" align="center" prop="id" width="90" />
      <el-table-column label="门店名称" align="center" prop="storeName" :show-overflow-tooltip="true" />
      <el-table-column label="门店管理员" align="center" prop="managerName" :show-overflow-tooltip="true" />
      <el-table-column label="管理员手机号" align="center" prop="managerPhone" width="130" />
      <el-table-column label="推广来源" align="left" min-width="210">
        <template slot-scope="scope">
          <div v-if="scope.row.referrerName" class="referrer-source">
            <div class="referrer-source__person" :title="scope.row.referrerName">
              <i class="el-icon-user-solid" />
              <span>{{ scope.row.referrerName }}</span>
              <span class="referrer-source__role">{{ formatReferrerRole(scope.row.referrerRoleType) }}</span>
            </div>
            <div v-if="scope.row.referrerStoreName" class="referrer-source__store" :title="scope.row.referrerStoreName">
              <i class="el-icon-office-building" />
              <span>{{ scope.row.referrerStoreName }}</span>
            </div>
            <div v-else class="referrer-source__store referrer-source__store--personal">个人推广</div>
          </div>
          <span v-else class="empty-text">直营网点</span>
        </template>
      </el-table-column>
      <el-table-column label="门店地址" align="center" prop="location" :show-overflow-tooltip="true" />
      <el-table-column label="资格区域" align="center" min-width="150">
        <template slot-scope="scope">{{ [scope.row.provinceName, scope.row.cityName, scope.row.districtName].filter(Boolean).join(' / ') || '区域待完善' }}</template>
      </el-table-column>
      <el-table-column label="合同状态" align="center" width="120">
        <template slot-scope="scope">
          <el-tag size="small" :type="contractStatusType(scope.row.contractStatus)">{{ formatContractStatus(scope.row.contractStatusText || scope.row.contractStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="签约证明" align="center" width="130">
        <template slot-scope="scope">
          <span v-if="contractProofFiles(scope.row.contractUrl).length" class="contract-proof-summary">
            <el-tag size="mini" type="info">{{ contractProofFiles(scope.row.contractUrl).length }} 份</el-tag>
            <el-link type="primary" @click.stop="handleView(scope.row)">查看证明</el-link>
          </span>
          <span v-else class="empty-text">-</span>
        </template>
      </el-table-column>
      <el-table-column label="签约时间" align="center" prop="signedTime" width="160">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.signedTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="门店状态" align="center" width="100">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.status === '1' ? 'danger' : 'success'">{{ scope.row.status === '1' ? '停用' : '正常' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="230" class-name="small-padding fixed-width">
        <template slot-scope="scope">
          <el-button size="mini" type="text" icon="el-icon-view" @click="handleView(scope.row)" v-hasPermi="['dist:store:query']">详情</el-button>
          <el-button v-if="canUpdateProof(scope.row)" size="mini" type="text" icon="el-icon-upload2" @click="handleProof(scope.row)" v-hasPermi="['dist:store:edit']">{{ scope.row.contractUrl ? '继续上传' : '补传证明' }}</el-button>
          <el-button v-if="canAudit(scope.row)" size="mini" type="text" class="audit-action" icon="el-icon-s-check" @click="handleAudit(scope.row)" v-hasPermi="['dist:store:audit']">审核</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="queryParams.pageNum"
      :limit.sync="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog title="门店详情" :visible.sync="open" width="720px" custom-class="store-detail-dialog" append-to-body>
      <div class="store-detail-body">
        <section class="detail-section">
          <h3 class="detail-section-title">基础信息</h3>
          <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
            <el-descriptions-item label="门店名称">{{ detail.storeName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="门店管理员 ID">{{ detail.userId || '-' }}</el-descriptions-item>
            <el-descriptions-item label="门店地址" :span="2"><span class="detail-long-text">{{ detail.location || '-' }}</span></el-descriptions-item>
            <el-descriptions-item label="行政区域" :span="2">{{ [detail.provinceName, detail.cityName, detail.districtName].filter(Boolean).join(' / ') || '区域待完善' }} <el-button type="text" size="mini" @click="handleRegion(detail)">补录区域</el-button></el-descriptions-item>
          </el-descriptions>
        </section>

        <section class="detail-section">
          <h3 class="detail-section-title">合同信息</h3>
          <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
            <el-descriptions-item label="合同状态">{{ formatContractStatus(detail.contractStatusText || detail.contractStatus) }}</el-descriptions-item>
            <el-descriptions-item label="合同编号">{{ detail.contractNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="签约时间">{{ parseTime(detail.signedTime) || '-' }}</el-descriptions-item>
            <el-descriptions-item label="推广奖励状态">{{ formatPromotionRewardStatus(detail.promotionRewardStatus) }}</el-descriptions-item>
            <el-descriptions-item label="推广记录 ID">{{ detail.referralRecordId || '-' }} <el-button v-if="detail.referralRecordId" type="text" size="mini" @click="handlePromotionDiagnostic(detail)">链路诊断</el-button></el-descriptions-item>
          </el-descriptions>
        </section>

        <section class="detail-section">
          <h3 class="detail-section-title">推广来源</h3>
          <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
            <el-descriptions-item label="推广人">{{ detail.referrerName || '直营网点' }}</el-descriptions-item>
            <el-descriptions-item label="推广人身份">{{ detail.referrerName ? formatReferrerRole(detail.referrerRoleType) : '-' }}</el-descriptions-item>
            <el-descriptions-item label="推广人手机号">{{ detail.referrerPhone || '-' }}</el-descriptions-item>
            <el-descriptions-item label="来源门店"><span class="detail-long-text">{{ detail.referrerStoreName || (detail.referrerName ? '个人推广' : '-') }}</span></el-descriptions-item>
          </el-descriptions>
        </section>

        <section class="detail-section">
          <div class="detail-section-heading">
            <h3 class="detail-section-title">签约证明</h3>
            <el-button
              v-if="canAppendProof(detail)"
              type="text"
              size="mini"
              icon="el-icon-upload2"
              @click="handleAppendProof(detail)"
              v-hasPermi="['dist:store:edit']"
            >续传证明</el-button>
          </div>
          <div v-if="contractProofFiles(detail.contractUrl).length" class="contract-proof-list">
            <div v-for="(file, index) in contractProofFiles(detail.contractUrl)" :key="file.url + '-' + index" class="contract-proof-item">
              <span class="contract-proof-index">{{ index + 1 }}</span>
              <span class="contract-proof-name" :title="file.name || `签约证明 ${index + 1}`">{{ file.name || `签约证明 ${index + 1}` }}</span>
              <span class="contract-proof-type">{{ contractProofFileType(file.name || file.url) }}</span>
              <el-link
                class="contract-proof-view"
                type="primary"
                :href="resolveFileUrl(file.url)"
                target="_blank"
                :title="`查看签约证明 ${index + 1}`"
              >查看</el-link>
            </div>
          </div>
          <div v-else class="detail-empty">暂无签约证明</div>
        </section>

        <section v-if="detail.contractAuditTime || detail.contractStatus === 'rejected'" class="detail-section">
          <h3 class="detail-section-title">审核信息</h3>
          <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
            <el-descriptions-item label="审核结果">{{ formatContractStatus(detail.contractStatusText || detail.contractStatus) }}</el-descriptions-item>
            <el-descriptions-item label="审核人">{{ detail.contractAuditBy || '-' }}</el-descriptions-item>
            <el-descriptions-item label="审核时间">{{ parseTime(detail.contractAuditTime) || '-' }}</el-descriptions-item>
            <el-descriptions-item label="审核意见" :span="2"><span class="detail-long-text">{{ detail.contractAuditRemark || '-' }}</span></el-descriptions-item>
          </el-descriptions>
        </section>

        <section class="detail-section">
          <h3 class="detail-section-title">运营信息</h3>
          <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
            <el-descriptions-item label="门店状态">{{ detail.status === '1' ? '停用' : '正常' }}</el-descriptions-item>
            <el-descriptions-item label="备注" :span="2"><span class="detail-long-text">{{ detail.remark || '-' }}</span></el-descriptions-item>
          </el-descriptions>
        </section>
      </div>
    </el-dialog>

    <el-dialog title="荐店链路诊断" :visible.sync="diagnosticOpen" width="1100px" custom-class="promotion-diagnostic-dialog" append-to-body>
      <div v-if="diagnosticLoading" class="detail-empty">正在加载诊断数据</div>
      <div v-else-if="diagnosticError" class="diagnostic-error">
        <span>诊断数据加载失败，请检查网络后重试。</span>
        <el-button type="text" size="mini" @click="reloadPromotionDiagnostic">重新加载</el-button>
      </div>
      <div v-else-if="!diagnostic.chains || !diagnostic.chains.length" class="detail-empty">暂无荐店链路数据</div>
      <div v-else class="diagnostic-dialog-body">
        <el-collapse v-model="diagnosticActive">
          <el-collapse-item v-for="chain in diagnostic.chains" :key="chain.referralRecordId" :name="String(chain.referralRecordId)">
            <template slot="title">
              <span class="diagnostic-chain-title">推荐记录 #{{ chain.referralRecordId || '-' }}</span>
              <el-tag size="mini" :type="diagnosticStatusType(chain.recordStatus)">{{ formatReferralRecordStatus(chain.recordStatus) }}</el-tag>
            </template>
            <el-descriptions :column="3" border size="small" class="diagnostic-summary">
              <el-descriptions-item label="推荐单号">{{ chain.businessNo || '-' }}</el-descriptions-item>
              <el-descriptions-item label="推荐人">{{ formatUserReference(chain.referrerName, chain.referrerUserId) }}</el-descriptions-item>
              <el-descriptions-item label="来源门店">{{ formatStoreReference(chain.referrerStoreName, chain.referrerStoreId) }}</el-descriptions-item>
              <el-descriptions-item label="被推荐门店">{{ formatStoreReference(chain.refereeStoreName, chain.refereeStoreId) }}</el-descriptions-item>
              <el-descriptions-item label="签约状态">{{ formatStoreSigned(chain.storeSigned) }}</el-descriptions-item>
              <el-descriptions-item label="奖励结算状态">
                <el-tag size="mini" :type="diagnosticStatusType(chain.settleStatus)">{{ formatSettlementStatus(chain.settleStatus) }}</el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="签约时间">{{ parseTime(chain.storeSignedTime) || '-' }}</el-descriptions-item>
              <el-descriptions-item label="奖励金额">{{ formatCents(chain.totalBonusCents) }}</el-descriptions-item>
            </el-descriptions>

            <section class="diagnostic-block">
              <h4 class="diagnostic-block-title">收益明细</h4>
              <div v-if="chain.incomeDetails && chain.incomeDetails.length" class="diagnostic-table-wrap">
                <el-table :data="chain.incomeDetails" border size="small" class="diagnostic-table" row-key="incomeDetailId">
                  <el-table-column type="expand" width="42">
                    <template slot-scope="incomeScope">
                      <div class="diagnostic-ledger-panel">
                        <div class="diagnostic-ledger-title">关联财务台账</div>
                        <div v-if="incomeScope.row.financeLedgers && incomeScope.row.financeLedgers.length" class="diagnostic-table-wrap">
                          <el-table :data="incomeScope.row.financeLedgers" border size="small" class="diagnostic-table diagnostic-ledger-table">
                            <el-table-column label="台账编号" prop="ledgerId" min-width="100" align="center" />
                            <el-table-column label="受益人" min-width="180" align="center">
                              <template slot-scope="ledgerScope">{{ formatUserReference(ledgerScope.row.beneficiaryName, ledgerScope.row.beneficiaryUserId) }}</template>
                            </el-table-column>
                            <el-table-column label="归属门店" min-width="180" align="center">
                              <template slot-scope="ledgerScope">{{ formatStoreReference(ledgerScope.row.storeName, ledgerScope.row.storeId) }}</template>
                            </el-table-column>
                            <el-table-column label="金额" min-width="130" align="right">
                              <template slot-scope="ledgerScope">{{ formatCents(ledgerScope.row.amountCents) }}</template>
                            </el-table-column>
                            <el-table-column label="台账状态" min-width="120" align="center">
                              <template slot-scope="ledgerScope">
                                <el-tag size="mini" :type="diagnosticStatusType(ledgerScope.row.ledgerStatus)">{{ formatLedgerStatus(ledgerScope.row.ledgerStatus) }}</el-tag>
                              </template>
                            </el-table-column>
                            <el-table-column label="来源明细编号" prop="sourceId" min-width="130" align="center" />
                          </el-table>
                        </div>
                        <div v-else class="diagnostic-empty">暂无关联财务台账</div>
                      </div>
                    </template>
                  </el-table-column>
                  <el-table-column label="收益编号" prop="incomeDetailId" min-width="100" align="center" />
                  <el-table-column label="受益人" min-width="180" align="center">
                    <template slot-scope="incomeScope">{{ formatUserReference(incomeScope.row.beneficiaryName, incomeScope.row.beneficiaryUserId) }}</template>
                  </el-table-column>
                  <el-table-column label="归属门店" min-width="180" align="center">
                    <template slot-scope="incomeScope">{{ formatStoreReference(incomeScope.row.storeName, incomeScope.row.storeId) }}</template>
                  </el-table-column>
                  <el-table-column label="业务类型" min-width="120" align="center">
                    <template slot-scope="incomeScope">{{ formatIncomeBusinessType(incomeScope.row.businessType) }}</template>
                  </el-table-column>
                  <el-table-column label="金额" min-width="130" align="right">
                    <template slot-scope="incomeScope">{{ formatCents(incomeScope.row.amountCents) }}</template>
                  </el-table-column>
                  <el-table-column label="收益状态" min-width="120" align="center">
                    <template slot-scope="incomeScope">
                      <el-tag size="mini" :type="diagnosticStatusType(incomeScope.row.incomeStatus)">{{ formatIncomeStatus(incomeScope.row.incomeStatus) }}</el-tag>
                    </template>
                  </el-table-column>
                </el-table>
              </div>
              <div v-else class="diagnostic-empty">暂无收益明细</div>
            </section>

          </el-collapse-item>
        </el-collapse>
      </div>
    </el-dialog>

    <el-dialog title="补录门店行政区域" :visible.sync="regionOpen" width="520px" append-to-body>
      <el-form label-width="100px">
        <el-form-item label="行政区域">
          <el-cascader v-model="regionForm.path" :options="regionOptions" :props="{ emitPath: true, checkStrictly: true }" clearable style="width: 100%" @change="handleRegionChange" />
        </el-form-item>
        <el-alert title="区域资料允许暂缺；补齐后已签约门店会立即参与区域资格统计。" type="info" :closable="false" show-icon />
      </el-form>
      <div slot="footer"><el-button @click="regionOpen = false">取消</el-button><el-button type="primary" @click="submitRegion">保存</el-button></div>
    </el-dialog>

    <el-dialog title="补充签约证明" :visible.sync="proofOpen" width="520px" append-to-body>
      <el-alert title="上传证明后门店会进入待审核状态；该操作不会直接变更为已签约。" type="info" :closable="false" show-icon class="mb12" />
      <el-form label-width="100px">
        <el-form-item label="门店名称">{{ proofForm.storeName }}</el-form-item>
        <el-form-item label="签约证明">
          <file-upload
            class="contract-proof-upload"
            v-model="proofForm.contractUrl"
            :limit="10"
            :file-size="10"
            :file-type="['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png']"
          />
          <div class="contract-proof-tip">可上传 1-10 个文件，单个文件不超过 10MB</div>
        </el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="proofOpen = false">取消</el-button><el-button type="primary" @click="submitProof">保存</el-button></div>
    </el-dialog>

    <el-dialog title="续传签约证明" :visible.sync="appendProofOpen" width="520px" append-to-body>
      <el-alert title="新增证明将直接保存，不需要重新审核，也不会改变门店的已签约状态。" type="info" :closable="false" show-icon class="mb12" />
      <el-form label-width="100px">
        <el-form-item label="门店名称">{{ appendProofForm.storeName }}</el-form-item>
        <el-form-item label="签约证明">
          <file-upload
            class="contract-proof-upload"
            v-model="appendProofForm.contractUrl"
            :limit="appendProofLimit"
            :file-size="10"
            :file-type="['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png']"
          />
          <div class="contract-proof-tip">还可上传 {{ appendProofLimit }} 个文件，单个文件不超过 10MB</div>
        </el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="appendProofOpen = false">取消</el-button><el-button type="primary" @click="submitAppendProof">保存</el-button></div>
    </el-dialog>

    <el-dialog title="审核签约证明" :visible.sync="auditOpen" width="620px" append-to-body @closed="resetAuditForm">
      <div v-if="auditForm.row" class="audit-dialog-body">
        <el-descriptions :column="2" border size="small" class="store-detail-descriptions">
          <el-descriptions-item label="门店名称">{{ auditForm.row.storeName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="门店管理员">{{ auditForm.row.managerName || auditForm.row.userId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="门店地址" :span="2">{{ auditForm.row.location || '-' }}</el-descriptions-item>
          <el-descriptions-item label="证明版本">第 {{ auditForm.row.contractProofVersion || 0 }} 版</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ parseTime(auditForm.row.contractProofSubmittedAt) || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="audit-proof-heading">签约证明</div>
        <div class="contract-proof-list">
          <div v-for="(file, index) in contractProofFiles(auditForm.row.contractUrl)" :key="file.url + '-audit-' + index" class="contract-proof-item">
            <span class="contract-proof-index">{{ index + 1 }}</span>
            <span class="contract-proof-name" :title="file.name">{{ file.name }}</span>
            <span class="contract-proof-type">{{ contractProofFileType(file.name || file.url) }}</span>
            <el-link class="contract-proof-view" type="primary" :href="resolveFileUrl(file.url)" target="_blank">查看</el-link>
          </div>
        </div>
        <el-form ref="auditForm" :model="auditForm" label-width="84px" class="audit-form">
          <el-form-item label="审核意见" prop="remark">
            <el-input v-model.trim="auditForm.remark" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="通过时可填写备注；驳回时必须说明原因" />
          </el-form-item>
        </el-form>
      </div>
      <div slot="footer">
        <el-button :disabled="auditSubmitting" @click="auditOpen = false">取消</el-button>
        <el-button type="danger" :loading="auditSubmitting" @click="submitAudit('rejected')">驳回</el-button>
        <el-button type="primary" :loading="auditSubmitting" @click="submitAudit('approved')">审核通过</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { appendDistStoreContractProof, auditDistStore, exportDistStore, getDistStore, getDistStorePromotionDiagnostic, listDistStore, updateDistStore, updateDistStoreRegion } from '@/api/dist/store'
import { isExternal } from '@/utils/validate'
import { regionData, codeToText } from 'element-china-area-data'

export default {
  name: 'DistStoreAdmin',
  data() {
    return {
      loading: false,
      showSearch: true,
      total: 0,
      pendingCount: 0,
      storeList: [],
      open: false,
      detail: {},
      diagnosticOpen: false,
      diagnosticLoading: false,
      diagnosticError: false,
      diagnosticStoreId: null,
      diagnostic: {},
      diagnosticActive: [],
      regionOpen: false,
      regionOptions: regionData,
      regionForm: { id: null, path: [], provinceName: null, cityName: null, districtName: null },
      proofOpen: false,
      proofForm: {},
      appendProofOpen: false,
      appendProofForm: {},
      auditOpen: false,
      auditSubmitting: false,
      auditForm: { row: null, remark: '' },
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        storeName: undefined,
        contractStatus: undefined,
        status: undefined
      },
      contractStatusOptions: [
        { label: '未签约', value: 'unsigned' },
        { label: '待审核', value: 'pending' },
        { label: '审核驳回', value: 'rejected' },
        { label: '待签署', value: 'pending_sign' },
        { label: '签署中', value: 'signing' },
        { label: '已签署', value: 'signed' },
        { label: '已完成', value: 'completed' },
        { label: '已取消', value: 'cancelled' }
      ],
      statusOptions: [
        { label: '正常', value: '0' },
        { label: '停用', value: '1' }
      ]
    }
  },
  computed: {
    appendProofLimit() {
      const uploaded = this.contractProofFiles(this.appendProofForm.existingContractUrl).length
      return Math.max(1, 10 - uploaded)
    }
  },
  created() {
    this.getList()
    this.loadPendingCount()
    this.openStoreFromRoute()
  },
  methods: {
    openStoreFromRoute() {
      const storeId = Number(this.$route.query.storeId)
      if (!Number.isSafeInteger(storeId) || storeId <= 0) return
      // 财务中心只在后端确认门店存在时传入该参数；这里仍单独捕获无权限和历史脏数据，
      // 避免路由进入门店页后产生未处理的请求异常，普通门店列表不受影响。
      getDistStore(storeId).then(response => {
        const detail = response.data || {}
        if (!detail.id) throw new Error('missing store detail')
        this.detail = detail
        this.open = true
      }).catch(() => {
        this.$modal.msgError('业务记录门店不存在或无权限查看')
      })
    },
    getList() {
      this.loading = true
      listDistStore(this.queryParams).then(response => {
        const page = response.data || {}
        this.storeList = page.records || []
        this.total = page.total || 0
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.pageNum = 1
      this.queryParams.pageSize = 10
      this.getList()
    },
    filterPending() {
      this.queryParams.contractStatus = 'pending'
      this.queryParams.pageNum = 1
      this.getList()
    },
    loadPendingCount() {
      listDistStore({ pageNum: 1, pageSize: 1, contractStatus: 'pending' }).then(response => {
        this.pendingCount = Number((response.data || {}).total || 0)
      })
    },
    formatContractStatus(value) {
      if (!value) {
        return '-'
      }
      const text = String(value)
      if (text === '-') {
        return '-'
      }
      const item = this.contractStatusOptions.find(option => option.value === text.toLowerCase())
      return item ? item.label : (/^[\u4e00-\u9fa5]/.test(text) ? text : '未知合同状态')
    },
    contractStatusType(value) {
      const status = String(value || '').toLowerCase()
      if (['signed', 'completed'].includes(status)) {
        return 'success'
      }
      if (['pending', 'pending_sign', 'waiting_sign', 'signing', 'processing'].includes(status)) {
        return 'warning'
      }
      if (['cancelled', 'expired', 'rejected'].includes(status)) {
        return 'danger'
      }
      return 'info'
    },
    formatReferrerRole(value) {
      return { owner: '分销客户', salesman: '业务员', store: '门店' }[String(value || '').toLowerCase()] || '推广人'
    },
    // 诊断接口保留原始状态码，管理端在此集中完成中文展示，避免展示逻辑渗入后端状态机。
    formatPromotionRewardStatus(value) {
      return this.formatDiagnosticValue(value, {
        pending: '待生效',
        available: '可用',
        settling: '结算中',
        settled: '已结算',
        withdrawing: '提现中',
        withdrawn: '已提现',
        frozen: '冻结中',
        partial: '部分到账',
        benefit_pending: '权益待生效',
        reversed: '已冲正',
        cancelled: '已取消'
      })
    },
    formatReferralRecordStatus(value) {
      return this.formatDiagnosticValue(value, {
        pending: '待处理',
        ordered: '已下单',
        delivered: '已交付',
        signed: '已签约',
        completed: '已完成',
        reversed: '已冲正',
        cancelled: '已取消'
      })
    },
    formatSettlementStatus(value) {
      return this.formatDiagnosticValue(value, {
        pending: '待结算',
        partial: '部分发放',
        frozen: '冻结中',
        benefit_pending: '权益待生效',
        available: '可用',
        settling: '结算中',
        settled: '已结算',
        reversed: '已冲正',
        cancelled: '已取消'
      })
    },
    formatIncomeStatus(value) {
      return this.formatPromotionRewardStatus(value)
    },
    formatLedgerStatus(value) {
      return this.formatDiagnosticValue(value, {
        pending: '待处理',
        available: '可用',
        settling: '结算中',
        settled: '已结算',
        withdrawing: '提现中',
        withdrawn: '已提现',
        reversed: '已冲正',
        cancelled: '已取消'
      })
    },
    formatIncomeBusinessType(value) {
      return this.formatDiagnosticValue(value, {
        store_referral: '荐店奖励',
        referral: '推荐奖励',
        manager: '管理奖励',
        milestone: '里程碑奖励',
        reverse: '冲正'
      })
    },
    formatDiagnosticValue(value, mapping, unknownText = '未知状态') {
      if (value === null || value === undefined || value === '') {
        return '-'
      }
      return mapping[String(value).toLowerCase()] || unknownText
    },
    formatStoreSigned(value) {
      if (value === null || value === undefined || value === '') {
        return '-'
      }
      return Number(value) === 1 || value === true ? '已签约' : '未签约'
    },
    // 名称与编号同时保留，既方便运营直接识别，也保留按 ID 追溯原始记录的能力。
    formatUserReference(name, id) {
      return this.formatReference(name, id, '用户')
    },
    formatStoreReference(name, id) {
      return this.formatReference(name, id, '门店')
    },
    formatReference(name, id, fallbackPrefix) {
      if (name && id !== null && id !== undefined && id !== '') {
        return `${name}（ID：${id}）`
      }
      if (name) {
        return name
      }
      if (id !== null && id !== undefined && id !== '') {
        return `${fallbackPrefix}（ID：${id}）`
      }
      return '-'
    },
    formatCents(value) {
      if (value === null || value === undefined || value === '') {
        return '-'
      }
      const amount = Number(value)
      if (!Number.isFinite(amount)) {
        return '-'
      }
      return `${(amount / 100).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} 元`
    },
    formatEventError(event) {
      const errors = [event.lastError, event.mqLastError, event.legacyLastError].filter(Boolean)
      return [...new Set(errors)].join('；') || '-'
    },
    diagnosticStatusType(value) {
      const status = String(value || '').toLowerCase()
      if (['available', 'settled', 'completed', 'succeeded', 'published', 'signed'].includes(status)) {
        return 'success'
      }
      if (['pending', 'frozen', 'partial', 'benefit_pending', 'settling', 'withdrawing', 'retry_requested'].includes(status)) {
        return 'warning'
      }
      if (['reversed', 'cancelled', 'dead_letter'].includes(status)) {
        return 'danger'
      }
      return 'info'
    },
    handleView(row) {
      getDistStore(row.id).then(response => {
        this.detail = response.data || {}
        this.open = true
      })
    },
    handlePromotionDiagnostic(row) {
      this.diagnosticOpen = true
      this.diagnosticStoreId = row.id
      this.loadPromotionDiagnostic()
    },
    loadPromotionDiagnostic() {
      if (!this.diagnosticStoreId) return
      this.diagnosticLoading = true
      this.diagnosticError = false
      this.diagnostic = {}
      this.diagnosticActive = []
      getDistStorePromotionDiagnostic(this.diagnosticStoreId).then(response => {
        this.diagnostic = response.data || {}
        this.diagnosticActive = (this.diagnostic.chains || []).map(item => String(item.referralRecordId))
      }).catch(() => {
        this.diagnosticError = true
      }).finally(() => {
        this.diagnosticLoading = false
      })
    },
    reloadPromotionDiagnostic() {
      this.loadPromotionDiagnostic()
    },
    handleRegion(row) {
      this.regionForm = { id: row.id, path: [], provinceName: row.provinceName, cityName: row.cityName, districtName: row.districtName }
      const findPath = (nodes, labels, prefix = []) => {
        for (const node of (nodes || [])) {
          const next = prefix.concat(node.value)
          if (node.label === labels[labels.length - 1] && next.length === labels.length) return next
          if (labels[next.length - 1] === node.label && node.children) {
            const found = findPath(node.children, labels, next)
            if (found) return found
          }
        }
        return []
      }
      const labels = [row.provinceName, row.cityName, row.districtName].filter(Boolean)
      this.regionForm.path = labels.length ? findPath(this.regionOptions, labels) : []
      this.regionOpen = true
    },
    handleRegionChange(path) {
      const values = Array.isArray(path) ? path : []
      this.regionForm.provinceName = codeToText[values[0]] || null
      this.regionForm.cityName = codeToText[values[1]] || null
      this.regionForm.districtName = codeToText[values[2]] || null
      this.regionForm.provinceCode = values[0] || null
      this.regionForm.cityCode = values[1] || null
      this.regionForm.districtCode = values[2] || null
    },
    submitRegion() {
      updateDistStoreRegion(this.regionForm.id, this.regionForm).then(() => {
        this.$modal.msgSuccess('区域保存成功')
        this.regionOpen = false
        this.getList()
        if (this.open && this.detail.id === this.regionForm.id) this.handleView({ id: this.regionForm.id })
      })
    },
    handleAdd() {
      this.$router.push({ name: 'DistUserAdmin', query: { action: 'add-store' } })
    },
    handleProof(row) {
      getDistStore(row.id).then(response => {
        this.proofForm = response.data || {}
        this.proofOpen = true
      })
    },
    handleAppendProof(row) {
      if (!this.canAppendProof(row)) return
      this.appendProofForm = {
        id: row.id,
        storeName: row.storeName,
        existingContractUrl: row.contractUrl,
        contractUrl: ''
      }
      this.appendProofOpen = true
    },
    canAppendProof(row) {
      return String(row && row.contractStatus || '').toLowerCase() === 'signed'
        && this.contractProofFiles(row && row.contractUrl).length < 10
    },
    submitAppendProof() {
      if (!this.appendProofForm.id || !this.appendProofForm.contractUrl) {
        this.$modal.msgError('请先上传续传证明')
        return
      }
      appendDistStoreContractProof(this.appendProofForm.id, {
        contractUrl: this.appendProofForm.contractUrl
      }).then(() => {
        this.$modal.msgSuccess('续传证明已保存，无需重新审核')
        this.appendProofOpen = false
        this.getList()
        if (this.open && this.detail.id === this.appendProofForm.id) this.handleView({ id: this.appendProofForm.id })
      })
    },
    canUpdateProof(row) {
      return !['signed', 'cancelled'].includes(String(row.contractStatus || '').toLowerCase())
    },
    canAudit(row) {
      const status = String(row && row.contractStatus || '').toLowerCase()
      return status === 'pending'
        || (status === 'pending_sign' && this.contractProofFiles(row && row.contractUrl).length > 0)
    },
    submitProof() {
      if (!this.proofForm.contractUrl) {
        this.$modal.msgError('请先上传签约证明')
        return
      }
      updateDistStore(this.proofForm).then(() => {
        this.$modal.msgSuccess('签约证明已保存，门店进入待审核状态')
        this.proofOpen = false
        this.getList()
        this.loadPendingCount()
      })
    },
    handleAudit(row) {
      getDistStore(row.id).then(response => {
        this.auditForm = { row: response.data || {}, remark: '' }
        this.auditOpen = true
      })
    },
    resetAuditForm() {
      this.auditForm = { row: null, remark: '' }
      this.auditSubmitting = false
    },
    submitAudit(result) {
      if (!this.auditForm.row || this.auditSubmitting) return
      if (result === 'rejected' && !this.auditForm.remark) {
        this.$modal.msgWarning('请填写驳回原因')
        return
      }
      const actionText = result === 'approved' ? '审核通过' : '驳回'
      this.$modal.confirm(`确认${actionText}该门店的签约证明吗？`).then(() => {
        this.auditSubmitting = true
        return auditDistStore(this.auditForm.row.id, {
          result,
          remark: this.auditForm.remark,
          proofVersion: this.auditForm.row.contractProofVersion
        })
      }).then(() => {
        this.$modal.msgSuccess(`签约证明已${actionText}`)
        this.auditOpen = false
        this.open = false
        this.getList()
        this.loadPendingCount()
      }).catch(() => {}).finally(() => {
        this.auditSubmitting = false
      })
    },
    resolveFileUrl(url) {
      return isExternal(url) ? url : process.env.VUE_APP_BASE_API + url
    },
    contractProofFiles(value) {
      if (!value) {
        return []
      }
      const values = Array.isArray(value) ? value : String(value).split(',')
      return values
        .map(item => {
          const url = typeof item === 'string' ? item.trim() : item && item.url
          if (!url) {
            return null
          }
          const name = typeof item === 'object' && item.name ? item.name : this.getFileName(url)
          return { url, name }
        })
        .filter(Boolean)
    },
    getFileName(url) {
      const value = String(url || '')
      const cleanUrl = value.split('?')[0].split('#')[0]
      const name = cleanUrl.slice(cleanUrl.lastIndexOf('/') + 1)
      return name || ''
    },
    contractProofFileType(value) {
      const name = this.getFileName(value)
      const extension = name.lastIndexOf('.') >= 0 ? name.slice(name.lastIndexOf('.') + 1).toUpperCase() : ''
      return extension || '文件'
    },
    handleExport() {
      exportDistStore(this.queryParams)
    }
  }
}
</script>

<style scoped>
.contract-proof-links {
  display: inline-flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 4px 10px;
  max-width: 100%;
}

.contract-proof-links .el-link {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.contract-proof-summary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  white-space: nowrap;
}

.referrer-source {
  min-width: 0;
  color: #303133;
  font-size: 13px;
  line-height: 20px;
}

.referrer-source__person,
.referrer-source__store {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 5px;
}

.referrer-source__person > span:first-of-type,
.referrer-source__store > span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.referrer-source__person .el-icon-user-solid,
.referrer-source__store .el-icon-office-building {
  flex: 0 0 auto;
  color: #909399;
}

.referrer-source__role {
  flex: 0 0 auto;
  color: #909399;
  font-size: 12px;
}

.referrer-source__store {
  color: #606266;
}

.referrer-source__store--personal {
  padding-left: 17px;
  color: #909399;
}

.pending-audit-badge {
  display: inline-block;
}

.audit-action {
  color: #409eff;
}

.audit-dialog-body {
  max-height: 64vh;
  overflow-y: auto;
  padding-right: 4px;
}

.audit-proof-heading {
  margin: 18px 0 10px;
  color: #303133;
  font-size: 14px;
  font-weight: 600;
}

.audit-form {
  margin-top: 18px;
}

.empty-text,
.detail-empty {
  color: #909399;
}

.store-detail-body {
  max-height: min(68vh, 640px);
  overflow-y: auto;
  padding: 0 4px 4px 0;
}

.detail-section + .detail-section {
  margin-top: 20px;
}

.detail-section-title {
  margin: 0 0 10px;
  padding-bottom: 7px;
  border-bottom: 1px solid #ebeef5;
  color: #303133;
  font-size: 15px;
  font-weight: 600;
  line-height: 22px;
}

.detail-section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.detail-section-heading .detail-section-title {
  flex: 1;
}

.store-detail-descriptions >>> .el-descriptions-item__label {
  width: 118px;
  white-space: nowrap;
}

.store-detail-descriptions >>> .el-descriptions-item__content {
  min-width: 0;
  word-break: break-word;
}

.detail-long-text {
  display: block;
  max-width: 100%;
  white-space: pre-wrap;
  word-break: break-all;
}

.contract-proof-list {
  border: 1px solid #ebeef5;
  border-radius: 4px;
  overflow: hidden;
}

.contract-proof-item {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) 58px 48px;
  align-items: center;
  min-height: 42px;
  padding: 0 12px;
  color: #606266;
  font-size: 13px;
}

.contract-proof-item + .contract-proof-item {
  border-top: 1px solid #ebeef5;
}

.contract-proof-index {
  color: #909399;
  font-variant-numeric: tabular-nums;
  text-align: center;
}

.contract-proof-name {
  min-width: 0;
  overflow: hidden;
  padding-right: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.contract-proof-type {
  color: #909399;
  font-size: 12px;
  text-align: center;
}

.contract-proof-view {
  justify-self: end;
}

.contract-proof-upload >>> .upload-file-list {
  max-height: 260px;
  overflow-y: auto;
  padding-right: 4px;
}

.contract-proof-tip {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
  line-height: 18px;
}

.diagnostic-block {
  margin-top: 20px;
}

.diagnostic-dialog-body {
  max-height: min(68vh, 680px);
  overflow-y: auto;
  padding-right: 4px;
}

.diagnostic-chain-title {
  margin-right: 8px;
  color: #303133;
  font-weight: 600;
}

.diagnostic-summary >>> .el-descriptions-item__label {
  width: 94px;
  white-space: nowrap;
}

.diagnostic-block-title,
.diagnostic-ledger-title {
  margin: 0 0 10px;
  color: #303133;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
}

.diagnostic-table-wrap {
  max-width: 100%;
  overflow-x: auto;
}

.diagnostic-table {
  min-width: 760px;
}

.diagnostic-ledger-panel {
  padding: 12px 16px;
  background: #f8fafc;
}

.diagnostic-ledger-table {
  min-width: 660px;
}

.diagnostic-empty,
.diagnostic-error {
  padding: 14px 16px;
  border: 1px solid #ebeef5;
  color: #909399;
  font-size: 13px;
  line-height: 20px;
}

.diagnostic-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #e6a23c;
}
</style>

<style>
@media (max-width: 767px) {
  .store-detail-dialog {
    width: calc(100vw - 32px) !important;
    margin-top: 8vh !important;
  }

  .store-detail-dialog .el-dialog__body {
    padding: 16px;
  }

  .store-detail-dialog .store-detail-descriptions .el-descriptions-row {
    display: flex;
    flex-wrap: wrap;
  }

  .store-detail-dialog .store-detail-descriptions .el-descriptions-item {
    width: 100%;
  }

  .store-detail-dialog .contract-proof-item {
    grid-template-columns: 28px minmax(0, 1fr) 44px;
    padding: 8px 10px;
  }

  .store-detail-dialog .contract-proof-type {
    display: none;
  }

  .promotion-diagnostic-dialog {
    width: calc(100vw - 24px) !important;
    margin-top: 4vh !important;
  }

  .promotion-diagnostic-dialog .el-dialog__body {
    padding: 16px;
  }

  .promotion-diagnostic-dialog .diagnostic-summary .el-descriptions-row {
    display: flex;
    flex-wrap: wrap;
  }

  .promotion-diagnostic-dialog .diagnostic-summary .el-descriptions-item {
    width: 100%;
  }

  .promotion-diagnostic-dialog .diagnostic-error {
    align-items: flex-start;
    flex-direction: column;
    gap: 4px;
  }
}
</style>

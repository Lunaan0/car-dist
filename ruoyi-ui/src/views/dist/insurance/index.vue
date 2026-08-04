<template>
  <div class="app-container">
    <div class="header"><h2>保险管理</h2><el-button type="primary" size="small" @click="openPolicy()">新增保单</el-button></div>
    <el-tabs v-model="tab" @tab-click="load">
      <el-tab-pane label="保单管理" name="policies"><el-form :inline="true" size="small"><el-input v-model="query.keyword" placeholder="保单号" clearable/><el-select v-model="query.status" clearable placeholder="保单状态"><el-option v-for="x in statuses" :key="x.value" :label="x.label" :value="x.value"/></el-select><el-button type="primary" @click="loadPolicies">查询</el-button></el-form><el-table :data="policies" v-loading="loading" border><el-table-column prop="policyNo" label="保单号"/><el-table-column prop="orderNo" label="订单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="保险产品"/><el-table-column prop="expiryDate" label="到期日"/><el-table-column label="收款"><template slot-scope="s"><el-tag :type="s.row.payStatus === '1' ? 'success' : 'info'">{{ s.row.payStatus === '1' ? '已收款' : '待确认' }}</el-tag></template></el-table-column><el-table-column label="操作" width="190"><template slot-scope="s"><el-button type="text" @click="openPolicy(s.row)">编辑</el-button><el-button type="text" @click="openDetail(s.row)">保单台账</el-button><el-button v-if="s.row.status === 'effective' && s.row.payStatus !== '1'" type="text" @click="confirmPayment(s.row)">确认收款</el-button></template></el-table-column></el-table><pagination v-show="total>0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadPolicies"/></el-tab-pane>
      <el-tab-pane label="工作台" name="dashboard">
        <el-row :gutter="12" class="dashboard-cards">
          <el-col :span="4"><div class="metric"><div>保单总数</div><strong>{{ dashboard.policyCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric warning"><div>待确认收款</div><strong>{{ dashboard.pendingPaymentCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric warning"><div>7天内到期</div><strong>{{ dashboard.expiringWithin7DaysCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric"><div>60天续保任务</div><strong>{{ dashboard.expiringWithin60DaysCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric"><div>理赔案件</div><strong>{{ dashboard.claimCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric success"><div>已收佣金(元)</div><strong>{{ formatYuan(dashboard.paidCommissionCents) }}</strong></div></el-col>
        </el-row>
        <el-table :data="renewalTasks.slice(0, 5)" size="small" border><el-table-column prop="policyNo" label="保单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="productName" label="产品"/><el-table-column prop="expiryDate" label="到期日"/><el-table-column label="操作" width="90"><template slot-scope="scope"><el-button type="text" @click="openDetail(scope.row)">跟进</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="续保任务" name="renewals">
        <el-table :data="renewalTasks" v-loading="loading" border><el-table-column prop="policyNo" label="保单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="产品"/><el-table-column prop="expiryDate" label="到期日"/><el-table-column label="操作" width="90"><template slot-scope="scope"><el-button type="text" @click="openDetail(scope.row)">跟进</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="理赔案件" name="claims">
        <el-table :data="claims" v-loading="loading" border><el-table-column prop="policyId" label="保单ID"/><el-table-column prop="eventDate" label="出险日期"/><el-table-column prop="eventStatus" label="处理状态"/><el-table-column prop="eventContent" label="出险说明" min-width="260" show-overflow-tooltip/><el-table-column prop="createBy" label="经办人"/></el-table>
      </el-tab-pane>
      <el-tab-pane label="保险产品" name="products"><div class="toolbar"><el-button type="primary" size="small" @click="openProduct()">新增产品</el-button></div><el-table :data="products" v-loading="loading" border><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="产品名称"/><el-table-column prop="insuranceType" label="保险类型"/><el-table-column prop="coverageContent" label="保障内容"/><el-table-column prop="commissionRate" label="佣金比例(%)"/><el-table-column label="操作"><template slot-scope="s"><el-button type="text" @click="openProduct(s.row)">编辑</el-button><el-button type="text" @click="remove(s.row)">删除</el-button></template></el-table-column></el-table></el-tab-pane>
      <el-tab-pane label="保障项目" name="coverageItems">
        <div class="toolbar"><el-button type="primary" size="small" @click="openCoverageItem()">新增保障项目</el-button></div>
        <el-table :data="coverageItems" v-loading="loading" border>
          <el-table-column prop="itemCode" label="项目编码" width="140"/>
          <el-table-column prop="itemName" label="项目名称" width="160"/>
          <el-table-column prop="insuranceType" label="适用保险类型" width="140"/>
          <el-table-column prop="itemCategory" label="项目分类" width="130"><template slot-scope="scope">{{ coverageCategoryLabel(scope.row.itemCategory) }}</template></el-table-column>
          <el-table-column prop="coverageDescription" label="保障说明" min-width="240" show-overflow-tooltip/>
          <el-table-column label="默认保费(元)" width="130"><template slot-scope="scope">{{ formatYuan(scope.row.defaultPremiumCents) }}</template></el-table-column>
          <el-table-column prop="status" label="状态" width="90"><template slot-scope="scope">{{ scope.row.status === 'enabled' ? '启用' : '停用' }}</template></el-table-column>
          <el-table-column label="操作" width="130"><template slot-scope="scope"><el-button type="text" @click="openCoverageItem(scope.row)">编辑</el-button><el-button type="text" @click="removeCoverageItem(scope.row)">删除</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
    <el-dialog :visible.sync="productOpen" title="保险产品配置" width="820px">
      <el-form ref="productForm" :model="product" :rules="rules" label-width="110px">
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="保险公司" prop="insurerName"><el-input v-model="product.insurerName"/></el-form-item></el-col><el-col :span="12"><el-form-item label="产品名称" prop="productName"><el-input v-model="product.productName"/></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="保险类型" prop="insuranceType"><el-input v-model="product.insuranceType"/></el-form-item></el-col><el-col :span="12"><el-form-item label="佣金比例(%)" prop="commissionRate"><el-input-number v-model="product.commissionRate" :min="0" :max="100"/></el-form-item></el-col></el-row>
        <el-form-item label="保障内容摘要"><el-input v-model="product.coverageContent" type="textarea" placeholder="可留空，保存时将按已选项目自动生成"/></el-form-item>
        <el-form-item label="保障项目"><el-table :data="productCoverageRows" size="small" border><el-table-column label="选择" width="65"><template slot-scope="scope"><el-checkbox v-model="scope.row.selected"/></template></el-table-column><el-table-column prop="itemName" label="保障项目" min-width="150"/><el-table-column prop="coverageDescription" label="保障说明" min-width="190" show-overflow-tooltip/><el-table-column label="项目保费(元)" width="145"><template slot-scope="scope"><el-input-number v-model="scope.row.premiumYuan" :min="0" :precision="2" :disabled="!scope.row.selected" size="mini"/></template></el-table-column><el-table-column label="基本险" width="90"><template slot-scope="scope"><el-checkbox v-model="scope.row.basicDefault" :disabled="!scope.row.selected"/></template></el-table-column></el-table><div class="coverage-total">全险：{{ allPremiumYuan }} 元　基本险：{{ basicPremiumYuan }} 元</div></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="product.status"><el-option label="启用" value="enabled"/><el-option label="停用" value="disabled"/></el-select></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="saveProduct">保存</el-button><el-button @click="productOpen=false">取消</el-button></span>
    </el-dialog>
    <el-dialog :visible.sync="policyOpen" title="保险保单" width="600px" append-to-body>
      <el-form ref="policyForm" :model="policy" :rules="policyRulesWithDates" label-width="110px">
        <el-form-item label="车辆订单号" prop="orderId">
          <el-input v-if="policy.id" :value="policy.orderNo" disabled/>
          <el-select v-else v-model="policy.orderId" filterable placeholder="请选择车辆订单号" style="width:100%">
            <el-option v-for="item in policyOrderOptions" :key="item.orderId" :label="policyOrderOptionLabel(item)" :value="item.orderId"/>
          </el-select>
        </el-form-item>
        <el-form-item label="保单号">
          <el-input v-if="policy.id" v-model="policy.policyNo" disabled/>
          <el-input v-else value="保存后由系统自动生成" disabled/>
        </el-form-item>
        <el-form-item label="保险公司" prop="insurerName"><el-input v-model="policy.insurerName" maxlength="64" show-word-limit/></el-form-item>
        <el-form-item label="产品名称" prop="productName"><el-input v-model="policy.productName" maxlength="64" show-word-limit/></el-form-item>
        <el-form-item label="保险类型" prop="insuranceType"><el-input v-model="policy.insuranceType" maxlength="32" show-word-limit/></el-form-item>
        <el-form-item label="保费(元)" prop="premiumYuan"><el-input-number v-model="policy.premiumYuan" :min="0" :precision="2"/></el-form-item>
        <el-form-item label="佣金(元)" prop="commissionYuan"><el-input-number v-model="policy.commissionYuan" :min="0" :precision="2"/></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="policy.status"><el-option v-for="x in statuses" :key="x.value" :label="x.label" :value="x.value"/></el-select></el-form-item>
        <el-form-item label="生效日期" prop="effectiveDate"><el-date-picker v-model="policy.effectiveDate" type="date" value-format="yyyy-MM-dd"/></el-form-item>
        <el-form-item label="到期日期" prop="expiryDate"><el-date-picker v-model="policy.expiryDate" type="date" value-format="yyyy-MM-dd"/></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="savePolicy">保存</el-button><el-button @click="policyOpen=false">取消</el-button></span>
    </el-dialog>
    <el-dialog :visible.sync="coverageItemOpen" title="保障项目" width="560px">
      <el-form ref="coverageItemForm" :model="coverageItem" :rules="coverageItemRules" label-width="110px">
        <el-form-item label="项目编码" prop="itemCode"><el-input v-model="coverageItem.itemCode"/></el-form-item>
        <el-form-item label="项目名称" prop="itemName"><el-input v-model="coverageItem.itemName"/></el-form-item>
        <el-form-item label="适用保险类型" prop="insuranceType"><el-input v-model="coverageItem.insuranceType" placeholder="例如：交强险、商业险"/></el-form-item>
        <el-form-item label="项目分类" prop="itemCategory"><el-select v-model="coverageItem.itemCategory"><el-option label="交强险" value="mandatory"/><el-option label="商业险" value="commercial"/><el-option label="附加险" value="additional"/></el-select></el-form-item>
        <el-form-item label="保障说明" prop="coverageDescription"><el-input v-model="coverageItem.coverageDescription" type="textarea" :rows="3"/></el-form-item>
        <el-form-item label="默认保费(元)" prop="defaultPremiumYuan"><el-input-number v-model="coverageItem.defaultPremiumYuan" :min="0" :precision="2"/></el-form-item>
        <el-form-item label="展示排序"><el-input-number v-model="coverageItem.sortOrder" :min="0"/></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="coverageItem.status"><el-option label="启用" value="enabled"/><el-option label="停用" value="disabled"/></el-select></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="saveCoverageItem">保存</el-button><el-button @click="coverageItemOpen=false">取消</el-button></span>
    </el-dialog>
    <el-drawer :visible.sync="detailOpen" :with-header="false" custom-class="policy-ledger-drawer" size="min(860px, 92vw)">
      <div v-if="current" class="ledger">
        <header class="ledger-header">
          <div class="ledger-header__main">
            <div class="ledger-eyebrow">保单台账</div>
            <div class="ledger-title-row">
              <h3>{{ current.policyNo || '未填写保单号' }}</h3>
              <el-tag size="small" :type="policyStatusType(current.status)">{{ policyStatusLabel(current.status) }}</el-tag>
            </div>
            <div class="ledger-meta">
              <span><i class="el-icon-user"/>{{ current.customerName || '未关联客户' }}</span>
              <span><i class="el-icon-office-building"/>{{ current.insurerName || '未填写保险公司' }}</span>
              <span><i class="el-icon-tickets"/>{{ current.productName || '未填写保险产品' }}</span>
            </div>
          </div>
          <el-button class="ledger-close" type="text" icon="el-icon-close" title="关闭" @click="detailOpen = false"/>
        </header>

        <main class="ledger-body">
          <section class="ledger-section">
            <div class="section-heading">
              <div><h4>资料归档</h4><p>集中保存保单、发票及相关证明材料</p></div>
              <span class="section-count">{{ (current.materials || []).length }} 份</span>
            </div>
            <div class="entry-grid entry-grid--material">
              <el-input v-model="material.materialType" size="small" placeholder="资料类型，如保单原件" clearable/>
              <el-input v-model="material.fileName" size="small" placeholder="请先上传文件" readonly>
                <i slot="prefix" class="el-input__icon el-icon-document"/>
              </el-input>
              <el-upload action="" :http-request="uploadMaterialFile" :show-file-list="false" accept=".pdf,.jpg,.jpeg,.png,.doc,.docx">
                <el-button size="small" icon="el-icon-upload2">选择文件</el-button>
              </el-upload>
              <el-button type="primary" size="small" :disabled="!material.objectKey" @click="saveMaterial">确认归档</el-button>
            </div>
            <el-table :data="current.materials || []" size="small" class="ledger-table" empty-text="暂无归档资料">
              <el-table-column prop="materialType" label="资料类型" width="150" show-overflow-tooltip/>
              <el-table-column prop="fileName" label="文件名称" min-width="220" show-overflow-tooltip/>
              <el-table-column prop="objectKey" label="存储位置" min-width="200" show-overflow-tooltip/>
            </el-table>
          </section>

          <section class="ledger-section">
            <div class="section-heading">
              <div><h4>续保跟进</h4><p>记录客户触达、报价及续保结果</p></div>
              <span class="section-count">{{ (current.followups || []).length }} 条</span>
            </div>
            <div class="entry-grid entry-grid--followup">
              <el-select v-model="followup.followupStatus" size="small" placeholder="跟进状态">
                <el-option v-for="x in followupStatuses" :key="x.value" :label="x.label" :value="x.value"/>
              </el-select>
              <el-input v-model="followup.followupContent" size="small" placeholder="填写本次沟通内容" clearable @keyup.enter.native="saveFollowup"/>
              <el-button type="primary" size="small" @click="saveFollowup">保存跟进</el-button>
            </div>
            <el-table :data="current.followups || []" size="small" class="ledger-table" empty-text="暂无续保跟进记录">
              <el-table-column prop="followupDate" label="跟进日期" width="130"/>
              <el-table-column label="跟进状态" width="110"><template slot-scope="scope"><el-tag size="mini" effect="plain">{{ followupStatusLabel(scope.row.followupStatus) }}</el-tag></template></el-table-column>
              <el-table-column prop="followupContent" label="跟进内容" min-width="300" show-overflow-tooltip/>
            </el-table>
          </section>

          <section class="ledger-section">
            <div class="section-heading">
              <div><h4>出险记录</h4><p>登记事故信息并持续跟踪理赔进度</p></div>
              <span class="section-count">{{ (current.claims || []).length }} 条</span>
            </div>
            <div class="entry-grid entry-grid--claim">
              <el-input v-model="claim.claimNo" size="small" placeholder="理赔编号" clearable/>
              <el-date-picker v-model="claim.accidentDate" size="small" type="date" value-format="yyyy-MM-dd" placeholder="出险日期"/>
              <el-input v-model="claim.description" size="small" placeholder="简要说明出险情况" clearable/>
              <el-button type="primary" size="small" @click="saveClaim">登记出险</el-button>
            </div>
            <el-table :data="current.claims || []" size="small" class="ledger-table" empty-text="暂无出险记录">
              <el-table-column prop="claimNo" label="理赔编号" min-width="180" show-overflow-tooltip/>
              <el-table-column prop="accidentDate" label="出险日期" width="130"/>
              <el-table-column prop="status" label="处理状态" width="120"/>
            </el-table>
          </section>
        </main>
      </div>
    </el-drawer>
  </div>
</template>
<script>/*
import { listInsuranceProducts, saveInsuranceProduct, deleteInsuranceProduct, listInsurancePolicies, getInsurancePolicy, saveInsurancePolicy, addInsuranceMaterial, addInsuranceFollowup, addInsuranceClaim, listInsuranceCoverageItems, saveInsuranceCoverageItem, deleteInsuranceCoverageItem } from '@/api/dist/insurance'
const emptyProduct = () => ({ id: null, insurerName: '', productName: '', insuranceType: '', coverageContent: '', coverageItemIds: [], commissionRate: 0, status: 'enabled' })
const emptyCoverageItem = () => ({ id: null, itemCode: '', itemName: '', insuranceType: '', itemCategory: 'commercial', coverageDescription: '', sortOrder: 0, status: 'enabled' })
const emptyPolicy = () => ({ id: null, orderId: null, policyNo: '', insurerName: '', productName: '', insuranceType: '', premiumYuan: null, commissionYuan: 0, status: 'draft', effectiveDate: null, expiryDate: null })
 export default { data () { return { tab: 'policies', loading: false, products: [], policies: [], total: 0, productOpen: false, policyOpen: false, detailOpen: false, current: null, product: emptyProduct(), policy: emptyPolicy(), material: { materialType: '', fileName: '', objectKey: '' }, followup: { followupStatus: 'pending', followupContent: '' }, claim: { claimNo: '', accidentDate: '', description: '', status: 'reported' }, query: { pageNum: 1, pageSize: 10, keyword: '', status: '' }, statuses: [{ value: 'draft', label: '草稿' }, { value: 'effective', label: '已生效' }, { value: 'expired', label: '已过期' }, { value: 'cancelled', label: '已取消' }], followupStatuses: [{ value: 'pending', label: '待跟进' }, { value: 'contacted', label: '已联系' }, { value: 'quoted', label: '已报价' }, { value: 'renewed', label: '已续保' }, { value: 'lost', label: '已流失' }], rules: { insurerName: [{ required: true, message: '请输入保险公司', trigger: 'blur' }], productName: [{ required: true, message: '请输入产品名称', trigger: 'blur' }], insuranceType: [{ required: true, message: '请输入保险类型', trigger: 'blur' }], coverageContent: [{ required: true, message: '请输入保障内容', trigger: 'blur' }] }, policyRules: { orderId: [{ required: true, message: '请输入订单ID', trigger: 'change' }], policyNo: [{ required: true, message: '请输入保单号', trigger: 'blur' }], insurerName: [{ required: true, message: '请输入保险公司', trigger: 'blur' }], productName: [{ required: true, message: '请输入产品名称', trigger: 'blur' }], insuranceType: [{ required: true, message: '请输入保险类型', trigger: 'blur' }], premiumYuan: [{ required: true, message: '请输入保费', trigger: 'change' }] } } }, created () { this.loadPolicies() }, methods: { load () { this.tab === 'products' ? this.loadProducts() : this.loadPolicies() }, loadProducts () { this.loading = true; listInsuranceProducts({ pageNum: 1, pageSize: 50 }).then(r => { this.products = r.records || [] }).finally(() => { this.loading = false }) }, loadPolicies () { this.loading = true; listInsurancePolicies(this.query).then(r => { this.policies = r.records || []; this.total = Number(r.total || 0) }).finally(() => { this.loading = false }) }, openProduct (row) { this.product = row ? Object.assign({}, row) : emptyProduct(); this.productOpen = true }, saveProduct () { this.$refs.productForm.validate(ok => { if (ok) saveInsuranceProduct(this.product).then(() => { this.productOpen = false; this.loadProducts() }) }) }, remove (row) { this.$modal.confirm('确认删除该保险产品？').then(() => deleteInsuranceProduct(row.id)).then(() => this.loadProducts()).catch(() => {}) }, openPolicy (row) { this.policy = row ? Object.assign({}, row, { premiumYuan: row.premiumCents / 100, commissionYuan: row.commissionCents / 100 }) : emptyPolicy(); this.policyOpen = true }, savePolicy () { this.$refs.policyForm.validate(ok => { if (ok) { const data = Object.assign({}, this.policy, { premiumCents: Math.round(this.policy.premiumYuan * 100), commissionCents: Math.round(this.policy.commissionYuan * 100) }); delete data.premiumYuan; delete data.commissionYuan; saveInsurancePolicy(data).then(() => { this.policyOpen = false; this.loadPolicies() }) } }) }, openDetail (row) { getInsurancePolicy(row.id).then(r => { this.current = r; this.detailOpen = true }) }, refreshDetail () { return getInsurancePolicy(this.current.id).then(r => { this.current = r }) }, saveMaterial () { addInsuranceMaterial(Object.assign({ policyId: this.current.id }, this.material)).then(() => { this.material = { materialType: '', fileName: '', objectKey: '' }; return this.refreshDetail() }) }, saveFollowup () { addInsuranceFollowup(Object.assign({ policyId: this.current.id }, this.followup)).then(() => { this.followup = { followupStatus: 'pending', followupContent: '' }; return this.refreshDetail() }) }, saveClaim () { addInsuranceClaim(Object.assign({ policyId: this.current.id }, this.claim)).then(() => { this.claim = { claimNo: '', accidentDate: '', description: '', status: 'reported' }; return this.refreshDetail() }) } } }
*/
import {
  addInsuranceClaim,
  addInsuranceFollowup,
  addInsuranceMaterial,
  deleteInsuranceCoverageItem,
  deleteInsuranceProduct,
  confirmInsurancePayment,
  getInsuranceDashboard,
  getInsurancePolicy,
  listInsuranceClaims,
  listInsuranceCoverageItems,
  listInsurancePolicies,
  listInsurancePolicyOrderOptions,
  listInsuranceProducts,
  listInsuranceRenewalTasks,
  saveInsuranceCoverageItem,
  saveInsurancePolicy,
  saveInsuranceProduct,
  uploadInsuranceMaterial
} from '@/api/dist/insurance'
import { requiredString, requiredSelect, amountRule, dateStartRule, dateEndRule } from '@/utils/dist-form-rules'

const emptyProduct = () => ({ id: null, insurerName: '', productName: '', insuranceType: '', coverageContent: '', coverageItemIds: [], commissionRate: 0, status: 'enabled' })
const emptyPolicy = () => ({ id: null, orderId: null, policyNo: '', insurerName: '', productName: '', insuranceType: '', premiumYuan: null, commissionYuan: 0, status: 'draft', effectiveDate: null, expiryDate: null })
const emptyCoverageItem = () => ({ id: null, itemCode: '', itemName: '', insuranceType: '', itemCategory: 'commercial', coverageDescription: '', sortOrder: 0, status: 'enabled' })

export default {
  data () {
    return {
      tab: 'policies', loading: false, products: [], policies: [], policyOrderOptions: [], coverageItems: [], enabledCoverageItems: [], renewalTasks: [], claims: [], dashboard: {}, total: 0,
      productOpen: false, policyOpen: false, detailOpen: false, coverageItemOpen: false, current: null, productCoverageRows: [],
      product: emptyProduct(), policy: emptyPolicy(), coverageItem: emptyCoverageItem(),
      material: { materialType: '', fileName: '', objectKey: '' },
      followup: { followupStatus: 'pending', followupContent: '' },
      claim: { claimNo: '', accidentDate: '', description: '', status: 'reported' },
      query: { pageNum: 1, pageSize: 10, keyword: '', status: '' },
      statuses: [{ value: 'draft', label: '草稿' }, { value: 'effective', label: '已生效' }, { value: 'expired', label: '已过期' }, { value: 'cancelled', label: '已取消' }],
      followupStatuses: [{ value: 'pending', label: '待跟进' }, { value: 'contacted', label: '已联系' }, { value: 'quoted', label: '已报价' }, { value: 'renewed', label: '已续保' }, { value: 'lost', label: '已流失' }],
      // 保险产品表单校验：
      // - insurerName/productName/insuranceType/coverageContent：必填 + 长度上限 64
      // - commissionRate：金额校验（0~1 比例），由 el-input-number 限制但仍做后端一致性校验
      // - status：启用/停用必选
      rules: {
        insurerName: [...requiredString('保险公司', 64)],
        productName: [...requiredString('产品名称', 64)],
        insuranceType: [...requiredString('保险类型', 32)],
        coverageContent: [...requiredString('保障内容摘要', 200)],
        commissionRate: amountRule('佣金比例', { min: 0, max: 1, allowZero: true }),
        status: requiredSelect('状态')
      },
      // 保单表单校验：车辆订单必选；保单号由服务端生成；保险公司/产品/类型必填；保费金额≥0；佣金金额≥0；status 必选
      // effectiveDate/expiryDate 在 computed 中以 policyRulesComputed 提供日期范围校验
      policyRules: {
        orderId: requiredSelect('订单'),
        insurerName: [...requiredString('保险公司', 64)],
        productName: [...requiredString('产品名称', 64)],
        insuranceType: [...requiredString('保险类型', 32)],
        premiumYuan: amountRule('保费', { min: 0, allowZero: false }),
        commissionYuan: amountRule('佣金', { min: 0, allowZero: true, required: false }),
        status: requiredSelect('状态')
      },
      // 保障项目表单校验：编码/名称/类型必填+长度；分类必选；保障说明必填+长度；默认保费≥0；status 必选
      coverageItemRules: {
        itemCode: [...requiredString('项目编码', 32)],
        itemName: [...requiredString('项目名称', 64)],
        insuranceType: [...requiredString('适用保险类型', 32)],
        itemCategory: requiredSelect('项目分类'),
        coverageDescription: [...requiredString('保障说明', 200)],
        defaultPremiumYuan: amountRule('默认保费', { min: 0.01, allowZero: false }),
        status: requiredSelect('状态')
      }
    }
  },
  created () {
    this.loadPolicies()
    this.loadCoverageItems()
    this.loadDashboard()
    this.loadRenewalTasks()
  },
  computed: {
    allPremiumYuan () {
      return this.productCoverageRows.filter(item => item.selected).reduce((total, item) => total + Number(item.premiumYuan || 0), 0).toFixed(2)
    },
    basicPremiumYuan () {
      return this.productCoverageRows.filter(item => item.selected && item.basicDefault).reduce((total, item) => total + Number(item.premiumYuan || 0), 0).toFixed(2)
    },
    // 保单日期范围校验：effectiveDate 早于 expiryDate
    // 由于依赖 this.policy 当前值，必须放 computed 中
    policyRulesWithDates () {
      return Object.assign({}, this.policyRules, {
        effectiveDate: dateStartRule('生效日期', () => this.policy.expiryDate, { required: false }),
        expiryDate: dateEndRule('到期日期', () => this.policy.effectiveDate, { required: false })
      })
    }
  },
  methods: {
    load () {
      if (this.tab === 'dashboard') { this.loadDashboard(); this.loadRenewalTasks() }
      else if (this.tab === 'renewals') this.loadRenewalTasks()
      else if (this.tab === 'claims') this.loadClaims()
      else if (this.tab === 'products') this.loadProducts()
      else if (this.tab === 'coverageItems') this.loadCoverageItems()
      else this.loadPolicies()
    },
    loadProducts () {
      this.loading = true
      listInsuranceProducts({ pageNum: 1, pageSize: 50 }).then(response => { const page = response.data || {}; this.products = page.records || [] }).finally(() => { this.loading = false })
    },
    loadCoverageItems () {
      this.loading = true
      return listInsuranceCoverageItems({ pageNum: 1, pageSize: 50 }).then(response => {
        const page = response.data || {}
        this.coverageItems = page.records || []
        this.enabledCoverageItems = this.coverageItems.filter(item => item.status === 'enabled')
      }).finally(() => { this.loading = false })
    },
    loadPolicies () {
      this.loading = true
      listInsurancePolicies(this.query).then(response => {
        const page = response.data || {}
        this.policies = page.records || []
        this.total = Number(page.total || 0)
      }).finally(() => { this.loading = false })
    },
    loadDashboard () {
      getInsuranceDashboard().then(response => { this.dashboard = response.data || {} })
    },
    loadRenewalTasks () {
      this.loading = true
      return listInsuranceRenewalTasks({ pageNum: 1, pageSize: 50, days: 60 }).then(response => {
        this.renewalTasks = (response.data || {}).records || []
      }).finally(() => { this.loading = false })
    },
    loadClaims () {
      this.loading = true
      return listInsuranceClaims({ pageNum: 1, pageSize: 50 }).then(response => {
        this.claims = (response.data || {}).records || []
      }).finally(() => { this.loading = false })
    },
    openProduct (row) {
      const open = () => {
        this.product = row ? Object.assign({}, row, { coverageItemIds: row.coverageItemIds || [] }) : emptyProduct()
        let configItems = []
        try { configItems = row && row.coverageConfigJson ? JSON.parse(row.coverageConfigJson) : [] } catch (error) { configItems = [] }
        const configs = new Map(configItems.map(item => [item.itemName, item]))
        this.productCoverageRows = this.coverageItems.map(item => {
          const config = configs.get(item.itemName)
          return Object.assign({}, item, { selected: Boolean(config), premiumYuan: config ? Number(config.premiumCents || 0) / 100 : Number(item.defaultPremiumCents || 0) / 100, basicDefault: config ? Boolean(config.basicDefault) : false })
        })
        this.productOpen = true
      }
      open()
    },
    saveProduct () {
      this.$refs.productForm.validate(valid => {
        if (!valid) return
        const coverageConfigJson = JSON.stringify(this.productCoverageRows.filter(item => item.selected).map(item => ({ itemName: item.itemName, description: item.coverageDescription || '', premiumCents: Math.round(Number(item.premiumYuan || 0) * 100), basicDefault: Boolean(item.basicDefault) })))
        saveInsuranceProduct(Object.assign({}, this.product, { coverageConfigJson })).then(() => { this.productOpen = false; this.loadProducts() })
      })
    },
    remove (row) {
      this.$modal.confirm('确认删除该保险产品？').then(() => deleteInsuranceProduct(row.id)).then(() => this.loadProducts()).catch(() => {})
    },
    openCoverageItem (row) {
      this.coverageItem = row ? Object.assign({}, row, { defaultPremiumYuan: Number(row.defaultPremiumCents || 0) / 100 }) : Object.assign(emptyCoverageItem(), { defaultPremiumYuan: 0 })
      this.coverageItemOpen = true
    },
    saveCoverageItem () {
      this.$refs.coverageItemForm.validate(valid => {
        if (valid) saveInsuranceCoverageItem(Object.assign({}, this.coverageItem, { defaultPremiumCents: Math.round(Number(this.coverageItem.defaultPremiumYuan || 0) * 100) })).then(() => {
          this.coverageItemOpen = false
          this.loadCoverageItems()
        })
      })
    },
    removeCoverageItem (row) {
      this.$modal.confirm('确认删除该保障项目？已被产品引用的项目不能删除。').then(() => deleteInsuranceCoverageItem(row.id)).then(() => this.loadCoverageItems()).catch(() => {})
    },
    coverageCategoryLabel (value) {
      return { mandatory: '交强险', commercial: '商业险', additional: '附加险' }[value] || value
    },
    formatYuan (value) {
      return (Number(value || 0) / 100).toFixed(2)
    },
    policyStatusLabel (value) {
      const status = this.statuses.find(item => item.value === value)
      return status ? status.label : (value || '未知状态')
    },
    policyStatusType (value) {
      return { effective: 'success', expired: 'warning', cancelled: 'info' }[value] || ''
    },
    followupStatusLabel (value) {
      const status = this.followupStatuses.find(item => item.value === value)
      return status ? status.label : (value || '-')
    },
    openPolicy (row) {
      if (row) {
        this.policy = Object.assign({}, row, { premiumYuan: row.premiumCents / 100, commissionYuan: row.commissionCents / 100 })
        this.policyOpen = true
        return
      }
      this.policy = emptyPolicy()
      listInsurancePolicyOrderOptions().then(response => {
        this.policyOrderOptions = response.data || []
        this.policyOpen = true
        this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate())
      })
    },
    policyOrderOptionLabel (item) {
      return [item.orderNo, item.customerName, item.variantName].filter(Boolean).join(' · ')
    },
    savePolicy () {
      this.$refs.policyForm.validate(valid => {
        if (!valid) return
        const payload = Object.assign({}, this.policy, { premiumCents: Math.round(this.policy.premiumYuan * 100), commissionCents: Math.round(this.policy.commissionYuan * 100) })
        delete payload.policyNo
        delete payload.premiumYuan
        delete payload.commissionYuan
        saveInsurancePolicy(payload).then(() => { this.policyOpen = false; this.loadPolicies() })
      })
    },
    confirmPayment (row) {
      this.$modal.confirm(`确认保单 ${row.policyNo} 已实际到账？确认后将计入保险已收业绩。`).then(() => confirmInsurancePayment(row.id)).then(() => {
        this.$modal.msgSuccess('收款确认成功')
        this.loadPolicies()
        this.loadDashboard()
      }).catch(() => {})
    },
    openDetail (row) { getInsurancePolicy(row.id).then(response => { this.current = this.enrichPolicyDetail(response.data || {}); this.detailOpen = true }) },
    refreshDetail () { return getInsurancePolicy(this.current.id).then(response => { this.current = this.enrichPolicyDetail(response.data || {}) }) },
    enrichPolicyDetail (policy) {
      const events = policy.events || []
      // 后端统一返回保单事件，页面按业务类型派生展示字段，避免维护两套跟进、理赔数据源。
      policy.followups = events.filter(event => event.eventType === 'renewal').map(event => ({ followupDate: event.eventDate, followupStatus: event.eventStatus, followupContent: event.eventContent }))
      policy.claims = events.filter(event => event.eventType === 'claim').map(event => {
        let extra = {}
        try { extra = event.extraJson ? JSON.parse(event.extraJson) : {} } catch (error) { extra = {} }
        return { claimNo: extra.claimNo || '', accidentDate: event.eventDate, status: event.eventStatus }
      })
      return policy
    },
    uploadMaterialFile (request) {
      uploadInsuranceMaterial(this.current.id, request.file).then(response => {
        const data = response.data || {}
        this.material.objectKey = data.objectKey
        this.material.fileName = data.fileName
        if (!this.material.materialType) this.material.materialType = '保单资料'
        this.$modal.msgSuccess('文件上传成功，请确认资料类型后归档')
      }).catch(() => {})
    },
    saveMaterial () {
      addInsuranceMaterial(Object.assign({ policyId: this.current.id }, this.material)).then(() => {
        this.material = { materialType: '', fileName: '', objectKey: '' }
        return this.refreshDetail()
      })
    },
    saveFollowup () {
      addInsuranceFollowup(Object.assign({ policyId: this.current.id }, this.followup)).then(() => {
        this.followup = { followupStatus: 'pending', followupContent: '' }
        return this.refreshDetail()
      })
    },
    saveClaim () {
      addInsuranceClaim(Object.assign({ policyId: this.current.id }, this.claim)).then(() => {
        this.claim = { claimNo: '', accidentDate: '', description: '', status: 'reported' }
        return this.refreshDetail()
      })
    }
  }
}
</script>
<style scoped>
.header{display:flex;justify-content:space-between;align-items:center;margin-bottom:16px}.toolbar{margin-bottom:12px}.dashboard-cards{margin:0 0 16px}.metric{min-height:84px;padding:14px;border:1px solid #dfe4ed;background:#fff;color:#606266}.metric strong{display:block;margin-top:8px;font-size:22px;color:#303133}.metric.warning strong{color:#e6a23c}.metric.success strong{color:#67c23a}
.ledger{min-height:100vh;background:#f7f8fa;color:#303133}.ledger-header{position:sticky;top:0;z-index:2;display:flex;justify-content:space-between;align-items:flex-start;padding:22px 28px 20px;border-bottom:1px solid #e4e7ed;background:#fff}.ledger-header__main{min-width:0}.ledger-eyebrow{margin-bottom:6px;color:#909399;font-size:12px}.ledger-title-row{display:flex;align-items:center;gap:10px}.ledger-title-row h3{overflow:hidden;margin:0;color:#1f2329;font-size:21px;font-weight:600;line-height:30px;text-overflow:ellipsis;white-space:nowrap}.ledger-meta{display:flex;flex-wrap:wrap;gap:8px 22px;margin-top:12px;color:#606266;font-size:13px}.ledger-meta span{display:flex;align-items:center;min-width:0}.ledger-meta i{margin-right:6px;color:#909399}.ledger-close{flex:0 0 36px;margin:-4px -8px 0 16px;padding:8px;color:#606266;font-size:18px}.ledger-body{padding:0 28px 32px}.ledger-section{padding:25px 0 28px;border-bottom:1px solid #e4e7ed}.ledger-section:last-child{border-bottom:0}.section-heading{display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:16px}.section-heading h4{margin:0;color:#303133;font-size:16px;font-weight:600;line-height:22px}.section-heading p{margin:4px 0 0;color:#909399;font-size:12px;line-height:18px}.section-count{flex:none;margin-left:16px;padding:3px 9px;border:1px solid #dcdfe6;border-radius:4px;background:#fff;color:#606266;font-size:12px;line-height:18px}.entry-grid{display:grid;gap:10px;margin-bottom:16px;padding:14px;border:1px solid #e4e7ed;border-radius:4px;background:#fff}.entry-grid--material{grid-template-columns:160px minmax(180px,1fr) auto auto}.entry-grid--followup{grid-template-columns:150px minmax(260px,1fr) auto}.entry-grid--claim{grid-template-columns:150px 150px minmax(220px,1fr) auto}.entry-grid .el-select,.entry-grid .el-date-editor{width:100%}.ledger-table{width:100%;border:1px solid #ebeef5;border-bottom:0}.ledger-table::before{display:none}
@media (max-width: 768px){.ledger-header{padding:18px 16px}.ledger-title-row{align-items:flex-start;flex-direction:column;gap:6px}.ledger-meta{gap:7px 14px}.ledger-body{padding:0 16px 24px}.entry-grid--material,.entry-grid--followup,.entry-grid--claim{grid-template-columns:1fr}.entry-grid .el-button,.entry-grid .el-upload,.entry-grid .el-upload .el-button{width:100%}.section-heading p{max-width:240px}}
</style>

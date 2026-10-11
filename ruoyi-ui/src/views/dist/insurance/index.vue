<template>
  <div class="app-container">
    <div class="header"><h2>保险管理</h2><el-button type="primary" size="small" @click="openPolicy()">新增保单</el-button></div>
    <el-tabs v-model="tab" @tab-click="load">
      <el-tab-pane label="保单管理" name="policies"><el-form :inline="true" size="small"><el-input v-model.trim="query.orderNo" placeholder="订单号" clearable/><el-input v-model="query.keyword" placeholder="保单号" clearable/><el-select v-model="query.status" clearable placeholder="保单状态"><el-option v-for="x in statuses" :key="x.value" :label="x.label" :value="x.value"/></el-select><el-button type="primary" @click="loadPolicies">查询</el-button></el-form><el-table :data="policies" v-loading="loading" border><el-table-column prop="policyNo" label="保单号"/><el-table-column label="业务类型" width="85"><template slot-scope="s">{{ policyKindLabel(s.row.policyKind) }}</template></el-table-column><el-table-column prop="orderNo" label="订单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="保险产品"/><el-table-column label="保障期限" min-width="180"><template slot-scope="s">{{ s.row.effectiveDate || '-' }} 至 {{ s.row.expiryDate || '-' }}</template></el-table-column><el-table-column label="保障状态" width="120"><template slot-scope="s"><el-tag :type="policyCoverageStatusType(s.row)" :title="policyCoverageHint(s.row)">{{ policyCoverageStatus(s.row) }}</el-tag></template></el-table-column><el-table-column label="收款"><template slot-scope="s"><el-tag :type="policyPaymentStatusType(s.row)">{{ policyPaymentStatusText(s.row) }}</el-tag></template></el-table-column><el-table-column label="操作" width="285"><template slot-scope="s"><el-button type="text" @click="openPolicy(s.row)">编辑</el-button><el-button v-if="s.row.status === 'effective' || s.row.status === 'expired'" type="text" @click="openRenewal(s.row)">创建续保单</el-button><el-button type="text" @click="openDetail(s.row)">保单台账</el-button><el-button v-if="s.row.status === 'effective' && s.row.payStatus === '0' && s.row.policyKind !== 'initial'" type="text" @click="confirmPayment(s.row)">确认收款</el-button></template></el-table-column></el-table><pagination v-show="total>0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadPolicies"/></el-tab-pane>
      <el-tab-pane label="工作台" name="dashboard">
        <el-row :gutter="12" class="dashboard-cards">
          <el-col :span="4"><div class="metric"><div>保单总数</div><strong>{{ dashboard.policyCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric warning"><div>待收款</div><strong>{{ dashboard.pendingPaymentCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric warning"><div>7天内到期</div><strong>{{ dashboard.expiringWithin7DaysCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric"><div>60天续保任务</div><strong>{{ dashboard.expiringWithin60DaysCount || 0 }}</strong></div></el-col>
          <el-col :span="4"><div class="metric"><div>理赔案件</div><strong>{{ dashboard.claimCount || 0 }}</strong></div></el-col>
        </el-row>
        <el-table :data="renewalTasks.slice(0, 5)" size="small" border><el-table-column prop="policyNo" label="保单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="productName" label="产品"/><el-table-column label="保障期限" min-width="180"><template slot-scope="s">{{ s.row.effectiveDate || '-' }} 至 {{ s.row.expiryDate || '-' }}</template></el-table-column><el-table-column label="保障状态" width="120"><template slot-scope="s"><el-tag :type="policyCoverageStatusType(s.row)" :title="policyCoverageHint(s.row)">{{ policyCoverageStatus(s.row) }}</el-tag></template></el-table-column><el-table-column label="操作" width="170"><template slot-scope="scope"><el-button type="text" @click="openRenewal(scope.row)">创建续保单</el-button><el-button type="text" @click="openDetail(scope.row)">跟进</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="续保任务" name="renewals">
        <el-table :data="renewalTasks" v-loading="loading" border><el-table-column prop="policyNo" label="保单号"/><el-table-column prop="customerName" label="客户"/><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="产品"/><el-table-column label="保障期限" min-width="180"><template slot-scope="s">{{ s.row.effectiveDate || '-' }} 至 {{ s.row.expiryDate || '-' }}</template></el-table-column><el-table-column label="保障状态" width="120"><template slot-scope="s"><el-tag :type="policyCoverageStatusType(s.row)" :title="policyCoverageHint(s.row)">{{ policyCoverageStatus(s.row) }}</el-tag></template></el-table-column><el-table-column label="操作" width="170"><template slot-scope="scope"><el-button type="text" @click="openRenewal(scope.row)">创建续保单</el-button><el-button type="text" @click="openDetail(scope.row)">跟进</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="理赔案件" name="claims">
        <div class="toolbar"><el-button type="primary" size="small" icon="el-icon-plus" @click="openClaim()">新增理赔</el-button></div>
        <el-table :data="claims" v-loading="loading" border><el-table-column prop="policyId" label="保单ID" width="100"/><el-table-column label="理赔编号" min-width="150"><template slot-scope="scope">{{ claimNo(scope.row) }}</template></el-table-column><el-table-column prop="eventDate" label="出险日期" width="120"/><el-table-column label="处理状态" width="110"><template slot-scope="scope"><el-tag size="mini" :type="claimStatusType(scope.row.eventStatus)">{{ claimStatusLabel(scope.row.eventStatus) }}</el-tag></template></el-table-column><el-table-column label="理赔金额(元)" width="120"><template slot-scope="scope">{{ formatClaimAmount(scope.row) }}</template></el-table-column><el-table-column prop="eventContent" label="出险说明" min-width="260" show-overflow-tooltip/><el-table-column prop="createBy" label="经办人" width="120"/><el-table-column label="操作" width="150" fixed="right"><template slot-scope="scope"><el-button type="text" @click="openClaim(scope.row)">处理</el-button><el-button type="text" @click="openDetail({ id: scope.row.policyId })">查看保单</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="保险产品" name="products"><div class="toolbar"><el-button type="primary" size="small" @click="openProduct()">新增产品</el-button></div><el-table :data="products" v-loading="loading" border><el-table-column prop="insurerName" label="保险公司"/><el-table-column prop="productName" label="产品名称"/><el-table-column prop="insuranceType" label="保险类型"/><el-table-column prop="coverageContent" label="保障内容"/><el-table-column label="默认成本(元)" width="115"><template slot-scope="s">{{ formatYuan(s.row.defaultCostCents) }}</template></el-table-column><el-table-column label="状态" width="150"><template slot-scope="s"><el-switch :value="s.row.status === 'enabled'" :disabled="productStatusUpdatingId !== null" active-text="启用" inactive-text="禁用" @change="toggleProductStatus(s.row, $event)"/></template></el-table-column><el-table-column label="操作"><template slot-scope="s"><el-button type="text" @click="openProduct(s.row)">编辑</el-button><el-button type="text" @click="remove(s.row)">删除</el-button></template></el-table-column></el-table></el-tab-pane>
      <el-tab-pane label="保障项目" name="coverageItems">
        <div class="toolbar"><el-button type="primary" size="small" @click="openCoverageItem()">新增保障项目</el-button></div>
        <el-table :data="coverageItems" v-loading="loading" border>
          <el-table-column prop="itemName" label="项目名称" width="160"/>
          <el-table-column prop="insuranceType" label="保险分类" width="140"/>
          <el-table-column prop="coverageDescription" label="保障说明" min-width="240" show-overflow-tooltip/>
          <el-table-column label="默认保费(元)" width="130"><template slot-scope="scope">{{ formatYuan(scope.row.defaultPremiumCents) }}</template></el-table-column>
          <el-table-column prop="status" label="状态" width="90"><template slot-scope="scope">{{ scope.row.status === 'enabled' ? '启用' : '停用' }}</template></el-table-column>
          <el-table-column label="操作" width="130"><template slot-scope="scope"><el-button type="text" @click="openCoverageItem(scope.row)">编辑</el-button><el-button type="text" @click="removeCoverageItem(scope.row)">删除</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
    <el-dialog :visible.sync="claimOpen" :title="claim.id ? '处理理赔案件' : '新增理赔案件'" width="620px" append-to-body @closed="resetClaim">
      <el-form ref="claimForm" :model="claim" :rules="claimRules" label-width="100px">
        <el-form-item label="关联保单" prop="policyId"><el-select v-model="claim.policyId" :disabled="Boolean(claim.id)" filterable placeholder="请选择已建档保单" style="width:100%"><el-option v-for="item in claimPolicies" :key="item.id" :label="claimPolicyLabel(item)" :value="item.id"/></el-select></el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="理赔编号" prop="claimNo"><el-input v-model="claim.claimNo" maxlength="100" show-word-limit/></el-form-item></el-col><el-col :span="12"><el-form-item label="出险日期" prop="accidentDate"><el-date-picker v-model="claim.accidentDate" type="date" value-format="yyyy-MM-dd" style="width:100%"/></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="处理状态" prop="status"><el-select v-model="claim.status" style="width:100%"><el-option v-for="item in claimStatuses" :key="item.value" :label="item.label" :value="item.value"/></el-select></el-form-item></el-col><el-col :span="12"><el-form-item label="理赔金额(元)"><el-input-number v-model="claim.claimAmountYuan" :min="0" :precision="2" style="width:100%"/></el-form-item></el-col></el-row>
        <el-form-item label="出险说明" prop="description"><el-input v-model="claim.description" type="textarea" :rows="4" maxlength="1000" show-word-limit/></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="saveClaimFromDialog">保存</el-button><el-button @click="claimOpen=false">取消</el-button></span>
    </el-dialog>
    <el-dialog :visible.sync="productOpen" title="保险产品配置" width="820px">
      <el-form ref="productForm" :model="product" :rules="rules" label-width="110px">
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="保险公司" prop="insurerName"><el-input v-model="product.insurerName"/></el-form-item></el-col><el-col :span="12"><el-form-item label="产品名称" prop="productName"><el-input v-model="product.productName"/></el-form-item></el-col></el-row>
        <el-form-item label="保险类型" prop="insuranceType"><el-select v-model="product.insuranceType" placeholder="请选择保险类型" style="width: 100%"><el-option v-for="item in insuranceTypes" :key="item.value" :label="item.label" :value="item.value"/></el-select></el-form-item>
        <el-form-item label="默认成本(元)" prop="defaultCostYuan"><el-input-number v-model="product.defaultCostYuan" :min="0" :precision="2" style="width:100%"/></el-form-item>
        <el-form-item label="保障内容摘要"><el-input v-model="product.coverageContent" type="textarea" placeholder="可留空，保存时将按已选项目自动生成"/></el-form-item>
        <el-form-item label="保障项目"><el-table :data="productCoverageRows" size="small" border><el-table-column label="选择" width="65"><template slot-scope="scope"><el-checkbox v-model="scope.row.selected"/></template></el-table-column><el-table-column prop="itemName" label="保障项目" min-width="150"/><el-table-column prop="coverageDescription" label="保障说明" min-width="190" show-overflow-tooltip/><el-table-column label="项目保费(元)" width="145"><template slot-scope="scope"><el-input-number v-model="scope.row.premiumYuan" :min="0" :precision="2" :disabled="!scope.row.selected" size="mini"/></template></el-table-column><el-table-column label="基本险" width="90"><template slot-scope="scope"><el-checkbox v-model="scope.row.basicDefault" :disabled="!scope.row.selected"/></template></el-table-column></el-table><div class="coverage-total">全险：{{ allPremiumYuan }} 元　基本险：{{ basicPremiumYuan }} 元</div></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="product.status"><el-option label="启用" value="enabled"/><el-option label="停用" value="disabled"/></el-select></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="saveProduct">保存</el-button><el-button @click="productOpen=false">取消</el-button></span>
    </el-dialog>
    <el-dialog :visible.sync="policyOpen" title="保险保单" width="600px" append-to-body>
      <el-form ref="policyForm" :model="policy" :rules="policyRulesWithDates" label-width="110px">
        <el-form-item label="业务类型" prop="policyKind"><el-select v-model="policy.policyKind" :disabled="Boolean(policy.id)" style="width:100%"><el-option v-for="item in policyKindOptions" :key="item.value" :label="item.label" :value="item.value"/></el-select></el-form-item>
        <el-form-item label="车辆订单号" prop="orderId">
          <el-input v-if="policy.id || policy.policyKind === 'renewal'" :value="policy.orderNo" disabled/>
          <el-select v-else v-model="policy.orderId" filterable placeholder="请选择车辆订单号" style="width:100%" @change="handlePolicyOrderChange">
            <el-option v-for="item in policyOrderOptions" :key="item.orderId" :label="policyOrderOptionLabel(item)" :value="item.orderId"/>
          </el-select>
        </el-form-item>
        <el-form-item label="保险公司" prop="insurerName"><el-input v-model="policy.insurerName" maxlength="64" show-word-limit/></el-form-item>
        <el-form-item label="产品名称" prop="productName">
          <el-input v-if="policy.id" v-model="policy.productName" maxlength="64" show-word-limit/>
          <el-select v-else v-model="policy.productId" filterable placeholder="请选择保险产品" style="width:100%" @change="handlePolicyProductChange">
            <el-option v-if="policy.productId && !hasPolicyProductOption(policy.productId)" :label="policy.productName" :value="policy.productId"/>
            <el-option v-for="item in policyProductOptions" :key="item.id" :label="policyProductOptionLabel(item)" :value="item.id"/>
          </el-select>
        </el-form-item>
        <el-form-item label="保险类型" prop="insuranceType"><el-select v-model="policy.insuranceType" placeholder="请选择保险类型" style="width: 100%"><el-option v-for="item in insuranceTypes" :key="item.value" :label="item.label" :value="item.value"/></el-select></el-form-item>
        <el-form-item label="保费(元)" prop="premiumYuan"><el-input-number v-model="policy.premiumYuan" :min="0" :precision="2" :disabled="policyPremiumLocked"/></el-form-item>
        <el-form-item label="保险成本(元)" prop="costYuan"><el-input-number v-model="policy.costYuan" :min="0" :precision="2" :disabled="policyCostLocked" style="width:100%"/><span class="form-tip">生效后冻结成本快照，用于保险利润=保费-成本。</span></el-form-item>
        <el-form-item label="状态" prop="status"><el-select v-model="policy.status"><el-option v-for="x in statuses" :key="x.value" :label="x.label" :value="x.value"/></el-select></el-form-item>
        <el-form-item label="生效日期" prop="effectiveDate"><el-date-picker v-model="policy.effectiveDate" type="date" value-format="yyyy-MM-dd"/></el-form-item>
        <el-form-item label="到期日期" prop="expiryDate"><el-date-picker v-model="policy.expiryDate" type="date" value-format="yyyy-MM-dd"/></el-form-item>
      </el-form>
      <span slot="footer"><el-button type="primary" @click="savePolicy">保存</el-button><el-button @click="policyOpen=false">取消</el-button></span>
    </el-dialog>
    <el-dialog :visible.sync="coverageItemOpen" title="保障项目" width="560px">
      <el-form ref="coverageItemForm" :model="coverageItem" :rules="coverageItemRules" label-width="110px">
        <el-form-item label="项目名称" prop="itemName"><el-input v-model="coverageItem.itemName"/></el-form-item>
        <el-form-item label="保险分类" prop="insuranceType"><el-select v-model="coverageItem.insuranceType" placeholder="请选择保险分类" style="width: 100%"><el-option v-for="item in insuranceTypes" :key="item.value" :label="item.label" :value="item.value"/></el-select></el-form-item>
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
  listInsuranceProductOptions,
  listInsuranceProducts,
  listInsuranceRenewalTasks,
  saveInsuranceCoverageItem,
  saveInsurancePolicy,
  saveInsuranceProduct,
  updateInsuranceClaim,
  updateInsuranceProductStatus,
  uploadInsuranceMaterial
} from '@/api/dist/insurance'
import { requiredString, requiredSelect, amountRule, dateStartRule, dateEndRule } from '@/utils/dist-form-rules'

const emptyProduct = () => ({ id: null, insurerName: '', productName: '', insuranceType: '', coverageContent: '', coverageItemIds: [], defaultCostYuan: 0, status: 'enabled' })
const emptyPolicy = () => ({ id: null, orderId: null, orderNo: '', policyKind: 'initial', renewalOfPolicyId: null, productId: null, insurerName: '', productName: '', insuranceType: '', premiumYuan: null, costYuan: null, status: 'draft', effectiveDate: null, expiryDate: null })
const emptyCoverageItem = () => ({ id: null, itemCode: '', itemName: '', insuranceType: '', itemCategory: 'commercial', coverageDescription: '', sortOrder: 0, status: 'enabled' })
const emptyClaim = () => ({ id: null, policyId: null, claimNo: '', accidentDate: '', status: 'reported', claimAmountYuan: null, description: '' })

export default {
  data () {
    return {
      tab: 'policies', loading: false, products: [], policies: [], policyOrderOptions: [], policyProductOptions: [], coverageItems: [], enabledCoverageItems: [], renewalTasks: [], claims: [], dashboard: {}, total: 0,
      productOpen: false, policyOpen: false, detailOpen: false, coverageItemOpen: false, claimOpen: false, current: null, productCoverageRows: [], claimPolicies: [], productStatusUpdatingId: null, policyPremiumLocked: false, policyCostLocked: false, policyRouteHandled: '',
      product: emptyProduct(), policy: emptyPolicy(), coverageItem: emptyCoverageItem(),
      material: { materialType: '', fileName: '', objectKey: '' },
      followup: { followupStatus: 'pending', followupContent: '' },
      claim: emptyClaim(),
      query: { pageNum: 1, pageSize: 10, orderNo: this.$route.query.orderNo || '', keyword: '', status: '' },
      statuses: [{ value: 'draft', label: '草稿' }, { value: 'effective', label: '已生效' }, { value: 'expired', label: '已过期' }, { value: 'cancelled', label: '已取消' }],
      policyKindOptions: [{ value: 'initial', label: '购车初保' }, { value: 'renewal', label: '保险续保' }],
      // 与保障项目种子数据及服务端精确匹配规则保持一致，避免同一险种因手工录入差异无法关联保障项目。
      insuranceTypes: [{ value: '交强险', label: '交强险' }, { value: '商业保险', label: '商业保险' }, { value: '附加险', label: '附加险' }],
      followupStatuses: [{ value: 'pending', label: '待跟进' }, { value: 'contacted', label: '已联系' }, { value: 'quoted', label: '已报价' }, { value: 'renewed', label: '已续保' }, { value: 'lost', label: '已流失' }],
      claimStatuses: [{ value: 'reported', label: '已报案' }, { value: 'assessing', label: '理赔中' }, { value: 'settled', label: '已结案' }, { value: 'closed', label: '已关闭' }],
      // 保险产品表单校验：
      // - insurerName/productName/insuranceType/coverageContent：必填 + 长度上限 64
      // - status：启用/停用必选
      rules: {
        insurerName: [...requiredString('保险公司', 64)],
        productName: [...requiredString('产品名称', 64)],
        insuranceType: requiredSelect('保险类型'),
        coverageContent: [...requiredString('保障内容摘要', 200)],
        defaultCostYuan: amountRule('默认成本', { min: 0, allowZero: true }),
        status: requiredSelect('状态')
      },
      // 草稿可先只关联订单；进入非草稿状态时在 computed 中恢复完整资料、金额和期限校验。
      policyRules: {
        policyKind: requiredSelect('业务类型'),
        orderId: requiredSelect('订单'),
        insurerName: [...requiredString('保险公司', 64)],
        productName: [...requiredString('产品名称', 64)],
        insuranceType: requiredSelect('保险类型'),
        premiumYuan: amountRule('保费', { min: 0, allowZero: false }),
        costYuan: amountRule('保险成本', { required: false, min: 0, allowZero: true }),
        status: requiredSelect('状态')
      },
      // 保障项目表单校验：编码由服务端生成；用户只选择一个保险分类，后台项目分类由该值自动映射。
      coverageItemRules: {
        itemName: [...requiredString('项目名称', 64)],
        insuranceType: requiredSelect('保险分类'),
        coverageDescription: [...requiredString('保障说明', 200)],
        defaultPremiumYuan: amountRule('默认保费', { min: 0.01, allowZero: false }),
        status: requiredSelect('状态')
      },
      claimRules: {
        policyId: requiredSelect('关联保单'),
        claimNo: [...requiredString('理赔编号', 100)],
        accidentDate: requiredSelect('出险日期'),
        status: requiredSelect('处理状态'),
        description: [...requiredString('出险说明', 1000)]
      }
    }
  },
  created () {
    this.loadPolicies()
    this.loadCoverageItems()
    this.loadDashboard()
    this.loadRenewalTasks()
    this.openPolicyFromRoute()
  },
  activated () {
    this.syncOrderNoFromRoute()
    this.openPolicyFromRoute()
  },
  watch: {
    '$route.query.orderNo' () {
      this.syncOrderNoFromRoute()
    },
    '$route.query.policyId' () {
      this.openPolicyFromRoute()
    }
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
      const rules = Object.assign({}, this.policyRules)
      if (this.policy.status === 'draft') {
        rules.insurerName = []
        rules.productName = []
        rules.insuranceType = []
        rules.premiumYuan = []
        rules.costYuan = []
        rules.effectiveDate = []
        rules.expiryDate = []
        return rules
      }
      rules.costYuan = amountRule('保险成本', { min: 0, allowZero: true })
      return Object.assign(rules, {
        effectiveDate: dateStartRule('生效日期', () => this.policy.expiryDate),
        expiryDate: dateEndRule('到期日期', () => this.policy.effectiveDate)
      })
    }
  },
  methods: {
    syncOrderNoFromRoute () {
      const orderNo = this.$route.query.orderNo || ''
      if (this.query.orderNo === orderNo) return
      this.query.orderNo = orderNo
      this.query.pageNum = 1
      this.loadPolicies()
    },
    openPolicyFromRoute () {
      const policyId = Number(this.$route.query.policyId)
      const routeKey = String(policyId)
      const samePolicyAlreadyOpen = (this.policyOpen && Number(this.policy.id) === policyId) ||
        (this.detailOpen && Number(this.current && this.current.id) === policyId)
      if (!Number.isInteger(policyId) || policyId <= 0 ||
        (this.policyRouteHandled === routeKey && samePolicyAlreadyOpen)) return
      this.policyRouteHandled = String(policyId)
      getInsurancePolicy(policyId).then(response => {
        const policy = response.data || {}
        if (policy.status === 'draft') {
          this.openPolicy(policy)
          return
        }
        this.current = this.enrichPolicyDetail(policy)
        this.detailOpen = true
      }).catch(() => { this.policyRouteHandled = '' })
    },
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
    loadClaimPolicies () {
      return listInsurancePolicies({ pageNum: 1, pageSize: 50 }).then(response => {
        this.claimPolicies = (response.data || {}).records || []
      })
    },
    openClaim (row) {
      this.loadClaimPolicies().then(() => {
        if (row) {
          const extra = this.parseClaimExtra(row)
          this.claim = { id: row.id, policyId: row.policyId, claimNo: extra.claimNo || '', accidentDate: row.eventDate, status: row.eventStatus, claimAmountYuan: extra.claimAmountCents == null ? null : Number(extra.claimAmountCents) / 100, description: row.eventContent || '' }
        } else {
          this.claim = emptyClaim()
        }
        this.claimOpen = true
        this.$nextTick(() => this.$refs.claimForm && this.$refs.claimForm.clearValidate())
      })
    },
    resetClaim () {
      this.claim = emptyClaim()
    },
    saveClaimFromDialog () {
      this.$refs.claimForm.validate(valid => {
        if (!valid) return
        const payload = Object.assign({}, this.claim, { claimAmountCents: this.claim.claimAmountYuan == null ? null : Math.round(Number(this.claim.claimAmountYuan) * 100) })
        delete payload.id
        delete payload.claimAmountYuan
        const request = this.claim.id ? updateInsuranceClaim(this.claim.id, payload) : addInsuranceClaim(payload)
        request.then(() => {
          this.$modal.msgSuccess(this.claim.id ? '理赔案件处理成功' : '理赔案件新增成功')
          this.claimOpen = false
          this.loadClaims()
          this.loadDashboard()
        })
      })
    },
    parseClaimExtra (row) {
      try { return row.extraJson ? JSON.parse(row.extraJson) : {} } catch (error) { return {} }
    },
    claimNo (row) {
      return this.parseClaimExtra(row).claimNo || '-'
    },
    formatClaimAmount (row) {
      const amount = this.parseClaimExtra(row).claimAmountCents
      return amount == null ? '-' : this.formatYuan(amount)
    },
    claimPolicyLabel (item) {
      return [item.policyNo, item.customerName, item.productName].filter(Boolean).join(' - ')
    },
    claimStatusLabel (value) {
      const status = this.claimStatuses.find(item => item.value === value)
      return status ? status.label : (value || '-')
    },
    claimStatusType (value) {
      return { reported: 'warning', assessing: 'primary', settled: 'success', closed: 'info' }[value] || 'info'
    },
    openProduct (row) {
      const open = () => {
        this.product = row ? Object.assign({}, row, { coverageItemIds: row.coverageItemIds || [], defaultCostYuan: row.defaultCostCents == null ? 0 : Number(row.defaultCostCents) / 100 }) : emptyProduct()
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
        // 将保障项目主键写入产品快照，报价服务才能校验 App 提交的可选项目并按方案重新计价。
        const coverageConfigJson = JSON.stringify(this.productCoverageRows.filter(item => item.selected).map(item => ({ coverageItemId: item.id, itemName: item.itemName, description: item.coverageDescription || '', premiumCents: Math.round(Number(item.premiumYuan || 0) * 100), basicDefault: Boolean(item.basicDefault) })))
        const payload = Object.assign({}, this.product, { coverageConfigJson, defaultCostCents: Math.round(Number(this.product.defaultCostYuan || 0) * 100) })
        delete payload.defaultCostYuan
        saveInsuranceProduct(payload).then(() => { this.productOpen = false; this.loadProducts() })
      })
    },
    remove (row) {
      this.$modal.confirm('确认删除该保险产品？').then(() => deleteInsuranceProduct(row.id)).then(() => this.loadProducts()).catch(() => {})
    },
    toggleProductStatus (row, enabled) {
      if (this.productStatusUpdatingId !== null) return
      const status = enabled ? 'enabled' : 'disabled'
      const action = enabled ? '启用' : '禁用'
      this.$modal.confirm(`确认${action}保险产品“${row.productName}”？${enabled ? '启用后会展示在 App 购车保险方案中。' : '禁用后 App 将不再展示，历史保单不受影响。'}`)
        .then(() => {
          this.productStatusUpdatingId = row.id
          return updateInsuranceProductStatus(row.id, status)
        })
        .then(() => this.loadProducts())
        // Element 的开关会先显示用户点击后的值；取消或接口失败时按服务端状态重载，避免页面显示与真实状态不一致。
        .catch(() => this.loadProducts())
        .finally(() => { this.productStatusUpdatingId = null })
    },
    openCoverageItem (row) {
      this.coverageItem = row ? Object.assign({}, row, { insuranceType: row.insuranceType || this.insuranceTypeFromCategory(row.itemCategory), defaultPremiumYuan: Number(row.defaultPremiumCents || 0) / 100 }) : Object.assign(emptyCoverageItem(), { defaultPremiumYuan: 0 })
      this.coverageItemOpen = true
    },
    saveCoverageItem () {
      this.$refs.coverageItemForm.validate(valid => {
        if (valid) saveInsuranceCoverageItem(Object.assign({}, this.coverageItem, { itemCategory: this.coverageCategoryFromInsuranceType(this.coverageItem.insuranceType), defaultPremiumCents: Math.round(Number(this.coverageItem.defaultPremiumYuan || 0) * 100) })).then(() => {
          this.coverageItemOpen = false
          this.loadCoverageItems()
        })
      })
    },
    removeCoverageItem (row) {
      this.$modal.confirm('确认删除该保障项目？已被产品引用的项目不能删除。').then(() => deleteInsuranceCoverageItem(row.id)).then(() => this.loadCoverageItems()).catch(() => {})
    },
    coverageCategoryFromInsuranceType (value) {
      return { '交强险': 'mandatory', '商业保险': 'commercial', '附加险': 'additional' }[value] || 'commercial'
    },
    insuranceTypeFromCategory (value) {
      return { mandatory: '交强险', commercial: '商业保险', additional: '附加险' }[value] || ''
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
    policyCoverageStatus (policy) {
      if (policy.status === 'draft') return '草稿'
      if (policy.status === 'cancelled') return '已取消'
      if (policy.status === 'expired') return '已过期'
      const effectiveDate = String(policy.effectiveDate || '').slice(0, 10)
      const expiryDate = String(policy.expiryDate || '').slice(0, 10)
      const now = new Date()
      const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
      if (effectiveDate && effectiveDate > today) return '待生效'
      if (expiryDate && expiryDate < today) return '已过期'
      if (policy.status === 'effective' && effectiveDate && expiryDate) return '保障中'
      return policy.effectiveDate || policy.expiryDate ? '保障日期待完善' : this.policyStatusLabel(policy.status)
    },
    policyCoverageStatusType (policy) {
      return { '保障中': 'success', '待生效': 'warning', '已过期': 'info', '已取消': 'info', '草稿': 'info' }[this.policyCoverageStatus(policy)] || 'warning'
    },
    policyCoverageHint (policy) {
      if (policy.status === 'effective' && policy.effectiveDate) {
        const effectiveDate = String(policy.effectiveDate).slice(0, 10)
        const now = new Date()
        const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
        if (effectiveDate > today) return `保单已录入，保障将于 ${effectiveDate} 开始；到达生效日后才能办理交车`
      }
      return `保单状态：${this.policyStatusLabel(policy.status)}；保障期限：${policy.effectiveDate || '-'} 至 ${policy.expiryDate || '-'}`
    },
    policyPaymentStatusText (policy) {
      if (policy.payStatus === '2') return '已退款'
      // 购车初保随订单尾款收取，不由保险部在保单页单独确认。
      if (policy.policyKind === 'initial') {
        return policy.payStatus === '1' ? '尾款已支付' : '待付购车尾款'
      }
      return policy.payStatus === '1' ? '已收款' : '待确认收款'
    },
    policyPaymentStatusType (policy) {
      if (policy.payStatus === '1') return 'success'
      return policy.policyKind === 'initial' && policy.payStatus !== '2' ? 'warning' : 'info'
    },
    policyKindLabel (value) {
      return { initial: '初保', renewal: '续保', legacy: '历史' }[value] || '历史'
    },
    followupStatusLabel (value) {
      const status = this.followupStatuses.find(item => item.value === value)
      return status ? status.label : (value || '-')
    },
    openPolicy (row) {
      if (row) {
        this.policy = Object.assign({}, row, {
          policyKind: row.policyKind || 'legacy',
          premiumYuan: row.premiumCents == null ? null : Number(row.premiumCents) / 100,
          costYuan: row.costCents == null ? null : Number(row.costCents) / 100
        })
        this.policyPremiumLocked = false
        this.policyCostLocked = this.policy.policyKind === 'initial' && this.policy.status !== 'draft'
        this.policyOpen = true
        this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate())
        return
      }
      this.policy = emptyPolicy()
      this.policyPremiumLocked = false
      this.policyCostLocked = false
      Promise.all([listInsurancePolicyOrderOptions(), listInsuranceProductOptions()]).then(([orderResponse, productResponse]) => {
        this.policyOrderOptions = orderResponse.data || []
        this.policyProductOptions = productResponse.data || []
        this.policyOpen = true
        this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate())
      })
    },
    openRenewal (row) {
      getInsurancePolicy(row.id).then(response => {
        const source = response.data || row
        this.policy = Object.assign(emptyPolicy(), {
          orderId: source.orderId,
          orderNo: source.orderNo,
          policyKind: 'renewal',
          renewalOfPolicyId: source.id,
          productId: source.productId || null,
          insurerName: source.insurerName || '',
          productName: source.productName || '',
          insuranceType: source.insuranceType || '',
          costYuan: source.costCents == null ? null : Number(source.costCents) / 100,
          effectiveDate: source.expiryDate || null,
          expiryDate: null
        })
        this.policyPremiumLocked = false
        this.policyCostLocked = false
        listInsuranceProductOptions().then(productResponse => {
          this.policyProductOptions = productResponse.data || []
          this.policyOpen = true
          this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate())
        })
      })
    },
    policyOrderOptionLabel (item) {
      return [item.orderNo, item.customerName, item.variantName].filter(Boolean).join(' · ')
    },
    policyProductOptionLabel (item) {
      return [item.productName, item.insurerName, item.insuranceType].filter(Boolean).join(' · ')
    },
    hasPolicyProductOption (productId) {
      return this.policyProductOptions.some(item => item.id === productId)
    },
    handlePolicyOrderChange (orderId) {
      const order = this.policyOrderOptions.find(item => item.orderId === orderId)
      if (!order) return
      // 后台返回的是下单快照，必须整体带入，不能用当前产品价格覆盖历史订单报价。
      Object.assign(this.policy, {
        productId: order.productId || null,
        insurerName: order.insurerName || '',
        productName: order.productName || '',
        insuranceType: order.insuranceType || '',
        premiumYuan: order.premiumCents == null ? null : Number(order.premiumCents) / 100,
        costYuan: null
      })
      this.policyPremiumLocked = order.premiumCents != null
      this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate(['productName', 'insurerName', 'insuranceType', 'premiumYuan']))
    },
    handlePolicyProductChange (productId) {
      const product = this.policyProductOptions.find(item => item.id === productId)
      if (!product) return
      Object.assign(this.policy, {
        productId: product.id,
        insurerName: product.insurerName || '',
        productName: product.productName || '',
        insuranceType: product.insuranceType || '',
        costYuan: product.defaultCostCents == null ? 0 : Number(product.defaultCostCents) / 100
      })
      this.$nextTick(() => this.$refs.policyForm && this.$refs.policyForm.clearValidate(['productName', 'insurerName', 'insuranceType']))
    },
    savePolicy () {
      this.$refs.policyForm.validate(valid => {
        if (!valid) return
        const payload = Object.assign({}, this.policy, {
          premiumCents: this.policy.premiumYuan == null ? null : Math.round(Number(this.policy.premiumYuan) * 100),
          costCents: this.policy.costYuan == null ? null : Math.round(Number(this.policy.costYuan) * 100)
        })
        delete payload.policyNo
        delete payload.premiumYuan
        delete payload.costYuan
        // 锁定金额由服务端直接读取订单报价，前端不再回传，避免请求被修改后覆盖下单金额。
        if (this.policyPremiumLocked) delete payload.premiumCents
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

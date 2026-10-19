<template>
  <div class="app-container">
    <el-row :gutter="12" class="workbench-row">
      <el-col v-for="item in workbenchCards" :key="item.key" :xs="12" :sm="8" :md="4">
        <button type="button" class="workbench-card" :class="item.level" @click="applyWorkbenchFilter(item)">
          <span>{{ item.label }}</span><strong>{{ item.value }}</strong>
        </button>
      </el-col>
    </el-row>
    <div class="page-head">
      <div>
        <div class="page-title">金融业务管理</div>
        <div class="page-subtitle">管理贷款档案、资料核验、审批放款和月供台账</div>
      </div>
      <div class="page-head-actions">
        <el-tag size="small" :type="financeContact.configured ? 'success' : 'warning'">{{ financeContact.configured ? '还款联系人已配置' : '还款联系人待配置' }}</el-tag>
        <el-button v-hasPermi="['dist:finance:audit']" size="small" icon="el-icon-phone" @click="openContactConfig">还款指引配置</el-button>
        <el-button v-if="queryParams.paymentType !== 'full'" v-hasPermi="['dist:finance:add']" type="primary" size="small" icon="el-icon-plus" @click="handleAdd">建立金融档案</el-button>
      </div>
    </div>

    <el-card class="referral-finance-card" shadow="never">
      <div slot="header" class="referral-finance-head">
        <div><strong>转介绍代还与贷款结清</strong><span>银行付款或约定账户付款后，由金融部上传凭证并登记；APP不收取月供。</span></div>
        <div class="referral-finance-actions">
          <el-radio-group v-model="referralWorkView" size="mini" @change="loadReferralFinanceWork">
            <el-radio-button label="pending">待办</el-radio-button>
            <el-radio-button label="completed">已完成</el-radio-button>
          </el-radio-group>
          <el-button type="text" icon="el-icon-refresh" @click="loadReferralFinanceWork">刷新</el-button>
        </div>
      </div>
      <el-tabs v-model="referralFinanceTab">
        <el-tab-pane :label="`月供代还（${referralPaymentWorks.length}）`" name="payment">
          <el-table v-loading="referralWorkLoading" :data="referralPaymentWorks" size="small" border>
            <el-table-column label="申请人" min-width="145" show-overflow-tooltip>
              <template slot-scope="scope">
                <div class="referral-work-main">{{ scope.row.beneficiaryName || '车主' }}</div>
                <div class="referral-work-sub">{{ maskPhone(scope.row.beneficiaryPhone) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="抵扣贷款" min-width="205" show-overflow-tooltip>
              <template slot-scope="scope">
                <div class="referral-work-main">{{ vehicleName(scope.row.loanModelName, scope.row.loanVariantName) }}</div>
                <div class="referral-work-sub">{{ scope.row.financeInstitutionName || '贷款订单' }} · {{ scope.row.loanOrderNo || '-' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="推荐订单" min-width="235" show-overflow-tooltip>
              <template slot-scope="scope">
                <div class="referral-work-main">{{ scope.row.referralCustomerName || '推荐客户' }} · {{ scope.row.referralVehicleName || '购车订单' }}</div>
                <div class="referral-work-sub">推荐单号 {{ scope.row.referralOrderNo || '-' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="抵扣期次" min-width="155">
              <template slot-scope="scope">
                <div class="referral-work-main">{{ scope.row.repaymentPeriodNo ? `第 ${scope.row.repaymentPeriodNo} 期` : '期次待确认' }}</div>
                <div class="referral-work-sub">{{ formatWorkDate(scope.row.repaymentDueDate) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="代还金额" width="125" align="right"><template slot-scope="scope"><span class="referral-work-amount">{{ money(scope.row.amountCents) }}</span></template></el-table-column>
            <el-table-column label="申请时间" min-width="150"><template slot-scope="scope">{{ formatWorkDateTime(scope.row.submittedTime || scope.row.createTime) }}</template></el-table-column>
            <el-table-column label="办理状态" min-width="135"><template slot-scope="scope"><el-tag size="mini" :type="benefitStatusMeta(scope.row.benefitStatus).type">{{ benefitStatusMeta(scope.row.benefitStatus).label }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="220" fixed="right" align="center"><template slot-scope="scope"><template v-if="scope.row.benefitStatus === 'review_pending'"><el-button v-hasPermi="['dist:finance:audit']" type="text" size="mini" @click="reviewReferralWork(scope.row, true)">通过</el-button><el-button v-hasPermi="['dist:finance:audit']" type="text" size="mini" class="danger-text" @click="reviewReferralWork(scope.row, false)">驳回</el-button></template><el-button v-if="scope.row.benefitStatus === 'finance_pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="openReferralPayment(scope.row)">登记付款</el-button><el-button v-if="scope.row.benefitStatus === 'fulfilled'" v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewPaymentProof('benefit', scope.row)">查看凭证</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane :label="`贷款结清（${loanSettlementCases.length}）`" name="settlement">
          <el-table v-loading="referralWorkLoading" :data="loanSettlementCases" size="small" border>
            <el-table-column label="申请人" min-width="145" show-overflow-tooltip>
              <template slot-scope="scope">
                <div class="referral-work-main">{{ scope.row.beneficiaryName || '车主' }}</div>
                <div class="referral-work-sub">{{ maskPhone(scope.row.beneficiaryPhone) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="结清贷款" min-width="225" show-overflow-tooltip>
              <template slot-scope="scope">
                <div class="referral-work-main">{{ vehicleName(scope.row.loanModelName, scope.row.loanVariantName) }}</div>
                <div class="referral-work-sub">{{ scope.row.financeInstitutionName || '贷款订单' }} · {{ scope.row.loanOrderNo || '-' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="有效推荐" width="125" align="center"><template slot-scope="scope"><span class="referral-work-progress">{{ scope.row.validReferralCount || 0 }} / {{ scope.row.targetReferralCount || 10 }}</span><div class="referral-work-sub">笔有效订单</div></template></el-table-column>
            <el-table-column label="申请时间" min-width="155"><template slot-scope="scope">{{ formatWorkDateTime(scope.row.submittedTime || scope.row.createTime) }}</template></el-table-column>
            <el-table-column label="结清金额" width="135" align="right"><template slot-scope="scope">{{ scope.row.actualPayoffCents != null ? money(scope.row.actualPayoffCents) : (scope.row.bankQuoteCents == null ? '-' : money(scope.row.bankQuoteCents)) }}</template></el-table-column>
            <el-table-column prop="quoteExpiryDate" label="报价有效期" width="120"><template slot-scope="scope">{{ formatWorkDate(scope.row.quoteExpiryDate) }}</template></el-table-column>
            <el-table-column label="办理状态" min-width="135"><template slot-scope="scope"><el-tag size="mini" :type="settlementStatusMeta(scope.row.settlementStatus).type">{{ settlementStatusMeta(scope.row.settlementStatus).label }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="245" fixed="right" align="center"><template slot-scope="scope"><template v-if="scope.row.settlementStatus === 'review_pending'"><el-button v-hasPermi="['dist:finance:audit']" type="text" size="mini" @click="reviewSettlementWork(scope.row, true)">通过</el-button><el-button v-hasPermi="['dist:finance:audit']" type="text" size="mini" class="danger-text" @click="reviewSettlementWork(scope.row, false)">驳回</el-button></template><el-button v-if="scope.row.settlementStatus === 'pending_quote'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="openSettlementQuote(scope.row)">录入报价</el-button><el-button v-if="scope.row.settlementStatus === 'quoted'" v-hasPermi="['dist:finance:audit']" type="text" size="mini" @click="openSettlementPayment(scope.row)">确认结清付款</el-button><el-button v-if="scope.row.settlementStatus === 'payment_confirmed'" v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewPaymentProof('settlement', scope.row)">查看凭证</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small" class="filter-form">
      <el-form-item label="订单号"><el-input v-model.trim="queryParams.orderNo" clearable placeholder="订单号" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="贷款机构"><el-input v-model.trim="queryParams.institutionName" clearable placeholder="贷款机构" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="办理状态">
        <el-select v-model="queryParams.status" clearable placeholder="全部" style="width: 150px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="付款方式">
        <el-radio-group v-model="queryParams.paymentType" size="small" @change="handleQuery">
          <el-radio-button label="loan">贷款</el-radio-button>
          <el-radio-button label="full">全款</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="caseList" border>
      <el-table-column label="订单号" prop="orderNo" width="170" show-overflow-tooltip />
      <el-table-column label="客户" prop="customerName" width="110" show-overflow-tooltip />
      <el-table-column label="付款方式" width="90" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.paymentType === 'loan' ? 'warning' : (scope.row.paymentType === 'free_car' ? 'info' : 'success')">{{ paymentTypeText(scope.row.paymentType) }}</el-tag></template></el-table-column>
      <el-table-column label="车型版本" prop="variantName" min-width="150" show-overflow-tooltip />
      <el-table-column label="保险公司 / 保险产品" min-width="190" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.insurerName || '-' }} / {{ scope.row.insuranceProductName || '-' }}</template></el-table-column>
      <el-table-column label="申请金额" width="130" align="right"><template slot-scope="scope">{{ money(scope.row.applicationAmountCents) }}</template></el-table-column>
      <el-table-column label="审批金额" width="130" align="right"><template slot-scope="scope">{{ scope.row.approvedAmountCents == null ? '-' : money(scope.row.approvedAmountCents) }}</template></el-table-column>
      <el-table-column label="实际放款" width="130" align="right"><template slot-scope="scope">{{ scope.row.fundedAmountCents == null ? '-' : money(scope.row.fundedAmountCents) }}</template></el-table-column>
      <el-table-column label="状态" width="140" align="center"><template slot-scope="scope"><el-tag size="small" :type="statusMeta(scope.row.status).type">{{ statusMeta(scope.row.status).label }}</el-tag></template></el-table-column>
      <el-table-column label="预计 / 实际放款日" min-width="160"><template slot-scope="scope">{{ scope.row.expectedFundingDate || '-' }} / {{ scope.row.actualFundingDate || '-' }}</template></el-table-column>
      <el-table-column label="操作" width="90" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" @click="openDetail(scope.row)">办理</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="editingPlan ? '完善贷款方案' : '建立金融档案'" :visible.sync="addOpen" width="760px" append-to-body>
      <el-alert v-if="editingPlan" title="已从购车申请带出可用数据，请按银行审批结果核对并补齐空项。" type="info" :closable="false" show-icon class="approval-plan-source-alert" />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="112px">
        <el-form-item label="贷款订单" prop="orderId">
          <el-select v-model="form.orderId" filterable :disabled="editingPlan" placeholder="选择尚未建档的贷款订单" style="width: 100%" @change="fillOrderDefaults">
            <el-option v-for="item in loanOrderOptions" :key="item.orderId" :label="orderOptionLabel(item)" :value="item.orderId" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="贷款机构" prop="institutionName"><el-input v-model.trim="form.institutionName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="金融产品" prop="productName"><el-input v-model.trim="form.productName" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="8"><el-form-item label="申请金额(元)"><el-input-number v-model="form.applicationAmountYuan" :precision="2" disabled style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="审批金额(元)" prop="approvedAmountYuan"><el-input-number v-model="form.approvedAmountYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="年利率(%)" prop="annualRate"><el-input-number v-model="form.annualRate" :min="0" :max="100" :precision="4" controls-position="right" style="width:100%" /></el-form-item></el-col></el-row>
        <el-form-item v-if="needsReductionReason" label="降额原因" prop="reductionReason"><el-input v-model.trim="form.reductionReason" maxlength="500" show-word-limit /></el-form-item>
        <el-row :gutter="16"><el-col :span="8"><el-form-item label="还款期数" prop="totalPeriods"><el-input-number v-model="form.totalPeriods" :min="12" :max="120" :step="12" :precision="0" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="月供(元)" prop="monthlyPaymentYuan"><el-input-number v-model="form.monthlyPaymentYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col></el-row>
        <el-form-item label="首期还款日" prop="firstRepaymentDate"><el-date-picker v-model="form.firstRepaymentDate" type="date" value-format="yyyy-MM-dd" placeholder="请选择银行首个应还日" style="width: 320px; max-width: 100%" /><div class="first-repayment-date-hint">以银行还款计划为准，不是放款日</div></el-form-item>
        <el-form-item label="资料类型"><el-input v-model.trim="form.materialType" maxlength="32" placeholder="如：身份证明、收入证明、征信授权书" /></el-form-item>
        <el-form-item label="按揭资料"><el-upload :show-file-list="false" :http-request="uploadMaterial" action="#"><el-button size="small" icon="el-icon-upload2">上传私有资料</el-button></el-upload><div v-if="form.uploadedMaterials.length" class="upload-list"><div v-for="item in form.uploadedMaterials" :key="item.objectKey"><i class="el-icon-document" /> {{ item.fileName }} <el-button type="text" size="mini" @click="removeUploadedMaterial(item)">移除</el-button></div></div></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" :loading="savingForm" @click="submitForm">{{ editingPlan ? '保存贷款方案' : '保存档案' }}</el-button><el-button @click="cancelAddForm">取消</el-button></div>
    </el-dialog>

    <el-drawer :visible.sync="detailOpen" size="760px" :with-header="false" append-to-body>
      <div v-if="detail" class="drawer-content">
        <div class="drawer-head"><div><div class="drawer-title">{{ detail.orderNo }}</div><div class="drawer-subtitle">{{ detail.customerName || '-' }} · {{ detail.variantName || '-' }}</div></div><div class="drawer-head-actions"><el-button v-if="canEditPlan(detail)" v-hasPermi="['dist:finance:add']" type="primary" plain size="mini" @click="openPlanEdit">完善贷款方案</el-button><el-tag :type="statusMeta(detail.status).type">{{ statusMeta(detail.status).label }}</el-tag></div></div>
        <el-descriptions :column="2" border size="small"><el-descriptions-item label="贷款机构">{{ detail.institutionName }}</el-descriptions-item><el-descriptions-item label="金融产品">{{ detail.productName }}</el-descriptions-item><el-descriptions-item label="申请金额">{{ money(detail.applicationAmountCents) }}</el-descriptions-item><el-descriptions-item label="审批金额">{{ detail.approvedAmountCents == null ? '-' : money(detail.approvedAmountCents) }}</el-descriptions-item><el-descriptions-item label="审批计划">{{ detail.monthlyPaymentCents == null || detail.totalPeriods == null ? '-' : `${money(detail.monthlyPaymentCents)} / ${detail.totalPeriods}期` }}</el-descriptions-item><el-descriptions-item label="审批首期还款日">{{ detail.firstRepaymentDate || '-' }}</el-descriptions-item><el-descriptions-item label="降额原因" :span="2">{{ detail.reductionReason || '-' }}</el-descriptions-item><el-descriptions-item label="预计 / 实际放款日">{{ detail.expectedFundingDate || '-' }} / {{ detail.actualFundingDate || '-' }}</el-descriptions-item><el-descriptions-item label="实际放款金额">{{ detail.fundedAmountCents == null ? '-' : money(detail.fundedAmountCents) }}</el-descriptions-item><el-descriptions-item label="实际还款计划">{{ detail.actualMonthlyPaymentCents == null ? '-' : `${money(detail.actualMonthlyPaymentCents)} / ${detail.actualTotalPeriods}期` }}</el-descriptions-item><el-descriptions-item label="实际首期还款日">{{ detail.actualFirstRepaymentDate || '-' }}</el-descriptions-item></el-descriptions>

        <section v-if="detail.application">
          <div class="section-title">贷款申请信息</div>
          <el-descriptions :column="2" border size="small"><el-descriptions-item label="本人姓名">{{ detail.application.applicantName }}</el-descriptions-item><el-descriptions-item label="联系电话">{{ detail.application.applicantPhone }}</el-descriptions-item><el-descriptions-item label="身份证号码">{{ detail.application.applicantIdCardNo }}</el-descriptions-item><el-descriptions-item label="婚姻状态">{{ detail.application.maritalStatus === 'married' ? '已婚' : '未婚' }}</el-descriptions-item><el-descriptions-item label="工作单位">{{ detail.application.employerName }}</el-descriptions-item><el-descriptions-item label="职位">{{ detail.application.jobTitle }}</el-descriptions-item><el-descriptions-item label="单位地址" :span="2">{{ detail.application.employerAddress }}</el-descriptions-item><el-descriptions-item label="单位电话">{{ detail.application.employerPhone }}</el-descriptions-item><el-descriptions-item label="住宅地址">{{ detail.application.residentialAddress }}</el-descriptions-item><el-descriptions-item v-if="detail.application.maritalStatus === 'married'" label="配偶">{{ detail.application.spouseName }} / {{ detail.application.spousePhone }}</el-descriptions-item><el-descriptions-item label="紧急联系人">{{ detail.application.emergencyContactName }}（{{ detail.application.emergencyContactRelation }}）/ {{ detail.application.emergencyContactPhone }}</el-descriptions-item><el-descriptions-item label="其他信息" :span="2">{{ detail.application.otherInfo || '-' }}</el-descriptions-item></el-descriptions>
        </section>

        <section v-if="detail.paymentType === 'loan'">
          <div class="section-title">办理流转</div>
          <div v-if="approvalPlanMissingFields(detail).length" class="approval-plan-warning" role="alert">
            <i class="el-icon-warning" aria-hidden="true" />
            <div class="approval-plan-warning__content">
              <strong>贷款方案尚未完整</strong>
              <span>缺少：{{ approvalPlanMissingFields(detail).join('、') }}。补齐后才能提交审批。</span>
            </div>
            <el-button v-if="$auth.hasPermi('dist:finance:add') && canEditPlan(detail)" type="warning" plain size="mini" icon="el-icon-edit" @click="openPlanEdit">立即完善</el-button>
            <span v-else class="approval-plan-warning__permission">请联系有金融档案维护权限的人员补录</span>
          </div>
          <el-alert
            v-if="detail.status === 'funding_in_progress' && !detail.finalPaymentPaidTime"
            class="funding-payment-pending"
            type="info"
            :closable="false"
            show-icon
            title="等待车主支付首付差额后再登记银行放款"
            description="车主完成尾款或首付差额支付后，再登记实际放款和还款计划。"
          />
          <el-form ref="transitionFormRef" :model="transitionForm" :rules="transitionRules" inline size="small" class="transition-form">
            <el-form-item label="下一状态" prop="targetStatus">
              <el-select v-model="transitionForm.targetStatus" placeholder="请选择" style="width:180px" @change="handleTransitionStatusChange">
                <el-option
                  v-for="item in nextStatuses(detail.status)"
                  :key="item.value"
                  :label="item.value === 'funded' && !detail.finalPaymentPaidTime ? '已放款（等待车主支付首付差额）' : item.label"
                  :value="item.value"
                  :disabled="item.value === 'funded' && !detail.finalPaymentPaidTime"
                />
              </el-select>
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funding_in_progress'" label="预计放款日" prop="expectedFundingDate">
              <el-date-picker v-model="transitionForm.expectedFundingDate" type="date" value-format="yyyy-MM-dd" placeholder="请选择" style="width:160px" />
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际放款金额" prop="fundedAmountYuan">
              <el-input-number v-model="transitionForm.fundedAmountYuan" :min="Number(detail.approvedAmountCents || 0) / 100" :max="Number(detail.approvedAmountCents || 0) / 100" :precision="2" controls-position="right" style="width:160px" />
              <div class="funded-amount-hint">首付已按审批方案支付，实际放款本金必须与审批金额一致</div>
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际放款日" prop="actualFundingDate"><el-date-picker v-model="transitionForm.actualFundingDate" type="date" value-format="yyyy-MM-dd" :picker-options="actualFundingDatePickerOptions" style="width:160px" /></el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际月供(元)" prop="actualMonthlyPaymentYuan"><el-input-number v-model="transitionForm.actualMonthlyPaymentYuan" :min="0.01" :precision="2" controls-position="right" style="width:160px" /></el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际期数" prop="actualTotalPeriods"><el-input-number v-model="transitionForm.actualTotalPeriods" :min="12" :max="120" :step="12" :precision="0" controls-position="right" style="width:140px" /></el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际首期还款日" prop="actualFirstRepaymentDate"><el-date-picker v-model="transitionForm.actualFirstRepaymentDate" type="date" value-format="yyyy-MM-dd" style="width:160px" /></el-form-item>
            <el-form-item label="处理说明" prop="remark">
              <el-input v-model.trim="transitionForm.remark" placeholder="处理说明或驳回原因" maxlength="500" show-word-limit style="width:260px" />
            </el-form-item>
            <el-form-item>
              <el-button v-hasPermi="['dist:finance:audit']" type="primary" :loading="transitionSubmitting" @click="submitTransition">提交</el-button>
            </el-form-item>
          </el-form>
        </section>

        <section>
          <div class="section-title">资料核验</div>
          <el-table :data="materialRows" size="small" border class="finance-material-table" :row-class-name="materialRowClass">
            <el-table-column type="index" label="序号" width="56" align="center" />
            <el-table-column label="资料类型" min-width="150">
              <template slot-scope="scope">{{ materialDisplayName(scope.row) }}</template>
            </el-table-column>
            <el-table-column prop="materialName" label="自定义名称" min-width="140" show-overflow-tooltip>
              <template slot-scope="scope">{{ scope.row.materialName || '-' }}</template>
            </el-table-column>
            <el-table-column prop="fileName" label="文件名称" min-width="220" show-overflow-tooltip />
            <el-table-column label="版本" width="90" align="center">
              <template slot-scope="scope"><el-tag size="mini" :type="scope.row.isCurrent === false ? 'info' : 'primary'">{{ scope.row.isCurrent === false ? '历史' : '当前' }}</el-tag></template>
            </el-table-column>
            <el-table-column label="替代关系" width="130" align="center">
              <template slot-scope="scope"><span class="finance-material-relation">{{ scope.row.materialRelationText }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="90" align="center">
              <template slot-scope="scope"><el-tag size="mini" :type="materialType(scope.row.reviewStatus)">{{ materialStatus(scope.row.reviewStatus) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="230" align="center">
              <template slot-scope="scope">
                <div class="finance-material-actions">
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewMaterial(scope.row)">查看</el-button>
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-download" @click="downloadMaterial(scope.row)">下载</el-button>
                  <el-button v-if="scope.row.isCurrent !== false && scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-check" @click="reviewMaterial(scope.row, 'approved')">通过</el-button>
                  <el-button v-if="scope.row.isCurrent !== false && scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-close" @click="reviewMaterial(scope.row, 'rejected')">驳回</el-button>
                  <el-upload v-if="scope.row.isCurrent !== false && scope.row.reviewStatus === 'rejected'" v-hasPermi="['dist:finance:edit']" action="#" :show-file-list="false" :http-request="option => supplementMaterial(scope.row, option)" class="finance-material-supplement">
                    <el-button type="text" size="mini" icon="el-icon-upload2" :loading="supplementingMaterialId === scope.row.id">补传</el-button>
                  </el-upload>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </section>

        <section v-if="detail.paymentType === 'loan'"><div class="section-title">月供台账</div><el-alert v-if="!(detail.repaymentRecords || []).length" title="尚未生成还款台账，请先完善贷款方案并填写首期还款日" type="warning" :closable="false" show-icon class="repayment-plan-alert" /><el-table :data="detail.repaymentRecords || []" size="small" max-height="260" border><el-table-column prop="periodNo" label="期次" width="60" /><el-table-column prop="dueDate" label="应还日" width="105" /><el-table-column label="应还金额" width="110" align="right"><template slot-scope="scope">{{ money(scope.row.dueAmountCents) }}</template></el-table-column><el-table-column label="实付金额" width="110" align="right"><template slot-scope="scope">{{ money(scope.row.actualPaidCents) }}</template></el-table-column><el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.status === 'paid' ? 'success' : 'warning'">{{ scope.row.status === 'paid' ? '已还' : '待还' }}</el-tag></template></el-table-column><el-table-column label="操作" width="90"><template slot-scope="scope"><el-button v-if="scope.row.status !== 'paid'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="registerRepayment(scope.row)">登记还款</el-button></template></el-table-column></el-table></section>

        <section><div class="section-title">审批与放款记录</div><el-timeline><el-timeline-item v-for="item in detail.approvalRecords || []" :key="item.id" :timestamp="item.createTime">{{ statusMeta(item.fromStatus).label }} → {{ statusMeta(item.toStatus).label }}<span v-if="item.actionRemark">：{{ item.actionRemark }}</span><span class="operator">{{ item.operatorName }}</span></el-timeline-item></el-timeline></section>
      </div>
    </el-drawer>
    <el-dialog :title="materialPreview.fileName || '资料预览'" :visible.sync="materialPreview.visible" width="900px" append-to-body @closed="resetMaterialPreview">
      <div class="material-preview">
        <el-image v-if="materialPreview.type === 'image'" :src="materialPreview.url" fit="contain" class="material-preview__image" />
        <iframe v-else-if="materialPreview.type === 'pdf'" :src="materialPreview.url" class="material-preview__pdf" frameborder="0" />
      </div>
    </el-dialog>

    <el-dialog title="登记银行还款到账" :visible.sync="normalRepaymentOpen" width="520px" append-to-body>
      <el-form :model="normalRepaymentForm" label-width="140px" size="small">
        <el-form-item label="期次"><strong>第 {{ normalRepaymentForm.periodNo }} 期</strong></el-form-item>
        <el-form-item label="银行实付金额"><el-input-number v-model="normalRepaymentForm.actualPaidYuan" :min="0.01" :max="normalRepaymentForm.dueAmountCents == null ? undefined : normalRepaymentForm.dueAmountCents / 100" :precision="2" controls-position="right" style="width:100%" /></el-form-item>
        <el-form-item label="还款后剩余待还金额"><strong>{{ normalRepaymentForm.remainingRepaymentAmountCents == null ? '-' : money(normalRepaymentForm.remainingRepaymentAmountCents) }}</strong></el-form-item>
        <el-form-item label="到账时间"><el-date-picker v-model="normalRepaymentForm.paidTime" type="datetime" value-format="yyyy-MM-dd'T'HH:mm:ss" style="width:100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="normalRepaymentForm.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitNormalRepayment">确认银行已到账</el-button><el-button @click="normalRepaymentOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog title="登记公司代还月供" :visible.sync="referralPaymentOpen" width="560px" append-to-body>
      <el-form :model="referralPaymentForm" label-width="126px" size="small">
        <el-form-item label="代还金额"><strong>{{ money(referralPaymentForm.amountCents) }}</strong></el-form-item>
        <el-form-item label="银行付款凭证" required>
          <el-upload action="#" :show-file-list="false" :http-request="option => uploadReferralProof(option, 'payment')"><el-button icon="el-icon-upload2">上传私有凭证</el-button></el-upload>
          <div v-if="referralPaymentForm.paymentProofObjectKey" class="proof-key">凭证已上传</div>
        </el-form-item>
        <el-form-item label="付款时间"><el-date-picker v-model="referralPaymentForm.paidTime" type="datetime" value-format="yyyy-MM-dd'T'HH:mm:ss" style="width:100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="referralPaymentForm.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitReferralPayment">确认银行付款已完成</el-button><el-button @click="referralPaymentOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog :title="settlementDialogMode === 'quote' ? '录入银行结清报价' : '确认贷款结清付款'" :visible.sync="settlementOpen" width="560px" append-to-body>
      <el-form :model="settlementForm" label-width="126px" size="small">
        <template v-if="settlementDialogMode === 'quote'">
          <el-form-item label="银行结清报价" required><el-input-number v-model="settlementForm.bankQuoteYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item>
          <el-form-item label="报价有效期" required><el-date-picker v-model="settlementForm.quoteExpiryDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item>
        </template>
        <template v-else>
          <el-form-item label="实际结清金额" required><el-input-number v-model="settlementForm.actualPayoffYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item>
          <el-form-item label="银行结清凭证" required><el-upload action="#" :show-file-list="false" :http-request="option => uploadReferralProof(option, 'settlement')"><el-button icon="el-icon-upload2">上传私有凭证</el-button></el-upload><div v-if="settlementForm.paymentProofObjectKey" class="proof-key">凭证已上传</div></el-form-item>
          <el-form-item label="付款时间"><el-date-picker v-model="settlementForm.paidTime" type="datetime" value-format="yyyy-MM-dd'T'HH:mm:ss" style="width:100%" /></el-form-item>
        </template>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitSettlement">确认提交</el-button><el-button @click="settlementOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog title="车主银行还款指引配置" :visible.sync="contactOpen" width="520px" append-to-body>
      <el-alert title="联系人和电话将展示在车主 APP 的贷款还款页面，请填写金融部工作联系方式。" type="info" :closable="false" show-icon class="contact-alert" />
      <el-form ref="contactFormRef" :model="contactForm" :rules="contactRules" label-width="116px" size="small">
        <el-form-item label="金融部联系人" prop="contactName"><el-input v-model.trim="contactForm.contactName" maxlength="50" show-word-limit /></el-form-item>
        <el-form-item label="金融部联系电话" prop="contactPhone"><el-input v-model.trim="contactForm.contactPhone" maxlength="32" placeholder="手机号、座机或工作热线" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitContactConfig">保存配置</el-button><el-button @click="contactOpen = false">取消</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { confirmLoanSettlementPayment, confirmReferralPayment, getFinanceCase, getFinanceCaseOverview, getFinanceContactConfig, getFinanceMaterialDownloadPresign, getFinanceMaterialPresign, getLoanSettlementProof, getReferralPaymentProof, listFinanceCases, listFinanceLoanOrderOptions, listLoanSettlementCases, listReferralPaymentWorks, previewFinanceRemainingRepaymentAmount, registerFinanceRepayment, reviewFinanceMaterial, reviewLoanSettlement, reviewReferralPayment, saveFinanceCase, saveLoanSettlementQuote, supplementFinanceMaterial, transitionFinanceCase, updateFinanceContactConfig, uploadFinanceMaterial } from '@/api/dist/financeCase'
import { requiredSelect, requiredString, conditionalRequiredRule, lengthRule, amountRule, futureDateRule } from '@/utils/dist-form-rules'
import { applyOrderPlanDefaults, approvalPlanMissingFields, requiresApprovalPlanCompletion } from './approvalPlan'

const STATUSES = [
  ['draft', '待建档', 'info'], ['material_review', '资料核验', 'warning'], ['approval_in_progress', '审批中', 'warning'], ['approved', '审批通过', 'success'], ['rejected', '审批驳回', 'danger'], ['funding_in_progress', '放款处理中', 'warning'], ['funded', '已放款', 'success'], ['repaying', '还款中', 'primary'], ['settled', '已结清', 'success']
]

const MATERIAL_TYPE_LABELS = {
  credit_report: '个人征信报告',
  id_card_front: '身份证正面',
  id_card_back: '身份证反面',
  driver_license_front: '驾驶证正面',
  driver_license_back: '驾驶证反面',
  bank_card: '本人银行卡',
  bank_statement: '银行卡流水',
  property_certificate: '房产证/不动产权证',
  social_security_certificate: '社保缴纳凭证',
  other: '其他证明'
}

export default {
  name: 'DistFinanceCase',
  data() {
    return {
      loading: false,
      contactOpen: false,
      financeContact: { configured: false, contactName: '', contactPhone: '' },
      contactForm: { contactName: '', contactPhone: '' },
      addOpen: false,
      editingPlan: false,
      savingForm: false,
      transitionSubmitting: false,
      supplementingMaterialId: undefined,
      detailOpen: false,
      detail: null,
      materialPreview: { visible: false, url: '', fileName: '', type: '' },
      referralFinanceTab: 'payment',
      referralWorkView: 'pending',
      referralWorkLoading: false,
      referralPaymentWorks: [],
      loanSettlementCases: [],
      normalRepaymentOpen: false,
      normalRepaymentForm: { repaymentRecordId: undefined, periodNo: undefined, dueAmountCents: undefined, actualPaidYuan: undefined, remainingRepaymentAmountCents: undefined, paidTime: '', remark: '金融部登记银行还款' },
      referralPaymentOpen: false,
      referralPaymentForm: { benefitId: undefined, loanOrderId: undefined, amountCents: 0, paymentProofObjectKey: '', paidTime: '', remark: '' },
      settlementOpen: false,
      settlementDialogMode: 'quote',
      settlementForm: { settlementCaseId: undefined, loanOrderId: undefined, bankQuoteYuan: undefined, quoteExpiryDate: '', actualPayoffYuan: undefined, paymentProofObjectKey: '', paidTime: '' },
      overview: {},
      caseList: [],
      total: 0,
      loanOrderOptions: [],
      queryParams: { pageNum: 1, pageSize: 10, orderNo: this.$route.query.orderNo || undefined, institutionName: undefined, status: undefined, paymentType: 'loan' },
      form: this.emptyForm(),
      transitionForm: this.emptyTransition(),
      actualFundingDatePickerOptions: {
        disabledDate: time => time.getTime() > Date.now()
      },
      statusOptions: STATUSES.map(item => ({ value: item[0], label: item[1] })),
      // 主表单校验：建档必填字段
      // - orderId/institutionName/productName：必填 + 长度上限
      // - approvedAmountYuan/monthlyPaymentYuan：金额校验（≥0）
      // - annualRate：年利率，金额校验（允许 0，常见 0 利率金融方案）
      // - totalPeriods：整数 ≥1
      // - firstRepaymentDate：必选日期
      rules: {
        orderId: requiredSelect('贷款订单'),
        institutionName: [...requiredString('贷款机构', 64)],
        productName: [...requiredString('金融产品', 64)],
        approvedAmountYuan: amountRule('审批金额', { min: 0.01, allowZero: false }),
        annualRate: amountRule('年利率', { min: 0, allowZero: true }),
        totalPeriods: [
          { required: true, message: '请输入还款期数', trigger: 'change' },
          {
            validator: (rule, value, callback) => {
              if (value === undefined || value === null || value === '') return callback()
              const num = Number(value)
              if (!Number.isInteger(num) || num < 1) {
                return callback(new Error('还款期数必须为 ≥1 的整数'))
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        monthlyPaymentYuan: amountRule('月供', { min: 0, allowZero: true }),
        firstRepaymentDate: [{ required: true, message: '请选择首期还款日', trigger: 'change' }]
      },
      contactRules: {
        contactName: requiredString('金融部联系人', 50),
        contactPhone: [
          ...requiredString('金融部联系电话', 32),
          { pattern: /^[0-9+()\- ]{6,32}$/, message: '请输入有效的手机号、座机或工作热线', trigger: 'blur' }
        ]
      },
      // 办理流转表单校验：
      // - targetStatus：必选（决定后续字段是否必填）
      // - expectedFundingDate：仅当 targetStatus === 'funding_in_progress' 时必填，且必须晚于当前
      // - fundedAmountYuan：仅当 targetStatus === 'funded' 时必填，金额 > 0
      // - firstRepaymentDate：历史档案原值为空且确认已放款时必填，必须填写银行首个应还日
      // - remark：条件必填（驳回时必填，参考 transitionFinanceCase 后端语义），最长 500
      transitionRules: {
        targetStatus: requiredSelect('下一状态'),
        expectedFundingDate: [
          ...conditionalRequiredRule('预计放款日', () => this.transitionForm.targetStatus === 'funding_in_progress'),
          {
            validator: (rule, value, callback) => {
              if (!value) return callback()
              if (new Date(value).getTime() <= Date.now()) {
                return callback(new Error('预计放款日必须晚于当前日期'))
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        fundedAmountYuan: [
          ...conditionalRequiredRule('实际放款金额', () => this.transitionForm.targetStatus === 'funded'),
          ...amountRule('实际放款金额', { required: false, min: 0.01, allowZero: false })
        ],
        actualFundingDate: [
          ...conditionalRequiredRule('实际放款日', () => this.transitionForm.targetStatus === 'funded'),
          { validator: (rule, value, callback) => value && new Date(`${value}T00:00:00`).getTime() > Date.now() ? callback(new Error('实际放款日不能晚于当前日期')) : callback(), trigger: 'change' }
        ],
        actualMonthlyPaymentYuan: [
          ...conditionalRequiredRule('实际月供', () => this.isActualFundingReduced()),
          ...amountRule('实际月供', { required: false, min: 0.01, allowZero: false })
        ],
        actualTotalPeriods: [
          ...conditionalRequiredRule('实际期数', () => this.isActualFundingReduced()),
          { validator: (rule, value, callback) => value != null && (!Number.isInteger(Number(value)) || Number(value) < 12 || Number(value) > 120 || Number(value) % 12 !== 0) ? callback(new Error('实际期数必须为12的整数倍且不超过120期')) : callback(), trigger: 'change' }
        ],
        actualFirstRepaymentDate: conditionalRequiredRule('实际首期还款日', () => this.isActualFundingReduced()),
        remark: [
          ...conditionalRequiredRule('处理说明', () => this.transitionForm.targetStatus === 'rejected'
            || this.isActualFundingReduced()),
          ...lengthRule('处理说明', 500)
        ]
      }
    }
  },
  computed: {
    needsReductionReason() {
      return Number(this.form.applicationAmountYuan || 0) > 0
        && Number(this.form.approvedAmountYuan || 0) < Number(this.form.applicationAmountYuan || 0)
    },
    materialRows() {
      return this.buildMaterialVersionRows(this.detail && this.detail.materials)
    },
    workbenchCards() {
      return [
        { key: 'all', label: '我的金融案件', value: this.overview.totalCaseCount || 0, level: 'normal' },
        { key: 'material_review', label: '待资料核验', value: this.overview.materialReviewCount || 0, level: 'warning' },
        { key: 'approval_in_progress', label: '待审批', value: this.overview.approvalPendingCount || 0, level: 'warning' },
        { key: 'funding_in_progress', label: '待放款', value: this.overview.fundingPendingCount || 0, level: 'warning' },
        { key: 'risk', label: '风险案件', value: this.overview.riskCaseCount || 0, level: 'danger' },
        { key: 'overdue', label: '逾期月供', value: this.overview.overdueRepaymentCaseCount || 0, level: 'danger' }
      ]
    }
  },
  created() { this.getList(); this.getOverview(); this.loadFinanceContact(); this.loadReferralFinanceWork() },
  activated() { this.syncOrderNoFromRoute() },
  watch: {
    form: {
      deep: true,
      handler(value) {
        if (this.addOpen && value && value.orderId) this.saveFormDraft(value.orderId, value)
      }
    },
    '$route.query.orderNo'() {
      this.syncOrderNoFromRoute()
    }
  },
  methods: {
    emptyForm() { return { orderId: undefined, institutionName: '', productName: '', applicationAmountYuan: undefined, approvedAmountYuan: undefined, reductionReason: '', annualRate: 0, totalPeriods: 36, monthlyPaymentYuan: undefined, firstRepaymentDate: '', materialType: '', uploadedMaterials: [], remark: '' } },
    emptyTransition() { return { targetStatus: '', expectedFundingDate: '', fundedAmountYuan: undefined, actualFundingDate: '', actualMonthlyPaymentYuan: undefined, actualTotalPeriods: undefined, actualFirstRepaymentDate: '', remark: '' } },
    formDraftKey(orderId, editing) { return `dist-finance-case:draft:${editing ? 'edit' : 'create'}:${orderId}` },
    readFormDraft(orderId, editing) {
      if (!orderId) return null
      try {
        const raw = window.localStorage.getItem(this.formDraftKey(orderId, editing))
        return raw ? JSON.parse(raw) : null
      } catch (e) { return null }
    },
    saveFormDraft(orderId, form) {
      try {
        window.localStorage.setItem(this.formDraftKey(orderId, this.editingPlan), JSON.stringify(form))
        window.localStorage.setItem(`dist-finance-case:last-${this.editingPlan ? 'edit' : 'create'}-order`, String(orderId))
      } catch (e) {}
    },
    lastFormDraftOrder(editing) {
      try {
        return window.localStorage.getItem(`dist-finance-case:last-${editing ? 'edit' : 'create'}-order`)
      } catch (e) { return null }
    },
    removeFormDraft(orderId, editing) {
      try {
        window.localStorage.removeItem(this.formDraftKey(orderId, editing))
        const lastKey = `dist-finance-case:last-${editing ? 'edit' : 'create'}-order`
        if (window.localStorage.getItem(lastKey) === String(orderId)) window.localStorage.removeItem(lastKey)
      } catch (e) {}
    },
    cancelAddForm() {
      this.addOpen = false
      this.$modal.msgInfo('未提交的档案已保存为草稿')
    },
    loadFinanceContact() {
      getFinanceContactConfig().then(res => {
        this.financeContact = { configured: false, contactName: '', contactPhone: '', ...(res.data || {}) }
      })
    },
    openContactConfig() {
      this.contactForm = {
        contactName: this.financeContact.contactName || '',
        contactPhone: this.financeContact.contactPhone || ''
      }
      this.contactOpen = true
      this.$nextTick(() => this.$refs.contactFormRef && this.$refs.contactFormRef.clearValidate())
    },
    submitContactConfig() {
      this.$refs.contactFormRef.validate(valid => {
        if (!valid) return
        updateFinanceContactConfig(this.contactForm).then(() => {
          this.$modal.msgSuccess('车主还款联系人已更新')
          this.contactOpen = false
          this.loadFinanceContact()
        })
      })
    },
    loadReferralFinanceWork() {
      this.referralWorkLoading = true
      const completed = this.referralWorkView === 'completed'
      Promise.all([
        listReferralPaymentWorks({ status: completed ? 'fulfilled' : 'active' }),
        listLoanSettlementCases({ status: completed ? 'payment_confirmed' : 'active' })
      ]).then(([paymentRes, settlementRes]) => {
        this.referralPaymentWorks = paymentRes.data || []
        this.loanSettlementCases = settlementRes.data || []
      }).finally(() => { this.referralWorkLoading = false })
    },
    viewPaymentProof(type, row) {
      const previewWindow = window.open('about:blank', '_blank')
      if (!previewWindow) {
        this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试')
        return
      }
      previewWindow.opener = null
      const request = type === 'benefit'
        ? getReferralPaymentProof(row.id)
        : getLoanSettlementProof(row.id)
      request.then(res => {
        if (!res.data) throw new Error('未获取到付款凭证地址')
        previewWindow.location.replace(res.data)
      }).catch(error => {
        previewWindow.close()
        this.$modal.msgError(error.message || '付款凭证暂不可用')
      })
    },
    benefitStatusMeta(status) {
      return ({
        pending_delivery: { label: '待客户履约', type: 'info' },
        review_pending: { label: '待金融部审核', type: 'warning' },
        finance_pending: { label: '待金融部付款', type: 'warning' },
        merged_settlement: { label: '已并入结清', type: 'primary' },
        fulfilled: { label: '公司已代还', type: 'success' },
        reversed: { label: '已撤销', type: 'info' },
        debt: { label: '追偿中', type: 'danger' }
      })[status] || { label: status || '-', type: 'info' }
    },
    settlementStatusMeta(status) {
      return ({
        review_pending: { label: '待金融部审核', type: 'warning' },
        rejected: { label: '审核已驳回', type: 'danger' },
        pending_quote: { label: '待银行报价', type: 'warning' },
        quoted: { label: '待结清付款', type: 'primary' },
        payment_confirmed: { label: '已结清', type: 'success' },
        cancelled: { label: '已撤销', type: 'info' },
        recovery: { label: '追偿中', type: 'danger' }
      })[status] || { label: status || '-', type: 'info' }
    },
    openReferralPayment(row) {
      this.referralPaymentForm = { benefitId: row.id, loanOrderId: row.loanOrderId, amountCents: row.amountCents || 0, paymentProofObjectKey: '', paidTime: '', remark: '公司代还月供' }
      this.referralPaymentOpen = true
    },
    openSettlementQuote(row) {
      this.settlementDialogMode = 'quote'
      this.settlementForm = { settlementCaseId: row.id, loanOrderId: row.loanOrderId, bankQuoteYuan: row.bankQuoteCents == null ? undefined : Number(row.bankQuoteCents) / 100, quoteExpiryDate: row.quoteExpiryDate || '', actualPayoffYuan: undefined, paymentProofObjectKey: '', paidTime: '' }
      this.settlementOpen = true
    },
    openSettlementPayment(row) {
      this.settlementDialogMode = 'payment'
      this.settlementForm = { settlementCaseId: row.id, loanOrderId: row.loanOrderId, bankQuoteYuan: undefined, quoteExpiryDate: '', actualPayoffYuan: row.bankQuoteCents == null ? undefined : Number(row.bankQuoteCents) / 100, paymentProofObjectKey: '', paidTime: '' }
      this.settlementOpen = true
    },
    uploadReferralProof(option, type) {
      const form = type === 'payment' ? this.referralPaymentForm : this.settlementForm
      if (!form.loanOrderId) { const error = new Error('贷款订单不存在'); this.$modal.msgError(error.message); option.onError(error); return }
      uploadFinanceMaterial(form.loanOrderId, option.file).then(res => {
        const data = res.data || {}
        if (!data.objectKey) throw new Error('未获取到付款凭证标识')
        form.paymentProofObjectKey = data.objectKey
        option.onSuccess(data)
        this.$modal.msgSuccess('付款凭证已上传')
      }).catch(error => option.onError(error))
    },
    submitReferralPayment() {
      const form = this.referralPaymentForm
      if (!form.paymentProofObjectKey) { this.$modal.msgError('请先上传银行付款凭证'); return }
      this.$modal.confirm('确认公司款项已经实际支付到贷款银行或约定还款账户？确认后将推进该期还款状态。').then(() => confirmReferralPayment({
        benefitId: form.benefitId,
        paymentProofObjectKey: form.paymentProofObjectKey,
        paidTime: form.paidTime || undefined,
        remark: form.remark
      })).then(() => {
        this.$modal.msgSuccess('公司代还已登记')
        this.referralPaymentOpen = false
        this.loadReferralFinanceWork()
        this.getList()
      }).catch(() => {})
    },
    submitSettlement() {
      const form = this.settlementForm
      if (this.settlementDialogMode === 'quote') {
        if (!(Number(form.bankQuoteYuan) > 0) || !form.quoteExpiryDate) { this.$modal.msgError('请填写有效的银行结清报价和有效期'); return }
        saveLoanSettlementQuote({ settlementCaseId: form.settlementCaseId, bankQuoteCents: Math.round(Number(form.bankQuoteYuan) * 100), quoteExpiryDate: form.quoteExpiryDate }).then(() => {
          this.$modal.msgSuccess('银行结清报价已保存')
          this.settlementOpen = false
          this.loadReferralFinanceWork()
        })
        return
      }
      if (!(Number(form.actualPayoffYuan) > 0)) { this.$modal.msgError('请填写实际结清金额'); return }
      if (!form.paymentProofObjectKey) { this.$modal.msgError('请先上传银行结清凭证'); return }
      this.$modal.confirm('确认结清款已实际支付？确认后将把剩余本金清零并关闭全部未还期次，此操作必须以银行凭证为准。').then(() => confirmLoanSettlementPayment({
        settlementCaseId: form.settlementCaseId,
        actualPayoffCents: Math.round(Number(form.actualPayoffYuan) * 100),
        paymentProofObjectKey: form.paymentProofObjectKey,
        paidTime: form.paidTime || undefined
      })).then(() => {
        this.$modal.msgSuccess('贷款结清已登记')
        this.settlementOpen = false
        this.loadReferralFinanceWork()
        this.getList()
      }).catch(() => {})
    },
    getList() { this.loading = true; listFinanceCases(this.queryParams).then(res => { const page = res.data || {}; this.caseList = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    getOverview() { getFinanceCaseOverview().then(res => { this.overview = res.data || {} }) },
    syncOrderNoFromRoute() {
      const orderNo = this.$route.query.orderNo || undefined
      if (this.queryParams.orderNo === orderNo) return
      this.queryParams.orderNo = orderNo
      this.queryParams.pageNum = 1
      this.getList()
    },
    applyWorkbenchFilter(item) {
      if (item.key === 'all') this.queryParams.status = undefined
      else if (item.key === 'risk' || item.key === 'overdue') {
        this.$modal.msgInfo(item.key === 'risk' ? '风险案件包含资料驳回、审批驳回和逾期月供，请在案件详情中核查处理记录。' : '逾期月供已纳入风险案件，请在案件详情的月供台账中登记银行回单。')
        return
      } else this.queryParams.status = item.key
      this.handleQuery()
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.resetForm('queryForm'); this.queryParams = { pageNum: 1, pageSize: 10, orderNo: undefined, institutionName: undefined, status: undefined, paymentType: 'loan' }; this.getList() },
    handleAdd() {
      this.editingPlan = false
      this.form = this.emptyForm()
      listFinanceLoanOrderOptions().then(res => {
        this.loanOrderOptions = res.data || []
        const lastOrderId = this.lastFormDraftOrder(false)
        const draft = lastOrderId && this.loanOrderOptions.some(item => String(item.orderId) === lastOrderId)
          ? this.readFormDraft(lastOrderId, false)
          : null
        if (draft) this.form = { ...this.emptyForm(), ...draft, uploadedMaterials: draft.uploadedMaterials || [] }
        this.addOpen = true
        this.$nextTick(() => this.$refs.formRef && this.$refs.formRef.clearValidate())
      })
    },
    reviewReferralWork(row, approved) {
      this.submitReferralReview(row.id, approved, reviewReferralPayment, '月供抵扣')
    },
    reviewSettlementWork(row, approved) {
      this.submitReferralReview(row.id, approved, reviewLoanSettlement, '整车贷款结清')
    },
    submitReferralReview(id, approved, request, label) {
      const submit = rejectReason => request(id, { approved, rejectReason })
      if (approved) {
        this.$modal.confirm(`确认通过该${label}申请？通过后将进入金融办理队列。`).then(() => submit(undefined)).then(() => {
          this.$modal.msgSuccess('审核已通过')
          this.loadReferralFinanceWork()
        }).catch(() => {})
        return
      }
      this.$prompt(`请输入${label}申请的驳回原因`, '驳回申请', {
        confirmButtonText: '确认驳回', cancelButtonText: '取消', inputType: 'textarea',
        inputValidator: value => Boolean(value && value.trim()) || '驳回原因不能为空'
      }).then(({ value }) => submit(value.trim())).then(() => {
        this.$modal.msgSuccess('申请已驳回，车主可重新提交')
        this.loadReferralFinanceWork()
      }).catch(() => {})
    },
    fillOrderDefaults(orderId) {
      const draft = this.readFormDraft(orderId, this.editingPlan)
      if (draft) {
        this.form = { ...this.emptyForm(), ...draft, uploadedMaterials: draft.uploadedMaterials || [] }
        return
      }
      const order = this.loanOrderOptions.find(item => item.orderId === orderId)
      if (order) {
        this.form.applicationAmountYuan = Number((Number(order.loanAmountCents || 0) / 100).toFixed(2))
        this.form.approvedAmountYuan = Number((Number(order.loanAmountCents || 0) / 100).toFixed(2))
        this.form.monthlyPaymentYuan = Number((Number(order.monthlyPaymentCents || 0) / 100).toFixed(2))
      }
    },
    paymentTypeText(value) { return ({ loan: '贷款', LOAN: '贷款', full: '全款', FULL: '全款', free_car: '免费车', FREE_CAR: '免费车' })[value] || value || '-' },
    vehicleName(modelName, variantName) {
      return [modelName, variantName].filter(item => item && String(item).trim()).join(' · ') || '贷款车辆'
    },
    maskPhone(value) {
      const phone = String(value || '').trim()
      if (!phone) return '手机号未留存'
      if (phone.length < 7) return phone
      return `${phone.slice(0, 3)}****${phone.slice(-4)}`
    },
    formatWorkDate(value) {
      if (!value) return '-'
      if (Array.isArray(value)) {
        const [year, month, day] = value
        return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
      }
      return String(value).replace('T', ' ').slice(0, 10)
    },
    formatWorkDateTime(value) {
      if (!value) return '-'
      if (Array.isArray(value)) {
        const [year, month, day, hour = 0, minute = 0] = value
        return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')} ${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`
      }
      return String(value).replace('T', ' ').slice(0, 16)
    },
    canEditPlan(detail) { return !!detail && detail.paymentType === 'loan' && ['draft', 'material_review', 'rejected', 'approval_in_progress'].includes(detail.status) },
    approvalPlanMissingFields,
    guideToCompleteApprovalPlan(targetStatus) {
      if (!requiresApprovalPlanCompletion(this.detail, targetStatus)) return false
      this.transitionForm.targetStatus = ''
      if (this.$auth.hasPermi('dist:finance:add') && this.canEditPlan(this.detail)) {
        this.openPlanEdit()
      } else {
        this.$alert(
          `当前贷款方案缺少：${approvalPlanMissingFields(this.detail).join('、')}。请联系有金融档案维护权限的人员补录后再提交审批。`,
          '贷款方案尚未完整',
          { confirmButtonText: '我知道了', type: 'warning' }
        )
      }
      return true
    },
    openPlanEdit() {
      if (!this.detail) return
      this.editingPlan = true
      this.form = {
        orderId: this.detail.orderId,
        institutionName: this.detail.institutionName === '待确认机构' ? '' : (this.detail.institutionName || ''),
        productName: this.detail.productName && this.detail.productName.indexOf('贷款方案') === 0 ? '' : (this.detail.productName || ''),
        applicationAmountYuan: this.detail.applicationAmountCents == null ? undefined : Number((Number(this.detail.applicationAmountCents) / 100).toFixed(2)),
        approvedAmountYuan: this.detail.approvedAmountCents == null ? undefined : Number((Number(this.detail.approvedAmountCents) / 100).toFixed(2)),
        reductionReason: this.detail.reductionReason || '',
        annualRate: this.detail.annualRate == null ? 0 : this.detail.annualRate,
        totalPeriods: this.detail.totalPeriods || 36,
        monthlyPaymentYuan: this.detail.monthlyPaymentCents == null ? undefined : Number((Number(this.detail.monthlyPaymentCents) / 100).toFixed(2)),
        firstRepaymentDate: this.detail.firstRepaymentDate || '',
        materialType: '',
        uploadedMaterials: [],
        remark: this.detail.remark || ''
      }
      const draft = this.readFormDraft(this.detail.orderId, true)
      if (draft) this.form = { ...this.form, ...draft, uploadedMaterials: draft.uploadedMaterials || [] }
      this.form = applyOrderPlanDefaults(this.form, this.detail)
      this.addOpen = true
      this.$nextTick(() => this.$refs.formRef && this.$refs.formRef.clearValidate())
    },
    submitForm() { this.$refs.formRef.validate(valid => { if (!valid) return; if (!this.editingPlan && !this.form.uploadedMaterials.length) { this.$modal.msgError('请至少上传一份按揭资料'); return } if (Number(this.form.approvedAmountYuan) > Number(this.form.applicationAmountYuan)) { this.$modal.msgError('审批金额不能高于申请金额'); return } if (this.needsReductionReason && !this.form.reductionReason) { this.$modal.msgError('审批降额时必须填写降额原因'); return } const editing = this.editingPlan; const orderId = this.form.orderId; const data = { orderId, institutionName: this.form.institutionName, productName: this.form.productName, approvedAmountCents: Math.round(Number(this.form.approvedAmountYuan) * 100), reductionReason: this.form.reductionReason || undefined, annualRate: this.form.annualRate, totalPeriods: this.form.totalPeriods, monthlyPaymentCents: Math.round(Number(this.form.monthlyPaymentYuan) * 100), firstRepaymentDate: this.form.firstRepaymentDate, materials: this.form.uploadedMaterials, remark: this.form.remark }; this.savingForm = true; saveFinanceCase(data).then(() => { this.removeFormDraft(orderId, editing); this.$modal.msgSuccess(editing ? '审批贷款方案已保存；实际放款后才会重算订单金额和台账' : '金融档案已建立，下一步请进行资料核验'); this.addOpen = false; this.editingPlan = false; this.getList(); if (editing) this.refreshDetail() }).finally(() => { this.savingForm = false }) }) },
    openDetail(row) {
      getFinanceCase(row.id).then(res => {
        this.detail = res.data
        this.transitionForm = this.emptyTransition()
        this.detailOpen = true
        this.$nextTick(() => {
          if (this.$refs.transitionFormRef) this.$refs.transitionFormRef.clearValidate()
        })
      })
    },
    handleTransitionStatusChange(targetStatus) {
      if (this.guideToCompleteApprovalPlan(targetStatus)) return
      if (targetStatus === 'approval_in_progress') {
        const issue = this.approvalMaterialIssue()
        if (issue) {
          this.$modal.msgWarning(issue)
          this.transitionForm.targetStatus = ''
          return
        }
      }
      if (targetStatus !== 'funded') {
        this.transitionForm.fundedAmountYuan = undefined
        this.transitionForm.actualFundingDate = ''
        this.transitionForm.actualMonthlyPaymentYuan = undefined
        this.transitionForm.actualTotalPeriods = undefined
        this.transitionForm.actualFirstRepaymentDate = ''
        return
      }
      if (!this.detail) return
      const approvedAmountCents = Number(this.detail.approvedAmountCents || 0)
      this.transitionForm.fundedAmountYuan = approvedAmountCents > 0
        ? Number((approvedAmountCents / 100).toFixed(2))
        : undefined
      this.transitionForm.actualFundingDate = this.localDateString(new Date())
      this.transitionForm.actualMonthlyPaymentYuan = this.detail.monthlyPaymentCents == null ? undefined : Number((Number(this.detail.monthlyPaymentCents) / 100).toFixed(2))
      this.transitionForm.actualTotalPeriods = this.detail.totalPeriods || undefined
      this.transitionForm.actualFirstRepaymentDate = this.detail.firstRepaymentDate || ''
    },
    localDateString(date) {
      const year = date.getFullYear()
      const month = String(date.getMonth() + 1).padStart(2, '0')
      const day = String(date.getDate()).padStart(2, '0')
      return `${year}-${month}-${day}`
    },
    isActualFundingReduced() {
      if (!this.detail || this.transitionForm.targetStatus !== 'funded') return false
      const fundedCents = Math.round(Number(this.transitionForm.fundedAmountYuan || 0) * 100)
      return fundedCents > 0 && fundedCents < Number(this.detail.approvedAmountCents || 0)
    },
    refreshDetail() { if (this.detail) this.openDetail(this.detail) },
    submitTransition() {
      if (this.guideToCompleteApprovalPlan(this.transitionForm.targetStatus)) return
      if (this.transitionForm.targetStatus === 'funded' && !this.detail.finalPaymentPaidTime) {
        this.$modal.msgWarning('车主尚未支付首付差额，请等待支付完成后再登记银行放款')
        return
      }
      this.$refs.transitionFormRef.validate(valid => {
        if (!valid) return
        if (this.isActualFundingReduced() && !String(this.transitionForm.remark || '').trim()) {
          this.$modal.msgError('实际放款低于审批金额时必须填写差异说明')
          return
        }
        const data = {
          financeCaseId: this.detail.id,
          targetStatus: this.transitionForm.targetStatus,
          expectedFundingDate: this.transitionForm.expectedFundingDate || undefined,
          fundedAmountCents: this.transitionForm.fundedAmountYuan === undefined ? undefined : Math.round(Number(this.transitionForm.fundedAmountYuan) * 100),
          actualFundingDate: this.transitionForm.actualFundingDate || undefined,
          actualMonthlyPaymentCents: this.transitionForm.actualMonthlyPaymentYuan === undefined ? undefined : Math.round(Number(this.transitionForm.actualMonthlyPaymentYuan) * 100),
          actualTotalPeriods: this.transitionForm.actualTotalPeriods || undefined,
          actualFirstRepaymentDate: this.transitionForm.actualFirstRepaymentDate || undefined,
          remark: this.transitionForm.remark
        }
        this.transitionSubmitting = true
        transitionFinanceCase(data).then(() => {
          this.$modal.msgSuccess('状态已更新')
          this.transitionForm = this.emptyTransition()
          this.$nextTick(() => {
            if (this.$refs.transitionFormRef) this.$refs.transitionFormRef.clearValidate()
          })
          this.refreshDetail()
          this.getList()
        }).finally(() => { this.transitionSubmitting = false })
      })
    },
    supplementMaterial(row, option) {
      if (!this.detail || !row || !row.id) {
        option.onError(new Error('金融资料不存在'))
        return
      }
      this.supplementingMaterialId = row.id
      uploadFinanceMaterial(this.detail.orderId, option.file).then(res => {
        const uploaded = res.data || {}
        if (!uploaded.objectKey) throw new Error('未获取到补传文件标识')
        return supplementFinanceMaterial({
          financeCaseId: this.detail.id,
          replaceMaterialId: row.id,
          materialType: row.materialType,
          fileName: uploaded.originalFilename || option.file.name,
          objectKey: uploaded.objectKey
        })
      }).then(() => {
        option.onSuccess()
        this.$modal.msgSuccess('补传资料已登记，原附件已保留为历史版本')
        this.refreshDetail()
        this.getList()
      }).catch(error => option.onError(error)).finally(() => {
        this.supplementingMaterialId = undefined
      })
    },
    reviewMaterial(row, status) { const reject = status === 'rejected'; const done = remark => reviewFinanceMaterial({ materialId: row.id, reviewStatus: status, reviewRemark: remark || '' }).then(() => { this.$modal.msgSuccess(reject ? '资料已驳回，案件已通知车主补件' : '资料核验已保存'); this.refreshDetail(); this.getList() }); if (reject) { this.$prompt('请输入驳回原因。确认后案件将自动驳回并通知车主。', '驳回资料并通知车主', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空', confirmButtonText: '确认驳回', cancelButtonText: '取消' }).then(({ value }) => done(value)).catch(() => {}) } else done('资料核验通过') },
    registerRepayment(row) {
      this.normalRepaymentForm = { repaymentRecordId: row.id, periodNo: row.periodNo, dueAmountCents: row.dueAmountCents, actualPaidYuan: row.dueAmountCents == null ? undefined : Number(row.dueAmountCents) / 100, remainingRepaymentAmountCents: undefined, paidTime: '', remark: '金融部登记银行还款' }
      this.normalRepaymentOpen = true
      this.previewNormalRepaymentAmount()
    },
    previewNormalRepaymentAmount() {
      const form = this.normalRepaymentForm
      if (!form.repaymentRecordId) {
        form.remainingRepaymentAmountCents = undefined
        return
      }
      previewFinanceRemainingRepaymentAmount(form.repaymentRecordId).then(res => {
        form.remainingRepaymentAmountCents = res.data
      }).catch(() => {
        form.remainingRepaymentAmountCents = undefined
      })
    },
    submitNormalRepayment() {
      const form = this.normalRepaymentForm
      if (form.actualPaidYuan === undefined || form.actualPaidYuan === null || Number(form.actualPaidYuan) <= 0) { this.$modal.msgError('请填写银行回单实付金额'); return }
      this.$modal.confirm('确认已核对银行到账或扣款记录？').then(() => registerFinanceRepayment({
        repaymentRecordId: form.repaymentRecordId,
        discountCents: 0,
        actualPaidCents: Math.round(Number(form.actualPaidYuan) * 100),
        paidTime: form.paidTime || undefined,
        remark: form.remark
      })).then(() => { this.$modal.msgSuccess('银行还款已登记'); this.normalRepaymentOpen = false; this.refreshDetail(); this.getList() }).catch(() => {})
    },
    uploadMaterial(option) { if (!this.form.orderId) { this.$modal.msgError('请先选择购车订单'); option.onError(new Error('missing order')); return } if (!this.form.materialType) { this.$modal.msgError('请先填写资料类型'); option.onError(new Error('missing material type')); return } uploadFinanceMaterial(this.form.orderId, option.file).then(res => { const data = res.data || {}; this.form.uploadedMaterials.push({ materialType: this.form.materialType, fileName: data.originalFilename || option.file.name, objectKey: data.objectKey }); option.onSuccess(data) }).catch(error => option.onError(error)) },
    removeUploadedMaterial(item) { this.form.uploadedMaterials = this.form.uploadedMaterials.filter(value => value.objectKey !== item.objectKey) },
    viewMaterial(row) {
      const type = this.materialPreviewType(row)
      if (!type) {
        this.$modal.msgWarning('当前资料仅支持图片和 PDF 在线预览')
        return
      }
      getFinanceMaterialPresign(row.financeCaseId || this.detail.id, row.objectKey).then(res => {
        this.materialPreview = { visible: true, url: res.data || '', fileName: row.fileName || '', type }
      })
    },
    downloadMaterial(row) {
      getFinanceMaterialDownloadPresign(row.id).then(res => {
        const url = res.data || ''
        if (!url) {
          this.$modal.msgError('未获取到资料下载地址')
          return
        }
        const link = document.createElement('a')
        link.href = url
        link.download = row.fileName || '金融资料'
        link.style.display = 'none'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
      })
    },
    materialPreviewType(row) {
      const source = String((row && (row.objectKey || row.fileName)) || '').toLowerCase().split('?')[0]
      if (/\.(jpg|jpeg|png|webp)$/.test(source)) return 'image'
      return /\.pdf$/.test(source) ? 'pdf' : ''
    },
    materialTypeLabel(type) { return MATERIAL_TYPE_LABELS[type] || type || '其他资料' },
    materialDisplayName(row) { return row && row.materialType === 'other' ? (row.materialName || '其他证明') : this.materialTypeLabel(row && row.materialType) },
    materialRowClass({ row }) { return row && row.isCurrent === false ? 'finance-material-row--history' : '' },
    materialId(value) {
      const id = Number(value)
      return Number.isSafeInteger(id) && id > 0 ? id : null
    },
    buildMaterialVersionRows(materials) {
      const rows = Array.isArray(materials) ? materials.filter(Boolean) : []
      const rowById = new Map()
      rows.forEach(row => {
        const id = this.materialId(row.id)
        if (id !== null && !rowById.has(id)) rowById.set(id, row)
      })

      // replacesMaterialId 指向被替代的旧附件；同一旧附件最多只能由一个新版本替代。
      const replacementByOldId = new Map()
      rows.forEach(row => {
        const oldId = this.materialId(row.replacesMaterialId)
        if (oldId !== null && rowById.has(oldId) && !replacementByOldId.has(oldId)) {
          replacementByOldId.set(oldId, row)
        }
      })

      const replacedIds = new Set(replacementByOldId.keys())
      const visited = new Set()
      const orderedRows = []
      const relationText = row => {
        const id = this.materialId(row.id)
        const replacement = id === null ? null : replacementByOldId.get(id)
        if (replacement) return replacement.isCurrent !== false ? '已被当前版替代' : '已被后续版替代'
        const oldId = this.materialId(row.replacesMaterialId)
        if (oldId !== null) return rowById.has(oldId) ? '补传自上一版' : '补传版本'
        return '-'
      }
      const appendChain = start => {
        const chainIds = new Set()
        let row = start
        while (row && !visited.has(row)) {
          visited.add(row)
          orderedRows.push(Object.assign({}, row, { materialRelationText: relationText(row) }))
          const oldId = this.materialId(row.replacesMaterialId)
          // 数据异常时停止回溯，随后由兜底遍历补齐未展示的附件，避免循环或缺失导致页面异常。
          if (oldId === null || chainIds.has(oldId)) break
          chainIds.add(oldId)
          row = rowById.get(oldId)
        }
      }

      // 未被后续版本指向的附件是版本链最新端，按接口原有顺序作为每条链的起点。
      rows.forEach(row => {
        const id = this.materialId(row.id)
        if (id === null || !replacedIds.has(id)) appendChain(row)
      })
      rows.forEach(appendChain)
      return orderedRows
    },
    resetMaterialPreview() { this.materialPreview = { visible: false, url: '', fileName: '', type: '' } },
    orderOptionLabel(item) { return `${item.orderNo} · ${item.customerName || '-'} · ${item.variantName || '-'}` },
    money(cents) { return `${(Number(cents || 0) / 100).toFixed(2)} 元` },
    statusMeta(status) { const item = STATUSES.find(value => value[0] === status); return item ? { label: item[1], type: item[2] } : { label: status || '-', type: 'info' } },
    nextStatuses(status) { const map = { draft: ['material_review'], material_review: ['approval_in_progress', 'rejected'], rejected: ['material_review'], approval_in_progress: ['approved', 'rejected'], approved: ['funding_in_progress'], funding_in_progress: ['funded'], funded: ['repaying'], repaying: ['settled'] }; return (map[status] || []).map(value => ({ value, label: this.statusMeta(value).label })) },
    approvalMaterialIssue() {
      if (!this.detail || !Array.isArray(this.detail.materials)) return '资料明细尚未加载完成，请刷新后重试'
      const required = ['credit_report', 'id_card_front', 'id_card_back', 'driver_license_front', 'driver_license_back', 'bank_card', 'bank_statement']
      const current = this.detail.materials.filter(item => item && item.isCurrent !== false)
      const currentTypes = new Set(current.map(item => item.materialType))
      const missing = required.filter(type => !currentTypes.has(type))
      if (missing.length) return `缺少必交资料：${missing.map(type => this.materialTypeLabel(type)).join('、')}`
      const pending = current.filter(item => item.reviewStatus === 'pending')
      if (pending.length) return `以下当前资料尚待核验：${pending.map(item => this.materialDisplayName(item)).join('、')}`
      const rejected = current.filter(item => item.reviewStatus === 'rejected')
      if (rejected.length) return `以下当前资料已驳回，请车主补件后重新核验：${rejected.map(item => this.materialDisplayName(item)).join('、')}`
      return current.some(item => item.reviewStatus !== 'approved') ? '当前资料核验状态异常，请刷新后重试' : ''
    },
    materialStatus(status) { return { pending: '待核验', approved: '已通过', rejected: '已驳回' }[status] || status },
    materialType(status) { return { pending: 'warning', approved: 'success', rejected: 'danger' }[status] || 'info' }
  }
}
</script>

<style scoped>
.workbench-row { margin-bottom: 16px; }
.workbench-card { display: flex; width: 100%; min-height: 78px; padding: 14px; border: 1px solid #dcdfe6; border-radius: 4px; background: #fff; color: #606266; cursor: pointer; text-align: left; flex-direction: column; justify-content: space-between; }
.workbench-card:hover { border-color: #409eff; }
.workbench-card strong { color: #303133; font-size: 24px; line-height: 28px; }
.workbench-card.warning strong { color: #e6a23c; }
.workbench-card.danger strong { color: #f56c6c; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 20px; }
.page-head-actions { display: flex; align-items: center; gap: 10px; }
.page-head-actions .el-button { margin-left: 0; }
.page-title { color: #303133; font-size: 20px; font-weight: 600; }
.page-subtitle { margin-top: 8px; color: #909399; font-size: 13px; }
.referral-finance-card { margin-bottom: 18px; }
.referral-finance-head { display: flex; align-items: center; justify-content: space-between; }
.referral-finance-head strong { display: block; color: #303133; font-size: 15px; }
.referral-finance-head span { display: block; margin-top: 5px; color: #909399; font-size: 12px; font-weight: normal; }
.referral-finance-actions { display: flex; align-items: center; gap: 12px; flex-shrink: 0; }
.referral-work-main { color: #303133; font-size: 13px; font-weight: 600; line-height: 20px; }
.referral-work-sub { margin-top: 4px; color: #6b7280; font-size: 12px; line-height: 18px; }
.referral-work-amount { color: #303133; font-size: 14px; font-weight: 600; font-variant-numeric: tabular-nums; white-space: nowrap; }
.referral-work-progress { color: #303133; font-size: 14px; font-weight: 600; font-variant-numeric: tabular-nums; }
.danger-text { color: #c45656 !important; }
.proof-key { margin-top: 6px; color: #67c23a; font-size: 12px; }
.contact-alert { margin-bottom: 18px; }
.filter-form { margin-bottom: 16px; padding: 16px 16px 4px; background: #f8fafc; }
.drawer-content { padding: 22px; }
.drawer-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 20px; }
.drawer-head-actions { display: flex; align-items: center; gap: 10px; }
.drawer-title { color: #303133; font-size: 18px; font-weight: 600; }
.drawer-subtitle { margin-top: 6px; color: #909399; font-size: 13px; }
section { margin-top: 24px; }
.section-title { margin-bottom: 12px; color: #303133; font-size: 15px; font-weight: 600; }
.action-row { display: flex; gap: 8px; align-items: center; }
.action-row .el-input { flex: 1; }
.operator { margin-left: 8px; color: #909399; }
.upload-list { margin-top: 8px; color: #606266; line-height: 24px; }
.finance-material-actions { display: flex; align-items: center; justify-content: center; gap: 8px; white-space: nowrap; }
.finance-material-actions ::v-deep .el-button { margin-left: 0; }
.finance-material-relation { display: inline-block; max-width: 100%; line-height: 18px; word-break: break-all; }
.finance-material-table ::v-deep .finance-material-row--history { color: #909399; background: #fafafa; }
.funded-amount-hint { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; white-space: nowrap; }
.funded-amount-hint strong { color: #303133; font-weight: 600; }
.first-repayment-date-hint { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; }
.approval-plan-source-alert { margin-bottom: 16px; }
.approval-plan-warning { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; padding: 10px 14px; border: 1px solid #f3d19e; border-radius: 4px; color: #e6a23c; background: #fdf6ec; }
.approval-plan-warning > .el-icon-warning { flex: 0 0 auto; font-size: 16px; }
.approval-plan-warning__content { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 3px; color: #7d5b24; line-height: 20px; }
.approval-plan-warning__content strong { color: #6f4e18; font-size: 14px; }
.approval-plan-warning__content span { overflow-wrap: anywhere; font-size: 13px; }
.approval-plan-warning__permission { color: #7d5b24; font-size: 12px; line-height: 18px; text-align: right; }
.repayment-plan-alert { margin-bottom: 12px; }
.material-preview { display: block; max-height: 72vh; overflow: auto; background: #f5f7fa; }
.material-preview__image { display: block; width: 100%; height: auto; }
.material-preview__image ::v-deep .el-image__inner { display: block; width: 100%; height: auto; max-height: none; object-fit: contain; }
.material-preview__pdf { width: 100%; height: 70vh; border: 0; }
@media (max-width: 768px) { .page-head { display: block; } .page-head-actions { margin-top: 12px; flex-wrap: wrap; } .action-row { display: block; } .action-row > * { width: 100%; margin: 0 0 8px; } .approval-plan-warning { align-items: stretch; flex-direction: column; } .approval-plan-warning__permission { text-align: left; } }
</style>

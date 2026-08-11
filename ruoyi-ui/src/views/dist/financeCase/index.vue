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
            <el-table-column prop="id" label="工单ID" width="80" />
            <el-table-column prop="beneficiaryUserId" label="受益车主ID" width="105" />
            <el-table-column prop="loanOrderId" label="贷款订单ID" width="105" />
            <el-table-column prop="sourceReferralOrderId" label="来源推荐订单" width="120" />
            <el-table-column prop="repaymentRecordId" label="目标期次记录" width="115" />
            <el-table-column label="公司代还金额" width="130" align="right"><template slot-scope="scope">{{ money(scope.row.amountCents) }}</template></el-table-column>
            <el-table-column label="状态" min-width="140"><template slot-scope="scope"><el-tag size="mini" :type="benefitStatusMeta(scope.row.benefitStatus).type">{{ benefitStatusMeta(scope.row.benefitStatus).label }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="155" fixed="right" align="center"><template slot-scope="scope"><el-button v-if="scope.row.benefitStatus === 'finance_pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="openReferralPayment(scope.row)">登记付款</el-button><el-button v-if="scope.row.benefitStatus === 'fulfilled'" v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewPaymentProof('benefit', scope.row)">查看凭证</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane :label="`贷款结清（${loanSettlementCases.length}）`" name="settlement">
          <el-table v-loading="referralWorkLoading" :data="loanSettlementCases" size="small" border>
            <el-table-column prop="id" label="工单ID" width="80" />
            <el-table-column prop="beneficiaryUserId" label="受益车主ID" width="105" />
            <el-table-column prop="loanOrderId" label="贷款订单ID" width="105" />
            <el-table-column label="有效订单" width="95" align="center"><template slot-scope="scope">{{ scope.row.validReferralCount }}/{{ scope.row.targetReferralCount }}</template></el-table-column>
            <el-table-column label="银行报价" width="125" align="right"><template slot-scope="scope">{{ scope.row.bankQuoteCents == null ? '-' : money(scope.row.bankQuoteCents) }}</template></el-table-column>
            <el-table-column prop="quoteExpiryDate" label="报价有效期" width="110" />
            <el-table-column label="状态" min-width="135"><template slot-scope="scope"><el-tag size="mini" :type="settlementStatusMeta(scope.row.settlementStatus).type">{{ settlementStatusMeta(scope.row.settlementStatus).label }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="225" fixed="right" align="center"><template slot-scope="scope"><el-button v-if="scope.row.settlementStatus === 'pending_quote'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" @click="openSettlementQuote(scope.row)">录入报价</el-button><el-button v-if="scope.row.settlementStatus === 'quoted'" v-hasPermi="['dist:finance:audit']" type="text" size="mini" @click="openSettlementPayment(scope.row)">确认结清付款</el-button><el-button v-if="scope.row.settlementStatus === 'payment_confirmed'" v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewPaymentProof('settlement', scope.row)">查看凭证</el-button></template></el-table-column>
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
      <el-table-column label="付款方式" width="90" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.paymentType === 'loan' ? 'warning' : 'success'">{{ scope.row.paymentType === 'loan' ? '贷款' : '全款' }}</el-tag></template></el-table-column>
      <el-table-column label="车型版本" prop="variantName" min-width="150" show-overflow-tooltip />
      <el-table-column label="保险公司 / 保险产品" min-width="190" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.insurerName || '-' }} / {{ scope.row.insuranceProductName || '-' }}</template></el-table-column>
      <el-table-column label="审批金额" width="130" align="right"><template slot-scope="scope">{{ money(scope.row.approvedAmountCents) }}</template></el-table-column>
      <el-table-column label="月供 / 期数" width="150" align="right"><template slot-scope="scope">{{ money(scope.row.monthlyPaymentCents) }} / {{ scope.row.totalPeriods }}期</template></el-table-column>
      <el-table-column label="状态" width="140" align="center"><template slot-scope="scope"><el-tag size="small" :type="statusMeta(scope.row.status).type">{{ statusMeta(scope.row.status).label }}</el-tag></template></el-table-column>
      <el-table-column label="预计放款日" prop="expectedFundingDate" width="120" />
      <el-table-column label="操作" width="90" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" @click="openDetail(scope.row)">办理</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="editingPlan ? '完善贷款方案' : '建立金融档案'" :visible.sync="addOpen" width="760px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="112px">
        <el-form-item label="贷款订单" prop="orderId">
          <el-select v-model="form.orderId" filterable :disabled="editingPlan" placeholder="选择尚未建档的贷款订单" style="width: 100%" @change="fillOrderDefaults">
            <el-option v-for="item in loanOrderOptions" :key="item.orderId" :label="orderOptionLabel(item)" :value="item.orderId" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="贷款机构" prop="institutionName"><el-input v-model.trim="form.institutionName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="金融产品" prop="productName"><el-input v-model.trim="form.productName" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="审批金额(元)" prop="approvedAmountYuan"><el-input-number v-model="form.approvedAmountYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="12"><el-form-item label="年利率(%)" prop="annualRate"><el-input-number v-model="form.annualRate" :min="0" :max="100" :precision="4" controls-position="right" style="width:100%" /></el-form-item></el-col></el-row>
        <el-row :gutter="16"><el-col :span="8"><el-form-item label="还款期数" prop="totalPeriods"><el-input-number v-model="form.totalPeriods" :min="12" :max="120" :step="12" :precision="0" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="月供(元)" prop="monthlyPaymentYuan"><el-input-number v-model="form.monthlyPaymentYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="首期还款日" prop="firstRepaymentDate"><el-date-picker v-model="form.firstRepaymentDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item></el-col></el-row>
        <el-form-item label="资料类型"><el-input v-model.trim="form.materialType" maxlength="32" placeholder="如：身份证明、收入证明、征信授权书" /></el-form-item>
        <el-form-item label="按揭资料"><el-upload :show-file-list="false" :http-request="uploadMaterial" action="#"><el-button size="small" icon="el-icon-upload2">上传私有资料</el-button></el-upload><div v-if="form.uploadedMaterials.length" class="upload-list"><div v-for="item in form.uploadedMaterials" :key="item.objectKey"><i class="el-icon-document" /> {{ item.fileName }} <el-button type="text" size="mini" @click="removeUploadedMaterial(item)">移除</el-button></div></div></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitForm">{{ editingPlan ? '保存贷款方案' : '保存档案' }}</el-button><el-button @click="cancelAddForm">取消</el-button></div>
    </el-dialog>

    <el-drawer :visible.sync="detailOpen" size="760px" :with-header="false" append-to-body>
      <div v-if="detail" class="drawer-content">
        <div class="drawer-head"><div><div class="drawer-title">{{ detail.orderNo }}</div><div class="drawer-subtitle">{{ detail.customerName || '-' }} · {{ detail.variantName || '-' }}</div></div><div class="drawer-head-actions"><el-button v-if="canEditPlan(detail)" v-hasPermi="['dist:finance:add']" type="primary" plain size="mini" @click="openPlanEdit">完善贷款方案</el-button><el-tag :type="statusMeta(detail.status).type">{{ statusMeta(detail.status).label }}</el-tag></div></div>
        <el-descriptions :column="2" border size="small"><el-descriptions-item label="贷款机构">{{ detail.institutionName }}</el-descriptions-item><el-descriptions-item label="金融产品">{{ detail.productName }}</el-descriptions-item><el-descriptions-item label="审批金额">{{ money(detail.approvedAmountCents) }}</el-descriptions-item><el-descriptions-item label="月供">{{ money(detail.monthlyPaymentCents) }} / {{ detail.totalPeriods }}期</el-descriptions-item><el-descriptions-item label="首期还款日">{{ detail.firstRepaymentDate }}</el-descriptions-item><el-descriptions-item label="预计放款日">{{ detail.expectedFundingDate || '-' }}</el-descriptions-item></el-descriptions>

        <section v-if="detail.paymentType === 'loan'">
          <div class="section-title">办理流转</div>
          <el-form ref="transitionFormRef" :model="transitionForm" :rules="transitionRules" inline size="small" class="transition-form">
            <el-form-item label="下一状态" prop="targetStatus">
              <el-select v-model="transitionForm.targetStatus" placeholder="请选择" style="width:180px" @change="handleTransitionStatusChange">
                <el-option v-for="item in nextStatuses(detail.status)" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funding_in_progress'" label="预计放款日" prop="expectedFundingDate">
              <el-date-picker v-model="transitionForm.expectedFundingDate" type="date" value-format="yyyy-MM-dd" placeholder="请选择" style="width:160px" />
            </el-form-item>
            <el-form-item v-if="transitionForm.targetStatus === 'funded'" label="实际放款金额" prop="fundedAmountYuan">
              <el-input-number v-model="transitionForm.fundedAmountYuan" :min="0.01" :precision="2" controls-position="right" style="width:160px" />
              <div class="funded-amount-hint">审批金额：<strong>{{ money(detail.approvedAmountCents) }}</strong>，实际放款金额须与审批金额一致</div>
            </el-form-item>
            <el-form-item label="处理说明" prop="remark">
              <el-input v-model.trim="transitionForm.remark" placeholder="处理说明或驳回原因" maxlength="500" show-word-limit style="width:260px" />
            </el-form-item>
            <el-form-item>
<el-button v-hasPermi="['dist:finance:audit']" type="primary" @click="submitTransition">提交</el-button>
            </el-form-item>
          </el-form>
        </section>

        <section>
          <div class="section-title">资料核验</div>
          <el-table :data="detail.materials || []" size="small" border class="finance-material-table">
            <el-table-column type="index" label="序号" width="56" align="center" />
            <el-table-column label="资料类型" min-width="150">
              <template slot-scope="scope">{{ materialTypeLabel(scope.row.materialType) }}</template>
            </el-table-column>
            <el-table-column prop="fileName" label="文件名称" min-width="220" show-overflow-tooltip />
            <el-table-column label="状态" width="90" align="center">
              <template slot-scope="scope"><el-tag size="mini" :type="materialType(scope.row.reviewStatus)">{{ materialStatus(scope.row.reviewStatus) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="310" align="center">
              <template slot-scope="scope">
                <div class="finance-material-actions">
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-view" @click="viewMaterial(scope.row)">查看</el-button>
                  <el-button v-hasPermi="['dist:finance:query']" type="text" size="mini" icon="el-icon-download" @click="downloadMaterial(scope.row)">下载</el-button>
                  <el-button v-if="scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-check" @click="reviewMaterial(scope.row, 'approved')">通过</el-button>
                  <el-button v-if="scope.row.reviewStatus === 'pending'" v-hasPermi="['dist:finance:edit']" type="text" size="mini" icon="el-icon-close" @click="reviewMaterial(scope.row, 'rejected')">驳回</el-button>
                  <el-upload v-if="scope.row.reviewStatus === 'rejected'" v-hasPermi="['dist:finance:edit']" :show-file-list="false" :http-request="option => supplementMaterial(scope.row, option)" action="#" class="finance-material-supplement">
                    <el-button type="text" size="mini" icon="el-icon-upload2">重新上传</el-button>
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
        <el-form-item label="银行付款凭证">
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
          <el-form-item label="银行结清报价"><el-input-number v-model="settlementForm.bankQuoteYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item>
          <el-form-item label="报价有效期"><el-date-picker v-model="settlementForm.quoteExpiryDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item>
        </template>
        <template v-else>
          <el-form-item label="实际结清金额"><el-input-number v-model="settlementForm.actualPayoffYuan" :min="0.01" :precision="2" controls-position="right" style="width:100%" /></el-form-item>
          <el-form-item label="银行结清凭证"><el-upload action="#" :show-file-list="false" :http-request="option => uploadReferralProof(option, 'settlement')"><el-button icon="el-icon-upload2">上传私有凭证</el-button></el-upload><div v-if="settlementForm.paymentProofObjectKey" class="proof-key">凭证已上传</div></el-form-item>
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
import { confirmLoanSettlementPayment, confirmReferralPayment, getFinanceCase, getFinanceCaseOverview, getFinanceContactConfig, getFinanceMaterialDownloadPresign, getFinanceMaterialPresign, getLoanSettlementProof, getReferralPaymentProof, listFinanceCases, listFinanceLoanOrderOptions, listLoanSettlementCases, listReferralPaymentWorks, previewFinanceRemainingRepaymentAmount, registerFinanceRepayment, reviewFinanceMaterial, saveFinanceCase, saveLoanSettlementQuote, supplementFinanceMaterial, transitionFinanceCase, updateFinanceContactConfig, uploadFinanceMaterial } from '@/api/dist/financeCase'
import { requiredSelect, requiredString, conditionalRequiredRule, lengthRule, amountRule, futureDateRule } from '@/utils/dist-form-rules'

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
  social_security_certificate: '社保缴纳凭证'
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
        remark: [
          ...conditionalRequiredRule('处理说明', () => this.transitionForm.targetStatus === 'rejected'
            || (this.transitionForm.targetStatus === 'approved'
              && (!this.detail || !this.detail.bankProviderCode || this.detail.bankProviderCode === 'manual'))),
          ...lengthRule('处理说明', 500)
        ]
      }
    }
  },
  computed: {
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
      if (this.$route.path === '/dist-finance-case') this.syncOrderNoFromRoute()
    }
  },
  methods: {
    emptyForm() { return { orderId: undefined, institutionName: '', productName: '', approvedAmountYuan: undefined, annualRate: 0, totalPeriods: 36, monthlyPaymentYuan: undefined, firstRepaymentDate: '', materialType: '', uploadedMaterials: [], remark: '' } },
    emptyTransition() { return { targetStatus: '', expectedFundingDate: '', fundedAmountYuan: undefined, remark: '' } },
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
        listReferralPaymentWorks({ status: completed ? 'fulfilled' : 'finance_pending' }),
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
        finance_pending: { label: '待金融部付款', type: 'warning' },
        merged_settlement: { label: '已并入结清', type: 'primary' },
        fulfilled: { label: '公司已代还', type: 'success' },
        reversed: { label: '已撤销', type: 'info' },
        debt: { label: '追偿中', type: 'danger' }
      })[status] || { label: status || '-', type: 'info' }
    },
    settlementStatusMeta(status) {
      return ({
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
    fillOrderDefaults(orderId) {
      const draft = this.readFormDraft(orderId, this.editingPlan)
      if (draft) {
        this.form = { ...this.emptyForm(), ...draft, uploadedMaterials: draft.uploadedMaterials || [] }
        return
      }
      const order = this.loanOrderOptions.find(item => item.orderId === orderId)
      if (order) {
        this.form.approvedAmountYuan = Number((Number(order.loanAmountCents || 0) / 100).toFixed(2))
        this.form.monthlyPaymentYuan = Number((Number(order.monthlyPaymentCents || 0) / 100).toFixed(2))
      }
    },
    canEditPlan(detail) { return !!detail && detail.paymentType === 'loan' && ['draft', 'material_review', 'rejected'].includes(detail.status) },
    openPlanEdit() {
      if (!this.detail) return
      this.editingPlan = true
      this.form = {
        orderId: this.detail.orderId,
        institutionName: this.detail.institutionName === '待确认机构' ? '' : (this.detail.institutionName || ''),
        productName: this.detail.productName && this.detail.productName.indexOf('贷款方案') === 0 ? '' : (this.detail.productName || ''),
        approvedAmountYuan: this.detail.approvedAmountCents == null ? undefined : Number((Number(this.detail.approvedAmountCents) / 100).toFixed(2)),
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
      this.addOpen = true
      this.$nextTick(() => this.$refs.formRef && this.$refs.formRef.clearValidate())
    },
    submitForm() { this.$refs.formRef.validate(valid => { if (!valid) return; if (!this.editingPlan && !this.form.uploadedMaterials.length) { this.$modal.msgError('请至少上传一份按揭资料'); return } const editing = this.editingPlan; const orderId = this.form.orderId; const data = { orderId, institutionName: this.form.institutionName, productName: this.form.productName, approvedAmountCents: Math.round(Number(this.form.approvedAmountYuan) * 100), annualRate: this.form.annualRate, totalPeriods: this.form.totalPeriods, monthlyPaymentCents: Math.round(Number(this.form.monthlyPaymentYuan) * 100), firstRepaymentDate: this.form.firstRepaymentDate, materials: this.form.uploadedMaterials, remark: this.form.remark }; this.savingForm = true; saveFinanceCase(data).then(() => { this.removeFormDraft(orderId, editing); this.$modal.msgSuccess(editing ? '贷款方案已保存并生成还款台账' : '金融档案已建立，下一步请进行资料核验'); this.addOpen = false; this.editingPlan = false; this.getList(); if (editing) this.refreshDetail() }).finally(() => { this.savingForm = false }) }) },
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
      if (targetStatus === 'approval_in_progress') {
        const issue = this.approvalMaterialIssue()
        if (issue) {
          this.$modal.msgWarning(issue)
          this.transitionForm.targetStatus = ''
          return
        }
      }
      if (targetStatus !== 'funded' || !this.detail) return
      const approvedAmountCents = Number(this.detail.approvedAmountCents || 0)
      this.transitionForm.fundedAmountYuan = approvedAmountCents > 0
        ? Number((approvedAmountCents / 100).toFixed(2))
        : undefined
    },
    refreshDetail() { if (this.detail) this.openDetail(this.detail) },
    submitTransition() {
      this.$refs.transitionFormRef.validate(valid => {
        if (!valid) return
        const data = {
          financeCaseId: this.detail.id,
          targetStatus: this.transitionForm.targetStatus,
          expectedFundingDate: this.transitionForm.expectedFundingDate || undefined,
          fundedAmountCents: this.transitionForm.fundedAmountYuan === undefined ? undefined : Math.round(Number(this.transitionForm.fundedAmountYuan) * 100),
          remark: this.transitionForm.remark
        }
        transitionFinanceCase(data).then(() => {
          this.$modal.msgSuccess('状态已更新')
          this.transitionForm = this.emptyTransition()
          this.$nextTick(() => {
            if (this.$refs.transitionFormRef) this.$refs.transitionFormRef.clearValidate()
          })
          this.refreshDetail()
          this.getList()
        })
      })
    },
    reviewMaterial(row, status) { const reject = status === 'rejected'; const done = remark => reviewFinanceMaterial({ materialId: row.id, reviewStatus: status, reviewRemark: remark || '' }).then(() => { this.$modal.msgSuccess('资料核验已保存'); this.refreshDetail() }); if (reject) { this.$prompt('请输入驳回原因', '驳回资料', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空' }).then(({ value }) => done(value)).catch(() => {}) } else done('资料核验通过') },
    supplementMaterial(row, option) {
      if (!this.detail || !this.detail.id || !this.detail.orderId) {
        const error = new Error('金融档案信息不完整')
        this.$modal.msgError(error.message)
        option.onError(error)
        return
      }
      uploadFinanceMaterial(this.detail.orderId, option.file).then(response => {
        const uploaded = response.data || {}
        if (!uploaded.objectKey) throw new Error('未获取到上传文件标识')
        return supplementFinanceMaterial({
          financeCaseId: this.detail.id,
          materialType: row.materialType,
          fileName: uploaded.originalFilename || option.file.name,
          objectKey: uploaded.objectKey
        })
      }).then(() => {
        option.onSuccess()
        this.$modal.msgSuccess('补件已提交，等待重新核验')
        this.refreshDetail()
      }).catch(error => option.onError(error))
    },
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
    resetMaterialPreview() { this.materialPreview = { visible: false, url: '', fileName: '', type: '' } },
    orderOptionLabel(item) { return `${item.orderNo} · ${item.customerName || '-'} · ${item.variantName || '-'}` },
    money(cents) { return `${(Number(cents || 0) / 100).toFixed(2)} 元` },
    statusMeta(status) { const item = STATUSES.find(value => value[0] === status); return item ? { label: item[1], type: item[2] } : { label: status || '-', type: 'info' } },
    nextStatuses(status) { const map = { draft: ['material_review'], material_review: ['approval_in_progress', 'rejected'], approval_in_progress: ['approved', 'rejected'], approved: ['funding_in_progress'], funding_in_progress: ['funded'], funded: ['repaying'], repaying: ['settled'] }; return (map[status] || []).map(value => ({ value, label: this.statusMeta(value).label })) },
    approvalMaterialIssue() {
      if (!this.detail || !Array.isArray(this.detail.materials)) return '资料明细尚未加载完成，请刷新后重试'
      const required = ['credit_report', 'id_card_front', 'id_card_back', 'driver_license_front', 'driver_license_back', 'bank_card', 'bank_statement']
      const current = {}
      this.detail.materials.forEach(item => {
        if (!item.materialType) return
        if (!current[item.materialType] || Number(item.id || 0) > Number(current[item.materialType].id || 0)) current[item.materialType] = item
      })
      const missing = required.filter(type => !current[type])
      if (missing.length) return `缺少必交资料：${missing.map(type => this.materialTypeLabel(type)).join('、')}`
      const pending = required.filter(type => current[type].reviewStatus === 'pending')
      if (pending.length) return `以下资料尚待核验：${pending.map(type => this.materialTypeLabel(type)).join('、')}`
      const rejected = required.filter(type => current[type].reviewStatus === 'rejected')
      if (rejected.length) return `以下资料已驳回，请补件后重新核验：${rejected.map(type => this.materialTypeLabel(type)).join('、')}`
      return required.some(type => current[type].reviewStatus !== 'approved') ? '必交资料核验状态异常，请刷新后重试' : ''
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
.finance-material-supplement { display: inline-flex; }
.finance-material-actions ::v-deep .el-button { margin-left: 0; }
.funded-amount-hint { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; white-space: nowrap; }
.funded-amount-hint strong { color: #303133; font-weight: 600; }
.repayment-plan-alert { margin-bottom: 12px; }
.material-preview { display: flex; min-height: 520px; align-items: center; justify-content: center; background: #f5f7fa; }
.material-preview__image { max-width: 100%; max-height: 70vh; }
.material-preview__pdf { width: 100%; height: 70vh; border: 0; }
@media (max-width: 768px) { .page-head { display: block; } .page-head-actions { margin-top: 12px; flex-wrap: wrap; } .action-row { display: block; } .action-row > * { width: 100%; margin: 0 0 8px; } }
</style>

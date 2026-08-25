<template>
  <div class="app-container">
    <el-row :gutter="16" class="summary-row">
      <el-col v-for="item in cards" :key="item.label" :xs="12" :sm="8" :md="4"><div class="summary-card"><div>{{ item.label }}</div><strong>{{ item.value }}</strong></div></el-col>
    </el-row>
    <el-alert :title="overview.cashCaliberRemark" type="info" :closable="false" show-icon class="mb16" />
    <el-tabs v-model="activeTab" @tab-click="loadCurrentTab">
      <el-tab-pane label="现金台账" name="ledger">
        <el-form :inline="true" :model="query" size="small">
          <el-form-item label="账目"><el-select v-model="query.ledgerType" clearable placeholder="全部"><el-option label="常规佣金" value="commission" /><el-option label="交付服务费" value="delivery_service_fee" /></el-select></el-form-item>
          <el-form-item label="状态"><el-select v-model="query.ledgerStatus" clearable placeholder="全部"><el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="loadLedgers">查询</el-button><el-button icon="el-icon-refresh" @click="reset">重置</el-button></el-form-item>
          <el-form-item><el-button v-hasPermi="['dist:finance:settlement:add']" type="success" :disabled="!selected.length" @click="createSettlement">创建结算单</el-button><el-button v-hasPermi="['dist:finance:withdrawal:add']" type="warning" :disabled="!selected.length" @click="createWithdrawal">创建提现申请</el-button></el-form-item>
        </el-form>
        <el-table v-loading="loading" :data="ledgers" @selection-change="selected = $event"><el-table-column type="selection" width="50" /><el-table-column label="台账编号" prop="ledgerNo" min-width="180" /><el-table-column label="账目" prop="ledgerType" :formatter="formatType" width="120" /><el-table-column label="归属人" prop="beneficiaryName" /><el-table-column label="来源单号" prop="sourceNo" min-width="140" /><el-table-column label="金额" prop="amountCents" :formatter="formatCents" align="right" /><el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" /><el-table-column label="发生时间" prop="occurredTime" width="170" /></el-table>
        <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadLedgers" />
      </el-tab-pane>
      <el-tab-pane label="利润明细" name="profit">
        <el-form :inline="true" :model="profitQuery" size="small" class="query-form"><el-form-item label="购车订单"><el-input-number v-model="profitQuery.carOrderId" :min="1" :controls="false" placeholder="订单ID" /></el-form-item><el-form-item label="分类"><el-select v-model="profitQuery.category" clearable placeholder="全部分类"><el-option v-for="item in profitCategories" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="状态"><el-select v-model="profitQuery.itemStatus" clearable placeholder="全部状态"><el-option label="草稿" value="draft" /><el-option label="已确认" value="confirmed" /><el-option label="已冲正" value="reversed" /></el-select></el-form-item><el-form-item><el-button type="primary" icon="el-icon-search" @click="loadProfits">查询</el-button><el-button icon="el-icon-data-analysis" :disabled="!profitQuery.carOrderId" @click="showVehicleProfit">单车全链路</el-button><el-button v-hasPermi="['dist:finance:profit:edit']" icon="el-icon-plus" @click="openProfitDialog()">录入</el-button></el-form-item></el-form>
        <el-table v-loading="profitLoading" :data="profits" border stripe empty-text="暂无利润明细"><el-table-column label="来源单号" prop="sourceNo" min-width="150" show-overflow-tooltip /><el-table-column label="分类" prop="category" :formatter="formatProfitCategory" width="120" /><el-table-column label="收入" prop="revenueCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="成本" prop="costCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="毛利" align="right" width="110"><template slot-scope="scope">{{ money(Number(scope.row.revenueCents || 0) - Number(scope.row.costCents || 0)) }}</template></el-table-column><el-table-column label="资料状态" width="100"><template slot-scope="scope"><el-tag size="small" :type="scope.row.itemStatus === 'confirmed' ? 'success' : scope.row.itemStatus === 'reversed' ? 'info' : 'warning'">{{ profitStatusLabel(scope.row.itemStatus) }}</el-tag></template></el-table-column><el-table-column label="发生时间" prop="occurredTime" width="165" /><el-table-column label="操作" width="180" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.itemStatus === 'draft'" v-hasPermi="['dist:finance:profit:edit']" type="text" @click="openProfitDialog(scope.row)">补录</el-button><el-button v-if="scope.row.itemStatus === 'draft'" v-hasPermi="['dist:finance:profit:edit']" type="text" @click="confirmProfit(scope.row)">确认</el-button><el-button v-if="scope.row.itemStatus === 'confirmed'" v-hasPermi="['dist:finance:profit:reverse']" type="text" class="danger" @click="reverseProfit(scope.row)">冲正</el-button></template></el-table-column></el-table>
        <pagination v-show="profitTotal > 0" :total="profitTotal" :page.sync="profitQuery.pageNum" :limit.sync="profitQuery.pageSize" @pagination="loadProfits" />
      </el-tab-pane>
      <el-tab-pane label="收益归属" name="allocation">
        <el-form :inline="true" :model="allocationQuery" size="small" class="query-form"><el-form-item label="订单ID"><el-input-number v-model="allocationQuery.orderId" :min="1" :controls="false" /></el-form-item><el-form-item label="层级"><el-select v-model="allocationQuery.roleLevel" clearable placeholder="全部层级"><el-option v-for="item in roleLevels" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="状态"><el-select v-model="allocationQuery.allocationStatus" clearable placeholder="全部状态"><el-option v-for="item in allocationStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item><el-button type="primary" icon="el-icon-search" @click="loadAllocations">查询</el-button></el-form-item></el-form>
        <el-table v-loading="allocationLoading" :data="allocations" border stripe empty-text="暂无收益归属"><el-table-column label="订单号" prop="orderNo" min-width="150" show-overflow-tooltip /><el-table-column label="受益人" prop="beneficiaryName" min-width="100" show-overflow-tooltip /><el-table-column label="层级" prop="roleLevel" :formatter="formatRoleLevel" width="90" /><el-table-column label="收益类型" prop="benefitType" :formatter="formatBenefitType" min-width="130" /><el-table-column label="默认金额" prop="defaultAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="结算金额" prop="adjustedAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="展示粒度" width="100"><template slot-scope="scope">{{ scope.row.settlementMode === 'monthly' ? '月度汇总' : '逐单' }}</template></el-table-column><el-table-column label="状态" prop="allocationStatus" :formatter="formatAllocationStatus" width="100" /><el-table-column label="操作" width="90"><template slot-scope="scope"><el-button v-if="['pending', 'eligible'].includes(scope.row.allocationStatus)" v-hasPermi="['dist:finance:allocation:adjust']" type="text" @click="adjustAllocation(scope.row)">调整</el-button></template></el-table-column></el-table>
        <pagination v-show="allocationTotal > 0" :total="allocationTotal" :page.sync="allocationQuery.pageNum" :limit.sync="allocationQuery.pageSize" @pagination="loadAllocations" />
      </el-tab-pane>
      <el-tab-pane label="固定分佣" name="fixedCommission">
        <el-alert title="保存后仅影响之后创建的新车订单；已创建订单使用下单时冻结的金额和主管归属。" type="info" :closable="false" show-icon class="mb16" />
        <el-form ref="fixedCommissionForm" :model="fixedCommissionForm" :rules="fixedCommissionRules" label-width="130px" class="commission-config-form">
          <el-row :gutter="16">
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="业务员直推" prop="salesmanDirectRewardYuan"><el-input-number v-model="fixedCommissionForm.salesmanDirectRewardYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="门店协作" prop="storeAssistRewardYuan"><el-input-number v-model="fixedCommissionForm.storeAssistRewardYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="门店自营" prop="storeDirectRewardYuan"><el-input-number v-model="fixedCommissionForm.storeDirectRewardYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="营销主管团队管理奖" prop="managerRewardYuan"><el-input-number v-model="fixedCommissionForm.managerRewardYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/有效订单</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="省代分红" prop="provinceCarDividendYuan"><el-input-number v-model="fixedCommissionForm.provinceCarDividendYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="市代分红" prop="cityCarDividendYuan"><el-input-number v-model="fixedCommissionForm.cityCarDividendYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="区县代分红" prop="districtCarDividendYuan"><el-input-number v-model="fixedCommissionForm.districtCarDividendYuan" :min="0" :precision="2" controls-position="right" /><span class="form-suffix">元/台</span></el-form-item></el-col>
            <el-col :xs="24" :sm="12" :md="8"><el-form-item label="主管资格订单数" prop="managerTargetOrderCount"><el-input-number v-model="fixedCommissionForm.managerTargetOrderCount" :min="1" :precision="0" controls-position="right" /><span class="form-suffix">单</span></el-form-item></el-col>
          </el-row>
          <el-form-item><el-button v-hasPermi="['dist:finance:commission-rule:edit']" type="primary" :loading="fixedCommissionSaving" @click="saveFixedCommission">保存固定分佣</el-button><el-button @click="loadFixedCommission">重新加载</el-button></el-form-item>
        </el-form>
      </el-tab-pane>
      <el-tab-pane label="门店组织" name="storeOrganization">
        <el-alert title="营销主管按推广团队关系计奖；本页用于查看门店人员和调整业务员归属。" type="info" :closable="false" show-icon class="mb16" />
        <el-table v-loading="storeOrganizationLoading" :data="storeOrganizations" border stripe empty-text="暂无门店组织数据">
          <el-table-column label="门店" prop="storeName" min-width="160" />
          <el-table-column label="店长" prop="storeManagerName" min-width="110" />
          <el-table-column label="已签约主管" min-width="220"><template slot-scope="scope"><el-tag v-for="item in scope.row.marketingManagers || []" :key="item.userId" size="mini" class="member-tag">{{ item.realName || item.username }}</el-tag><span v-if="!(scope.row.marketingManagers || []).length" class="table-subtext">暂无</span></template></el-table-column>
          <el-table-column label="业务员" min-width="240"><template slot-scope="scope"><el-tag v-for="item in scope.row.salesmen || []" :key="item.userId" size="mini" class="member-tag member-tag--salesman" @click.native="openMoveSalesman(scope.row, item)">{{ item.realName || item.username }}</el-tag><span v-if="!(scope.row.salesmen || []).length" class="table-subtext">暂无</span></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="月度分红" name="dividend">
        <div class="toolbar-row"><el-date-picker v-model="dividendMonth" type="month" value-format="yyyy-MM" placeholder="选择已结束月份" :picker-options="closedMonthOptions" /><el-button type="primary" icon="el-icon-view" :loading="dividendPreviewLoading" @click="previewDividend">预览</el-button><el-button v-hasPermi="['dist:finance:dividend:manage']" icon="el-icon-document-add" :disabled="!dividendPreview" @click="createDividend">创建批次</el-button></div>
        <el-alert v-if="dividendPreview" :title="`预览：${dividendPreview.allocationCount || 0} 笔归属，${dividendPreview.beneficiaryCount || 0} 位代理，税前 ${money(dividendPreview.grossAmountCents)}`" type="info" :closable="false" class="mb16" />
        <el-table v-loading="dividendLoading" :data="dividendBatches" border stripe empty-text="暂无分红批次"><el-table-column label="批次号" prop="batchNo" min-width="190" /><el-table-column label="所属月份" prop="periodMonth" width="115" /><el-table-column label="归属笔数" prop="allocationCount" width="90" align="right" /><el-table-column label="税前" prop="grossAmountCents" :formatter="formatCents" align="right" width="120" /><el-table-column label="扣税" prop="taxAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="税后" prop="netAmountCents" :formatter="formatCents" align="right" width="120" /><el-table-column label="状态" width="100"><template slot-scope="scope">{{ scope.row.batchStatus === 'paid' ? '已入账' : scope.row.batchStatus === 'cancelled' ? '已取消' : '待复核' }}</template></el-table-column><el-table-column label="操作" width="150"><template slot-scope="scope"><el-button type="text" @click="showDividendDetail(scope.row)">明细</el-button><el-button v-if="scope.row.batchStatus === 'draft'" v-hasPermi="['dist:finance:dividend:manage']" type="text" @click="settleDividend(scope.row)">封账入账</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="结算核税" name="settlement"><el-table v-loading="settlementLoading" :data="settlements" border stripe empty-text="暂无结算单"><el-table-column label="结算单号" prop="settlementNo" min-width="180" /><el-table-column label="结算对象" prop="beneficiaryName" /><el-table-column label="税前" prop="grossAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="扣税" prop="finalTaxCents" :formatter="formatCents" align="right" width="100" /><el-table-column label="税后" prop="netAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="状态" width="100"><template slot-scope="scope">{{ settlementStatusLabel(scope.row.settlementStatus) }}</template></el-table-column><el-table-column label="操作" width="210"><template slot-scope="scope"><el-button v-if="scope.row.settlementStatus === 'draft'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="openSettlementConfirm(scope.row)">复核核税</el-button><el-button v-if="scope.row.settlementStatus === 'confirmed'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="auditSettlement(scope.row, 'pay')">确认入账</el-button><el-button v-if="scope.row.settlementStatus !== 'paid' && scope.row.settlementStatus !== 'cancelled'" v-hasPermi="['dist:finance:settlement:audit']" type="text" class="danger" @click="auditSettlement(scope.row, 'cancel')">取消</el-button></template></el-table-column></el-table></el-tab-pane>
      <el-tab-pane label="核税规则" name="tax">
        <div class="toolbar-row"><el-button v-hasPermi="['dist:finance:tax:edit']" type="primary" icon="el-icon-plus" @click="openTaxDialog()">新增规则</el-button></div>
        <el-table v-loading="taxLoading" :data="taxRules" border stripe empty-text="暂无核税规则"><el-table-column label="角色层级" prop="roleLevel" :formatter="formatRoleLevel" /><el-table-column label="收益类型" prop="incomeType" /><el-table-column label="税率" align="right"><template slot-scope="scope">{{ Number(scope.row.taxRate || 0).toFixed(4) }}%</template></el-table-column><el-table-column label="月免征额" prop="exemptionCents" :formatter="formatCents" align="right" /><el-table-column label="生效时间" prop="effectiveFrom" width="165" /><el-table-column label="版本" prop="ruleVersion" min-width="180" /><el-table-column label="状态" width="80"><template slot-scope="scope">{{ scope.row.enabled ? '启用' : '停用' }}</template></el-table-column><el-table-column label="操作" width="80"><template slot-scope="scope"><el-button v-hasPermi="['dist:finance:tax:edit']" type="text" @click="openTaxDialog(scope.row)">编辑</el-button></template></el-table-column></el-table>
      </el-tab-pane>
      <el-tab-pane label="提现审核" name="withdrawal">
        <el-form ref="withdrawalQueryForm" :inline="true" :model="withdrawalQuery" size="small" class="query-form">
          <el-form-item label="申请单号" prop="withdrawalNo"><el-input v-model.trim="withdrawalQuery.withdrawalNo" clearable placeholder="请输入申请单号" @keyup.enter.native="handleWithdrawalQuery" /></el-form-item>
          <el-form-item label="申请人" prop="applicantName"><el-input v-model.trim="withdrawalQuery.applicantName" clearable placeholder="请输入申请人姓名" @keyup.enter.native="handleWithdrawalQuery" /></el-form-item>
          <el-form-item label="状态" prop="auditStatus"><el-select v-model="withdrawalQuery.auditStatus" clearable placeholder="全部状态"><el-option v-for="item in withdrawalStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleWithdrawalQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetWithdrawalQuery">重置</el-button></el-form-item>
        </el-form>
        <el-table v-loading="withdrawalLoading" :data="withdrawals" border stripe empty-text="暂无提现申请">
          <el-table-column label="申请单号" prop="withdrawalNo" min-width="205" show-overflow-tooltip />
          <el-table-column label="申请人" prop="applicantName" min-width="110" show-overflow-tooltip />
          <el-table-column label="收款账户" min-width="175" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.bankName || '-' }}</div><span class="table-subtext">{{ scope.row.cardHolder || '-' }}</span></template></el-table-column>
          <el-table-column label="申请金额" prop="applyAmountCents" :formatter="formatCents" align="right" width="120" />
          <el-table-column label="申请时间" prop="createTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template></el-table-column>
          <el-table-column label="状态" prop="auditStatus" width="105" align="center"><template slot-scope="scope"><el-tag size="small" :type="withdrawalStatusMeta(scope.row.auditStatus).type">{{ withdrawalStatusMeta(scope.row.auditStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="处理信息" min-width="155" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.paidBy || scope.row.auditBy || '-' }}</div><span class="table-subtext">{{ parseTime(scope.row.paidTime || scope.row.auditTime) || '尚未处理' }}</span></template></el-table-column>
          <el-table-column label="备注/付款凭证" min-width="180" show-overflow-tooltip><template slot-scope="scope"><template v-if="scope.row.auditStatus === 'paid'"><div>{{ scope.row.paymentVoucherNo || '-' }}</div><span class="table-subtext">{{ paymentChannelLabel(scope.row.paymentChannel) }}</span></template><template v-else>{{ scope.row.auditRemark || '-' }}</template></template></el-table-column>
          <el-table-column label="操作" width="180" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-check" @click="auditWithdrawal(scope.row, 'approve')">通过</el-button><el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-close" class="danger" @click="auditWithdrawal(scope.row, 'reject')">驳回</el-button><el-button v-if="scope.row.auditStatus === 'approved'" v-hasPermi="['dist:finance:withdrawal:pay']" type="text" icon="el-icon-wallet" @click="openPaymentDialog(scope.row)">登记付款</el-button><span v-if="!['pending', 'approved'].includes(scope.row.auditStatus)" class="table-subtext">已处理</span></template></el-table-column>
        </el-table>
        <pagination v-show="withdrawalTotal > 0" :total="withdrawalTotal" :page.sync="withdrawalQuery.pageNum" :limit.sync="withdrawalQuery.pageSize" @pagination="loadWithdrawals" />
      </el-tab-pane>
      <el-tab-pane label="赠车兑换" name="freeCar">
        <el-form :inline="true" :model="freeCarQuery" size="small" class="query-form">
          <el-form-item label="状态"><el-select v-model="freeCarQuery.status" clearable placeholder="全部状态"><el-option v-for="item in freeCarStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="loadFreeCarRedemptions">查询</el-button></el-form-item>
        </el-form>
        <el-alert title="门店由用户选择且后台不可代改；无法交付时请退回并说明原因，由用户重新选择。" type="info" :closable="false" show-icon class="mb16" />
        <el-table v-loading="freeCarLoading" :data="freeCarRedemptions" border stripe empty-text="暂无赠车兑换申请">
          <el-table-column label="申请单号" prop="applicationNo" min-width="190" show-overflow-tooltip />
          <el-table-column label="用户ID" prop="applicantUserId" width="100" />
          <el-table-column label="资格订单" prop="qualificationOrderId" width="110" />
          <el-table-column label="用户选择门店" prop="selectedStoreName" min-width="150" show-overflow-tooltip />
          <el-table-column label="进度" width="90"><template slot-scope="scope">{{ scope.row.targetCountSnapshot || '-' }} 台达标</template></el-table-column>
          <el-table-column label="补贴上限" prop="priceLimitCents" :formatter="formatCents" align="right" width="120" />
          <el-table-column label="车型/VIN" min-width="160" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.approvedVehicleModel || '待审核车型' }}</div><span class="table-subtext">{{ scope.row.vin || '尚未交付' }}</span></template></el-table-column>
          <el-table-column label="状态" width="105"><template slot-scope="scope"><el-tag size="small" :type="freeCarStatusMeta(scope.row.redemptionStatus).type">{{ freeCarStatusMeta(scope.row.redemptionStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="核销信息" min-width="190"><template slot-scope="scope"><div>{{ freeCarCodeMeta(scope.row).label }}</div><span class="table-subtext">{{ freeCarCodeMeta(scope.row).detail }}</span></template></el-table-column>
          <el-table-column label="申请时间" prop="createTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template></el-table-column>
          <el-table-column label="操作" width="150" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.redemptionStatus === 'pending_review'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" @click="auditFreeCar(scope.row, 'approve')">通过</el-button><el-button v-if="scope.row.redemptionStatus === 'pending_review'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" class="danger" @click="auditFreeCar(scope.row, 'reject')">退回</el-button><span v-if="scope.row.redemptionStatus !== 'pending_review'" class="table-subtext">{{ scope.row.auditRemark || '已处理' }}</span></template></el-table-column>
        </el-table>
        <pagination v-show="freeCarTotal > 0" :total="freeCarTotal" :page.sync="freeCarQuery.pageNum" :limit.sync="freeCarQuery.pageSize" @pagination="loadFreeCarRedemptions" />
      </el-tab-pane>
    </el-tabs>
    <el-dialog :title="`单车全链路利润 · 订单 ${vehicleProfit.carOrderId || '-'}`" :visible.sync="vehicleProfitVisible" width="min(1080px, 94vw)" append-to-body>
      <div v-loading="vehicleProfitLoading" class="vehicle-profit-detail">
        <el-alert v-if="vehicleProfit.complete === false" title="当前利润资料尚未全部确认，汇总结果仅供财务核对。" type="warning" :closable="false" show-icon class="mb16" />
        <el-descriptions :column="4" border size="small" class="vehicle-profit-summary">
          <el-descriptions-item label="客户实收">{{ money(vehicleProfit.marginBaseCents) }}</el-descriptions-item>
          <el-descriptions-item label="利润项收入">{{ money(vehicleProfit.revenueCents) }}</el-descriptions-item>
          <el-descriptions-item label="直接成本">{{ money(vehicleProfit.costCents) }}</el-descriptions-item>
          <el-descriptions-item label="分佣分红支出">{{ money(vehicleProfit.payoutExpenseCents) }}</el-descriptions-item>
          <el-descriptions-item label="毛利润">{{ money(vehicleProfit.grossProfitCents) }}</el-descriptions-item>
          <el-descriptions-item label="毛利率">{{ percent(vehicleProfit.grossMarginRate) }}</el-descriptions-item>
          <el-descriptions-item label="净利润">{{ money(vehicleProfit.netProfitCents) }}</el-descriptions-item>
          <el-descriptions-item label="净利率">{{ percent(vehicleProfit.netMarginRate) }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="vehicleProfit.items || []" border stripe empty-text="暂无可关联的利润项">
          <el-table-column label="分类" prop="category" :formatter="formatProfitCategory" width="120" />
          <el-table-column label="来源单号" prop="sourceNo" min-width="150" show-overflow-tooltip />
          <el-table-column label="收入" prop="revenueCents" :formatter="formatCents" align="right" width="110" />
          <el-table-column label="成本" prop="costCents" :formatter="formatCents" align="right" width="110" />
          <el-table-column label="利润" align="right" width="110"><template slot-scope="scope">{{ money(Number(scope.row.revenueCents || 0) - Number(scope.row.costCents || 0)) }}</template></el-table-column>
          <el-table-column label="状态" width="100"><template slot-scope="scope"><el-tag size="small" :type="scope.row.itemStatus === 'confirmed' ? 'success' : 'warning'">{{ profitStatusLabel(scope.row.itemStatus) }}</el-tag></template></el-table-column>
          <el-table-column label="发生时间" prop="occurredTime" width="165" />
        </el-table>
      </div>
    </el-dialog>
    <el-dialog title="利润明细" :visible.sync="profitDialogVisible" width="620px" append-to-body><el-form ref="profitForm" :model="profitForm" :rules="profitRules" label-width="110px"><el-row :gutter="16"><el-col :span="12"><el-form-item label="利润分类" prop="category"><el-select v-model="profitForm.category" style="width:100%"><el-option v-for="item in profitCategories" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col><el-col :span="12"><el-form-item label="购车订单ID"><el-input-number v-model="profitForm.carOrderId" :min="1" :controls="false" style="width:100%" /></el-form-item></el-col><el-col :span="12"><el-form-item label="来源类型" prop="sourceType"><el-input v-model.trim="profitForm.sourceType" maxlength="64" /></el-form-item></el-col><el-col :span="12"><el-form-item label="来源单号"><el-input v-model.trim="profitForm.sourceNo" maxlength="64" /></el-form-item></el-col><el-col :span="8"><el-form-item label="收入（元）" prop="revenueYuan"><el-input-number v-model="profitForm.revenueYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="成本（元）" prop="costYuan"><el-input-number v-model="profitForm.costYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col><el-col :span="8"><el-form-item label="实收分母（元）" prop="marginBaseYuan"><el-input-number v-model="profitForm.marginBaseYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col><el-col :span="24"><el-form-item label="发生时间" prop="occurredTime"><el-date-picker v-model="profitForm.occurredTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" style="width:100%" /></el-form-item></el-col><el-col :span="24"><el-form-item label="备注"><el-input v-model.trim="profitForm.remark" type="textarea" maxlength="500" show-word-limit /></el-form-item></el-col></el-row></el-form><div slot="footer"><el-button @click="profitDialogVisible=false">取消</el-button><el-button type="primary" :loading="profitSubmitting" @click="submitProfit">保存草稿</el-button></div></el-dialog>
    <el-dialog title="结算核税复核" :visible.sync="settlementConfirmVisible" width="500px" append-to-body><el-alert :title="`税前金额：${money(settlementConfirmForm.grossAmountCents)}`" type="info" :closable="false" class="mb16" /><el-form label-width="120px"><el-form-item label="税额修正（元）"><el-input-number v-model="settlementConfirmForm.taxAdjustmentYuan" :precision="2" :controls="false" style="width:100%" /></el-form-item><el-form-item v-if="Number(settlementConfirmForm.taxAdjustmentYuan) !== 0" label="修正原因" required><el-input v-model.trim="settlementConfirmForm.taxAdjustmentReason" type="textarea" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="settlementConfirmVisible=false">取消</el-button><el-button type="primary" :loading="settlementConfirmSubmitting" @click="submitSettlementConfirm">确认核税</el-button></div></el-dialog>
    <el-dialog title="核税规则" :visible.sync="taxDialogVisible" width="560px" append-to-body><el-form ref="taxForm" :model="taxForm" :rules="taxRulesForm" label-width="110px"><el-form-item label="角色层级" prop="roleLevel"><el-select v-model="taxForm.roleLevel" style="width:100%"><el-option label="全部角色" value="all" /><el-option v-for="item in roleLevels" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="收益类型" prop="incomeType"><el-input v-model.trim="taxForm.incomeType" maxlength="32" /></el-form-item><el-form-item label="税率（%）" prop="taxRate"><el-input-number v-model="taxForm.taxRate" :min="0" :max="100" :precision="4" :controls="false" style="width:100%" /></el-form-item><el-form-item label="月免征额（元）" prop="exemptionYuan"><el-input-number v-model="taxForm.exemptionYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item><el-form-item label="生效时间" prop="effectiveFrom"><el-date-picker v-model="taxForm.effectiveFrom" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" style="width:100%" /></el-form-item><el-form-item label="启用"><el-switch v-model="taxForm.enabled" /></el-form-item><el-form-item label="备注"><el-input v-model.trim="taxForm.remark" type="textarea" maxlength="500" show-word-limit /></el-form-item></el-form><div slot="footer"><el-button @click="taxDialogVisible=false">取消</el-button><el-button type="primary" :loading="taxSubmitting" @click="submitTaxRule">保存</el-button></div></el-dialog>
    <el-dialog title="月度分红明细" :visible.sync="dividendDetailVisible" width="min(1080px, 94vw)" append-to-body>
      <el-alert :title="`批次 ${dividendDetail.batchNo || '-'}：${dividendDetail.allocationCount || 0} 笔归属，税前 ${money(dividendDetail.grossAmountCents)}`" type="info" :closable="false" class="mb16" />
      <el-table :data="dividendDetail.items || []" border stripe empty-text="暂无分红汇总">
        <el-table-column type="expand">
          <template slot-scope="scope">
            <el-table :data="scope.row.allocations || []" size="mini" border empty-text="暂无底层订单">
              <el-table-column label="订单号" prop="orderNo" min-width="150" />
              <el-table-column label="默认金额" prop="defaultAmountCents" :formatter="formatCents" align="right" width="110" />
              <el-table-column label="结算金额" prop="adjustedAmountCents" :formatter="formatCents" align="right" width="110" />
              <el-table-column label="状态" prop="allocationStatus" :formatter="formatAllocationStatus" width="100" />
              <el-table-column label="操作" width="130">
                <template slot-scope="allocationScope">
                  <template v-if="dividendDetail.batchStatus === 'draft' && allocationScope.row.allocationStatus === 'batched'">
                    <el-button v-hasPermi="['dist:finance:allocation:adjust']" type="text" @click="adjustDividendAllocation(allocationScope.row)">调整</el-button>
                    <el-button v-hasPermi="['dist:finance:dividend:manage']" type="text" class="danger" @click="excludeDividendRow(allocationScope.row)">排除</el-button>
                  </template>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </el-table-column>
        <el-table-column label="受益人" prop="beneficiaryName" min-width="120" />
        <el-table-column label="层级" prop="roleLevel" :formatter="formatRoleLevel" width="90" />
        <el-table-column label="归属笔数" prop="allocationCount" align="right" width="90" />
        <el-table-column label="税前" prop="grossAmountCents" :formatter="formatCents" align="right" width="110" />
        <el-table-column label="税额修正" prop="taxAdjustmentCents" :formatter="formatCents" align="right" width="110" />
        <el-table-column label="扣税" prop="finalTaxCents" :formatter="formatCents" align="right" width="100" />
        <el-table-column label="税后" prop="netAmountCents" :formatter="formatCents" align="right" width="110" />
        <el-table-column v-if="dividendDetail.batchStatus === 'draft'" label="操作" width="90">
          <template slot-scope="scope"><el-button v-hasPermi="['dist:finance:tax:adjust']" type="text" @click="adjustDividendTax(scope.row)">调税</el-button></template>
        </el-table-column>
      </el-table>
    </el-dialog>
    <el-dialog title="调整业务员门店" :visible.sync="moveSalesmanDialogVisible" width="520px" append-to-body>
      <el-form ref="moveSalesmanForm" :model="moveSalesmanForm" :rules="moveSalesmanRules" label-width="100px">
        <el-form-item label="业务员"><el-input :value="moveSalesmanForm.salesmanName" disabled /></el-form-item>
        <el-form-item label="目标门店" prop="storeId"><el-select v-model="moveSalesmanForm.storeId" filterable placeholder="请选择门店" style="width:100%"><el-option v-for="item in storeOrganizations" :key="item.storeId" :label="item.storeName" :value="item.storeId" /></el-select></el-form-item>
        <el-form-item label="调整原因" prop="reason"><el-input v-model.trim="moveSalesmanForm.reason" type="textarea" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="moveSalesmanDialogVisible=false">取消</el-button><el-button type="primary" :loading="moveSalesmanSaving" @click="saveMoveSalesman">确认调整</el-button></div>
    </el-dialog>
    <el-dialog title="登记提现付款" :visible.sync="paymentDialogVisible" width="480px" append-to-body @closed="resetPaymentForm">
      <el-alert :title="`申请单号：${paymentForm.withdrawalNo || '-'}`" type="info" :closable="false" show-icon class="mb16" />
      <el-form ref="paymentForm" :model="paymentForm" :rules="paymentRules" label-width="100px">
        <el-form-item label="付款凭证号" prop="paymentVoucherNo"><el-input v-model.trim="paymentForm.paymentVoucherNo" maxlength="64" show-word-limit clearable placeholder="请输入银行流水号或支付交易号" /></el-form-item>
        <el-form-item label="付款渠道" prop="paymentChannel"><el-select v-model="paymentForm.paymentChannel" filterable allow-create clearable placeholder="请选择或输入付款渠道" style="width:100%"><el-option v-for="item in paymentChannels" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="paymentDialogVisible = false">取消</el-button><el-button type="primary" :loading="paymentSubmitting" @click="submitWithdrawalPayment">确认付款</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { adjustDividendBatchItemTax, adjustIncomeAllocation, auditFinanceSettlement, auditFinanceWithdrawal, auditFreeCarRedemption, confirmProfitItem, createDividendBatch, createFinanceSettlement, createFinanceWithdrawal, excludeDividendAllocation, getDividendBatch, getFinanceOverview, getFixedCommissionRule, getVehicleProfit, listDividendBatches, listFinanceLedgers, listFinanceSettlements, listFinanceWithdrawals, listFreeCarRedemptions, listIncomeAllocations, listProfitItems, listStoreOrganizations, listTaxRules, moveStoreSalesman, payFinanceWithdrawal, previewDividendBatch, reverseProfitItem, saveProfitItem, saveTaxRule, settleDividendBatch, updateFixedCommissionRule } from '@/api/dist/financeCenter'
export default {
  name: 'DistFinanceCenter',
  data() {
    return {
      activeTab: 'ledger', overview: {}, ledgers: [], settlements: [], withdrawals: [], selected: [],
      loading: false, settlementLoading: false, withdrawalLoading: false, total: 0, withdrawalTotal: 0,
      query: { pageNum: 1, pageSize: 20 },
      withdrawalQuery: { pageNum: 1, pageSize: 20, id: undefined, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined },
      paymentDialogVisible: false, paymentSubmitting: false,
      paymentForm: { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' },
      paymentRules: { paymentVoucherNo: [{ required: true, message: '请输入付款凭证号', trigger: 'blur' }, { max: 64, message: '付款凭证号不能超过64个字符', trigger: 'blur' }], paymentChannel: [{ max: 32, message: '付款渠道不能超过32个字符', trigger: 'change' }] },
      paymentChannels: [{ label: '银行转账', value: 'bank_transfer' }, { label: '微信支付', value: 'wechat_pay' }, { label: '支付宝', value: 'alipay' }, { label: '其他', value: 'other' }],
      statuses: [{ label: '待生效', value: 'pending' }, { label: '待结算', value: 'available' }, { label: '待入账', value: 'settling' }, { label: '可提现', value: 'settled' }, { label: '提现中', value: 'withdrawing' }, { label: '已提现', value: 'withdrawn' }, { label: '已冲正', value: 'reversed' }],
      withdrawalStatuses: [{ label: '待审核', value: 'pending', type: 'warning' }, { label: '已通过', value: 'approved', type: 'primary' }, { label: '已驳回', value: 'rejected', type: 'danger' }, { label: '已付款', value: 'paid', type: 'success' }, { label: '已取消', value: 'cancelled', type: 'info' }],
      freeCarLoading: false, freeCarRedemptions: [], freeCarTotal: 0, freeCarQuery: { pageNum: 1, pageSize: 20, status: undefined },
      freeCarStatuses: [{ label: '待审核', value: 'pending_review', type: 'warning' }, { label: '审核通过', value: 'approved', type: 'primary' }, { label: '待门店核验', value: 'code_issued', type: 'primary' }, { label: '已核验', value: 'verified', type: 'success' }, { label: '已交付', value: 'delivered', type: 'success' }, { label: '已退回', value: 'rejected', type: 'danger' }],
      profitLoading: false, profits: [], profitTotal: 0, profitQuery: { pageNum: 1, pageSize: 20 },
      profitDialogVisible: false, profitSubmitting: false,
      vehicleProfitVisible: false, vehicleProfitLoading: false, vehicleProfit: {},
      profitForm: {},
      profitRules: { category: [{ required: true, message: '请选择利润分类', trigger: 'change' }], sourceType: [{ required: true, message: '请输入来源类型', trigger: 'blur' }], revenueYuan: [{ required: true, message: '请输入收入', trigger: 'change' }], costYuan: [{ required: true, message: '请输入成本', trigger: 'change' }], marginBaseYuan: [{ required: true, message: '请输入实收分母', trigger: 'change' }], occurredTime: [{ required: true, message: '请选择发生时间', trigger: 'change' }] },
      profitCategories: [{ label: '车辆差价', value: 'vehicle_margin' }, { label: '保险返点', value: 'insurance_rebate' }, { label: '金融返点', value: 'finance_rebate' }, { label: '上牌', value: 'license' }, { label: '装潢', value: 'decoration' }, { label: '保养产品', value: 'maintenance_product' }, { label: '上门维保', value: 'onsite_maintenance' }, { label: '道路救援', value: 'road_rescue' }, { label: '充电', value: 'charging' }, { label: '配件商城', value: 'accessory' }, { label: '人工调整', value: 'manual_adjustment' }],
      allocationLoading: false, allocations: [], allocationTotal: 0, allocationQuery: { pageNum: 1, pageSize: 20 },
      roleLevels: [{ label: '业务员', value: 'salesman' }, { label: '门店', value: 'store' }, { label: '业务主管', value: 'manager' }, { label: '省代', value: 'province' }, { label: '市代', value: 'city' }, { label: '区县代', value: 'district' }],
      allocationStatuses: [{ label: '待生效', value: 'pending' }, { label: '可结算', value: 'eligible' }, { label: '已入批次', value: 'batched' }, { label: '已入账', value: 'settled' }, { label: '已冲正', value: 'reversed' }],
      fixedCommissionLoading: false, fixedCommissionSaving: false,
      fixedCommissionForm: { fixedNewCarCommissionEnabled: true, salesmanDirectRewardYuan: 5000, storeDirectRewardYuan: 5000, storeAssistRewardYuan: 1000, managerRewardYuan: 1000, provinceCarDividendYuan: 500, cityCarDividendYuan: 500, districtCarDividendYuan: 500, managerTargetOrderCount: 3 },
      fixedCommissionRules: { salesmanDirectRewardYuan: [{ required: true, message: '请输入业务员直推金额', trigger: 'change' }], storeDirectRewardYuan: [{ required: true, message: '请输入门店自营金额', trigger: 'change' }], storeAssistRewardYuan: [{ required: true, message: '请输入门店协作金额', trigger: 'change' }], managerRewardYuan: [{ required: true, message: '请输入营销主管团队管理奖', trigger: 'change' }], provinceCarDividendYuan: [{ required: true, message: '请输入省代分红', trigger: 'change' }], cityCarDividendYuan: [{ required: true, message: '请输入市代分红', trigger: 'change' }], districtCarDividendYuan: [{ required: true, message: '请输入区县代分红', trigger: 'change' }], managerTargetOrderCount: [{ required: true, message: '请输入主管资格订单数', trigger: 'change' }] },
      storeOrganizationLoading: false, storeOrganizations: [],
      moveSalesmanDialogVisible: false, moveSalesmanSaving: false, moveSalesmanForm: { userId: undefined, salesmanName: '', storeId: undefined, reason: '' },
      moveSalesmanRules: { storeId: [{ required: true, message: '请选择目标门店', trigger: 'change' }], reason: [{ required: true, message: '请输入调整原因', trigger: 'blur' }] },
      dividendMonth: '', dividendPreview: null, dividendPreviewLoading: false, dividendLoading: false, dividendBatches: [], dividendDetailVisible: false, dividendDetail: {},
      closedMonthOptions: { disabledDate: date => date >= new Date(new Date().getFullYear(), new Date().getMonth(), 1) },
      settlementConfirmVisible: false, settlementConfirmSubmitting: false, settlementConfirmForm: { id: null, grossAmountCents: 0, taxAdjustmentYuan: 0, taxAdjustmentReason: '' },
      taxLoading: false, taxRules: [], taxDialogVisible: false, taxSubmitting: false, taxForm: {},
      taxRulesForm: { roleLevel: [{ required: true, message: '请选择角色层级', trigger: 'change' }], incomeType: [{ required: true, message: '请输入收益类型', trigger: 'blur' }], taxRate: [{ required: true, message: '请输入税率', trigger: 'change' }], exemptionYuan: [{ required: true, message: '请输入免征额', trigger: 'change' }], effectiveFrom: [{ required: true, message: '请选择生效时间', trigger: 'change' }] }
    }
  },
  computed: { cards() { return [{ label: '全网营收', value: this.yuan(this.overview.totalRevenueYuan) }, { label: '现金支出', value: this.yuan(this.overview.cashExpenseYuan) }, { label: '现金净营收', value: this.yuan(this.overview.cashNetRevenueYuan) }, { label: '可结算', value: this.money(this.overview.availableAmountCents) }, { label: '结算中', value: this.money(this.overview.settlingAmountCents) }, { label: '待审核提现', value: this.overview.pendingWithdrawalCount || 0 }] } },
  created() { this.loadOverview(); this.loadLedgers(); this.syncWithdrawalFromRoute() },
  watch: {
    '$route.query.withdrawalId'() { this.syncWithdrawalFromRoute() },
    '$route.query.tab'() { this.syncWithdrawalFromRoute() }
  },
  methods: {
    money(value) { return `¥${((value || 0) / 100).toFixed(2)}` },
    yuan(value) { return `¥${Number(value || 0).toFixed(2)}` },
    yuanToCents(value) { return Math.round(Number(value || 0) * 100) },
    percent(value) { return `${Number(value || 0).toFixed(2)}%` },
    formatCents(row, col, value) { return this.money(value) },
    formatType(row, col, value) { return value === 'commission' ? '常规佣金' : value === 'delivery_service_fee' ? '交付服务费' : value },
    formatStatus(row, col, value) { const item = this.statuses.find(s => s.value === value); return item ? item.label : value },
    formatProfitCategory(row, col, value) { const item = this.profitCategories.find(s => s.value === value); return item ? item.label : value },
    profitStatusLabel(value) { return value === 'confirmed' ? '已确认' : value === 'reversed' ? '已冲正' : '资料不完整' },
    formatRoleLevel(row, col, value) { const item = this.roleLevels.find(s => s.value === value); return value === 'all' ? '全部角色' : item ? item.label : value },
    formatAllocationStatus(row, col, value) { const item = this.allocationStatuses.find(s => s.value === value); return item ? item.label : value },
    formatBenefitType(row, col, value) { const labels = { salesman_direct: '业务员直推', store_direct: '门店自营', store_assist: '门店协作', manager: '主管管理奖', region_dividend: '区域分红', store_milestone: '门店里程碑', region_dividend_recovery: '区域分红追偿' }; return labels[value] || value },
    settlementStatusLabel(value) { return { draft: '待复核', confirmed: '待入账', paid: '已入账', cancelled: '已取消' }[value] || value },
    withdrawalStatusMeta(value) { return this.withdrawalStatuses.find(item => item.value === value) || { label: value || '未知', type: 'info' } },
    freeCarStatusMeta(value) { return this.freeCarStatuses.find(item => item.value === value) || { label: '状态异常', type: 'info' } },
    freeCarCodeMeta(row) {
      const status = row && row.redemptionStatus
      if (status === 'approved') return { label: '待用户生成核销码', detail: '审核已通过，可生成动态核销码' }
      if (status === 'code_issued') return { label: '核销码已生成', detail: row.codeExpireTime ? `有效至 ${this.parseTime(row.codeExpireTime)}` : '等待门店核验' }
      if (status === 'verified') return { label: '核销已通过', detail: row.verifiedTime ? `核验时间 ${this.parseTime(row.verifiedTime)}` : '等待登记交付' }
      if (status === 'delivered') return { label: '核销已完成', detail: row.vin ? `VIN ${row.vin}` : '已完成交付' }
      if (status === 'pending_review') return { label: '尚未进入核销', detail: '等待后台审核' }
      if (status === 'rejected') return { label: '暂不可核销', detail: '用户可重新选择门店申请' }
      return { label: '暂无核销信息', detail: '-' }
    },
    paymentChannelLabel(value) { const item = this.paymentChannels.find(channel => channel.value === value); return item ? item.label : value || '-' },
    loadOverview() { getFinanceOverview().then(res => { this.overview = res.data || {} }) },
    loadLedgers() { this.loading = true; listFinanceLedgers(this.query).then(res => { const page = res.data || {}; this.ledgers = page.records || []; this.total = Number(page.total || 0) }).finally(() => { this.loading = false }) },
    loadSettlements() { this.settlementLoading = true; listFinanceSettlements({ pageNum: 1, pageSize: 100 }).then(res => { this.settlements = (res.data || {}).records || [] }).finally(() => { this.settlementLoading = false }) },
    loadProfits() { this.profitLoading = true; listProfitItems(this.profitQuery).then(res => { const page = res.data || {}; this.profits = page.records || []; this.profitTotal = Number(page.total || 0) }).finally(() => { this.profitLoading = false }) },
    showVehicleProfit() {
      const orderId = Number(this.profitQuery.carOrderId)
      if (!Number.isSafeInteger(orderId) || orderId <= 0) return this.$modal.msgError('请先输入有效的购车订单ID')
      this.vehicleProfit = { carOrderId: orderId, items: [] }
      this.vehicleProfitVisible = true
      this.vehicleProfitLoading = true
      getVehicleProfit(orderId).then(res => { this.vehicleProfit = res.data || { carOrderId: orderId, items: [] } }).finally(() => { this.vehicleProfitLoading = false })
    },
    loadAllocations() { this.allocationLoading = true; listIncomeAllocations(this.allocationQuery).then(res => { const page = res.data || {}; this.allocations = page.records || []; this.allocationTotal = Number(page.total || 0) }).finally(() => { this.allocationLoading = false }) },
    loadDividendBatches() { this.dividendLoading = true; listDividendBatches({ pageNum: 1, pageSize: 100 }).then(res => { this.dividendBatches = (res.data || {}).records || [] }).finally(() => { this.dividendLoading = false }) },
    loadTaxRules() { this.taxLoading = true; listTaxRules().then(res => { this.taxRules = res.data || [] }).finally(() => { this.taxLoading = false }) },
    loadFixedCommission() { this.fixedCommissionLoading = true; getFixedCommissionRule().then(res => { const rule = res.data || {}; this.fixedCommissionForm = { ...this.fixedCommissionForm, ...rule, fixedNewCarCommissionEnabled: rule.fixedNewCarCommissionEnabled !== false, salesmanDirectRewardYuan: Number(rule.salesmanDirectRewardCents || 0) / 100, storeDirectRewardYuan: Number(rule.storeDirectRewardCents || 0) / 100, storeAssistRewardYuan: Number(rule.storeAssistRewardCents || 0) / 100, managerRewardYuan: Number(rule.managerRewardCents || 0) / 100, provinceCarDividendYuan: Number(rule.provinceCarDividendCents || 0) / 100, cityCarDividendYuan: Number(rule.cityCarDividendCents || 0) / 100, districtCarDividendYuan: Number(rule.districtCarDividendCents || 0) / 100 } }).finally(() => { this.fixedCommissionLoading = false }) },
    saveFixedCommission() { this.$refs.fixedCommissionForm.validate(valid => { if (!valid || this.fixedCommissionSaving) return; this.fixedCommissionSaving = true; const form = this.fixedCommissionForm; const data = { fixedNewCarCommissionEnabled: true, salesmanDirectRewardCents: this.yuanToCents(form.salesmanDirectRewardYuan), storeDirectRewardCents: this.yuanToCents(form.storeDirectRewardYuan), storeAssistRewardCents: this.yuanToCents(form.storeAssistRewardYuan), managerRewardCents: this.yuanToCents(form.managerRewardYuan), provinceCarDividendCents: this.yuanToCents(form.provinceCarDividendYuan), cityCarDividendCents: this.yuanToCents(form.cityCarDividendYuan), districtCarDividendCents: this.yuanToCents(form.districtCarDividendYuan), managerTargetOrderCount: Number(form.managerTargetOrderCount) }; updateFixedCommissionRule(data).then(() => { this.$modal.msgSuccess('固定分佣已保存，仅影响新订单'); this.loadFixedCommission() }).finally(() => { this.fixedCommissionSaving = false }) }) },
    loadStoreOrganizations() { this.storeOrganizationLoading = true; listStoreOrganizations().then(res => { this.storeOrganizations = res.data || [] }).finally(() => { this.storeOrganizationLoading = false }) },
    openMoveSalesman(store, salesman) { this.moveSalesmanForm = { userId: salesman.userId, salesmanName: salesman.realName || salesman.username, storeId: store.storeId, reason: '' }; this.moveSalesmanDialogVisible = true; this.$nextTick(() => this.$refs.moveSalesmanForm && this.$refs.moveSalesmanForm.clearValidate()) },
    saveMoveSalesman() { this.$refs.moveSalesmanForm.validate(valid => { if (!valid || this.moveSalesmanSaving) return; this.moveSalesmanSaving = true; const form = this.moveSalesmanForm; moveStoreSalesman(form.userId, { storeId: form.storeId, reason: form.reason }).then(() => { this.$modal.msgSuccess('业务员门店归属已更新，仅影响新订单'); this.moveSalesmanDialogVisible = false; this.loadStoreOrganizations() }).finally(() => { this.moveSalesmanSaving = false }) }) },
    openProfitDialog(row) {
      this.profitForm = row ? { ...row, revenueYuan: Number(row.revenueCents || 0) / 100, costYuan: Number(row.costCents || 0) / 100, marginBaseYuan: Number(row.marginBaseCents || 0) / 100 } : { category: 'manual_adjustment', sourceType: 'manual', revenueYuan: 0, costYuan: 0, marginBaseYuan: 0, occurredTime: this.parseTime(new Date(), '{y}-{m}-{d} {h}:{i}:{s}'), remark: '' }
      this.profitDialogVisible = true
      this.$nextTick(() => this.$refs.profitForm && this.$refs.profitForm.clearValidate())
    },
    submitProfit() { this.$refs.profitForm.validate(valid => { if (!valid || this.profitSubmitting) return; this.profitSubmitting = true; const data = { ...this.profitForm, revenueCents: this.yuanToCents(this.profitForm.revenueYuan), costCents: this.yuanToCents(this.profitForm.costYuan), marginBaseCents: this.yuanToCents(this.profitForm.marginBaseYuan) }; delete data.revenueYuan; delete data.costYuan; delete data.marginBaseYuan; saveProfitItem(data).then(() => { this.$modal.msgSuccess('利润草稿已保存'); this.profitDialogVisible = false; this.loadProfits() }).finally(() => { this.profitSubmitting = false }) }) },
    promptReason(title, message, submit) { this.$prompt(message, title, { confirmButtonText: '确认', cancelButtonText: '取消', inputType: 'textarea', inputPlaceholder: '请输入操作原因', closeOnClickModal: false, inputValidator: value => { const reason = (value || '').trim(); if (!reason) return '操作原因不能为空'; if (reason.length > 500) return '操作原因不能超过500个字符'; return true } }).then(({ value }) => submit(value.trim())).catch(() => {}) },
    confirmProfit(row) { this.promptReason('确认利润明细', `确认后不可直接覆盖 ${row.sourceNo || row.id}，请填写确认依据。`, reason => confirmProfitItem(row.id, { reason }).then(() => { this.$modal.msgSuccess('利润明细已确认'); this.loadProfits() })) },
    reverseProfit(row) { this.promptReason('冲正利润明细', `冲正会保留原始记录 ${row.sourceNo || row.id}，请填写冲正原因。`, reason => reverseProfitItem(row.id, { reason }).then(() => { this.$modal.msgSuccess('利润明细已冲正'); this.loadProfits() })) },
    adjustAllocation(row) { this.$prompt(`当前结算金额 ${this.money(row.adjustedAmountCents)}，请输入调整后金额（元）。`, '调整收益归属', { confirmButtonText: '下一步', cancelButtonText: '取消', inputPattern: /^-?\d+(\.\d{1,2})?$/, inputErrorMessage: '请输入最多两位小数的金额', closeOnClickModal: false }).then(({ value }) => { const amount = this.yuanToCents(value); this.promptReason('填写调整原因', '金额调整会保留调整前后值，请填写业务依据。', reason => adjustIncomeAllocation(row.id, { adjustedAmountCents: amount, reason }).then(() => { this.$modal.msgSuccess('收益归属已调整'); this.loadAllocations() })) }).catch(() => {}) },
    previewDividend() { if (!this.dividendMonth) return this.$modal.msgError('请选择已结束月份'); this.dividendPreviewLoading = true; previewDividendBatch({ periodMonth: `${this.dividendMonth}-01` }).then(res => { this.dividendPreview = res.data || null }).finally(() => { this.dividendPreviewLoading = false }) },
    createDividend() { this.$confirm(`确认按 ${this.dividendMonth} 的预览结果创建分红批次？`, '创建月度分红批次', { type: 'warning', closeOnClickModal: false }).then(() => createDividendBatch({ periodMonth: `${this.dividendMonth}-01` })).then(() => { this.$modal.msgSuccess('分红批次已创建'); this.dividendPreview = null; this.loadDividendBatches() }).catch(() => {}) },
    showDividendDetail(row) { getDividendBatch(row.id).then(res => { this.dividendDetail = res.data || {}; this.dividendDetailVisible = true }) },
    reloadDividendDetail() { if (this.dividendDetail.id) this.showDividendDetail({ id: this.dividendDetail.id }) },
    adjustDividendAllocation(row) { this.$prompt(`当前结算金额 ${this.money(row.adjustedAmountCents)}，请输入调整后金额（元）。`, '调整批次归属', { confirmButtonText: '下一步', cancelButtonText: '取消', inputPattern: /^\d+(\.\d{1,2})?$/, inputErrorMessage: '请输入非负金额，最多两位小数', closeOnClickModal: false }).then(({ value }) => { const amount = this.yuanToCents(value); this.promptReason('填写调整原因', '调整将同步重算代理汇总及批次税前金额。', reason => adjustIncomeAllocation(row.id, { adjustedAmountCents: amount, reason }).then(() => { this.$modal.msgSuccess('批次归属已调整'); this.reloadDividendDetail(); this.loadDividendBatches() })) }).catch(() => {}) },
    excludeDividendRow(row) { this.promptReason('排除异常归属', `排除订单 ${row.orderNo || row.orderId} 后将保留底层记录，但不参与本批次封账。`, reason => excludeDividendAllocation(row.id, { reason }).then(() => { this.$modal.msgSuccess('异常归属已排除'); this.reloadDividendDetail(); this.loadDividendBatches() })) },
    adjustDividendTax(item) { this.$prompt(`当前税额修正 ${this.money(item.taxAdjustmentCents)}，请输入新的修正金额（元；正数补扣，负数减扣）。`, '调整月度分红税额', { confirmButtonText: '下一步', cancelButtonText: '取消', inputPattern: /^-?\d+(\.\d{1,2})?$/, inputErrorMessage: '请输入最多两位小数的金额', closeOnClickModal: false }).then(({ value }) => { const taxAdjustmentCents = this.yuanToCents(value); this.promptReason('填写调税原因', '税额修正属于高风险操作，请填写核税依据。', reason => adjustDividendBatchItemTax(item.id, { taxAdjustmentCents, reason }).then(() => { this.$modal.msgSuccess('税额修正已保存'); this.reloadDividendDetail() })) }).catch(() => {}) },
    settleDividend(row) { this.$confirm(`封账后将自动核税，并向每位代理生成一条税后月度可提现记录。确认入账批次 ${row.batchNo}？`, '月度分红封账', { type: 'warning', closeOnClickModal: false }).then(() => settleDividendBatch(row.id, { remark: '财务月度分红封账入账' })).then(() => { this.$modal.msgSuccess('月度分红已入账'); this.loadDividendBatches() }).catch(() => {}) },
    openTaxDialog(row) { this.taxForm = row ? { ...row, exemptionYuan: Number(row.exemptionCents || 0) / 100 } : { roleLevel: 'all', incomeType: 'all', taxRate: 0, exemptionYuan: 0, effectiveFrom: this.parseTime(new Date(), '{y}-{m}-{d} {h}:{i}:{s}'), enabled: true, remark: '' }; this.taxDialogVisible = true; this.$nextTick(() => this.$refs.taxForm && this.$refs.taxForm.clearValidate()) },
    submitTaxRule() { this.$refs.taxForm.validate(valid => { if (!valid || this.taxSubmitting) return; this.taxSubmitting = true; const data = { ...this.taxForm, exemptionCents: this.yuanToCents(this.taxForm.exemptionYuan) }; delete data.exemptionYuan; saveTaxRule(data).then(() => { this.$modal.msgSuccess('核税规则已保存'); this.taxDialogVisible = false; this.loadTaxRules() }).finally(() => { this.taxSubmitting = false }) }) },
    openSettlementConfirm(row) { this.settlementConfirmForm = { id: row.id, grossAmountCents: row.totalAmountCents, taxAdjustmentYuan: 0, taxAdjustmentReason: '' }; this.settlementConfirmVisible = true },
    submitSettlementConfirm() { const form = this.settlementConfirmForm; if (Number(form.taxAdjustmentYuan) !== 0 && !form.taxAdjustmentReason) return this.$modal.msgError('人工修正税额必须填写原因'); this.settlementConfirmSubmitting = true; auditFinanceSettlement(form.id, { action: 'confirm', taxAdjustmentCents: this.yuanToCents(form.taxAdjustmentYuan), taxAdjustmentReason: form.taxAdjustmentReason || undefined }).then(() => { this.$modal.msgSuccess('核税复核完成'); this.settlementConfirmVisible = false; this.refresh(); this.loadSettlements() }).finally(() => { this.settlementConfirmSubmitting = false }) },
    loadWithdrawals() { this.withdrawalLoading = true; listFinanceWithdrawals(this.withdrawalQuery).then(res => { const page = res.data || {}; this.withdrawals = page.records || []; this.withdrawalTotal = Number(page.total || 0) }).finally(() => { this.withdrawalLoading = false }) },
    loadFreeCarRedemptions() { this.freeCarLoading = true; listFreeCarRedemptions(this.freeCarQuery).then(res => { const page = res.data || {}; this.freeCarRedemptions = page.records || []; this.freeCarTotal = Number(page.total || 0) }).finally(() => { this.freeCarLoading = false }) },
    auditFreeCar(row, action) {
      const approve = action === 'approve'
      const title = approve ? '通过赠车申请' : '退回赠车申请'
      const message = approve ? '请输入核准车型（必填）' : '请输入退回原因（必填）'
      this.$prompt(message, title, { confirmButtonText: '确认', cancelButtonText: '取消', closeOnClickModal: false, inputValidator: value => (value || '').trim() ? true : '不能为空' })
        .then(({ value }) => auditFreeCarRedemption(row.id, approve ? { action, approvedVehicleModel: value.trim(), remark: '资格、门店及补贴上限已复核' } : { action, remark: value.trim() }))
        .then(() => { this.$modal.msgSuccess(approve ? '已通过，用户可生成动态核销码' : '已退回，用户可重新选择门店'); this.loadFreeCarRedemptions() })
        .catch(() => {})
    },
    handleWithdrawalQuery() { this.withdrawalQuery.pageNum = 1; this.loadWithdrawals() },
    resetWithdrawalQuery() { this.$refs.withdrawalQueryForm && this.$refs.withdrawalQueryForm.resetFields(); this.withdrawalQuery = { pageNum: 1, pageSize: 20, id: undefined, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }; this.loadWithdrawals() },
    // 从通知中心进入时固定切换到提现页，并只请求该申请，避免列表分页导致目标记录不可见。
    syncWithdrawalFromRoute() {
      if (this.$route.query.tab !== 'withdrawal') return
      const withdrawalId = Number(this.$route.query.withdrawalId)
      if (!Number.isSafeInteger(withdrawalId) || withdrawalId <= 0) return
      this.activeTab = 'withdrawal'
      this.withdrawalQuery = { pageNum: 1, pageSize: 20, id: withdrawalId, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }
      this.loadWithdrawals()
    },
    loadCurrentTab() { const loaders = { settlement: this.loadSettlements, withdrawal: this.loadWithdrawals, freeCar: this.loadFreeCarRedemptions, profit: this.loadProfits, allocation: this.loadAllocations, fixedCommission: this.loadFixedCommission, storeOrganization: this.loadStoreOrganizations, dividend: this.loadDividendBatches, tax: this.loadTaxRules }; const loader = loaders[this.activeTab]; if (loader) loader.call(this) },
    reset() { this.query = { pageNum: 1, pageSize: 20 }; this.loadLedgers() },
    createSettlement() { if (this.selected.some(item => item.ledgerStatus !== 'available')) return this.$modal.msgError('结算单只能选择可结算台账'); createFinanceSettlement({ ledgerIds: this.selected.map(item => item.id) }).then(() => { this.$modal.msgSuccess('结算单已创建'); this.refresh(); this.activeTab = 'settlement'; this.loadSettlements() }) },
    createWithdrawal() { const rows = this.selected; if (rows.some(item => item.ledgerStatus !== 'settled') || new Set(rows.map(item => item.beneficiaryUserId)).size !== 1) return this.$modal.msgError('提现只能选择同一申请人的已入账可提现台账'); createFinanceWithdrawal({ applicantUserId: rows[0].beneficiaryUserId, applyAmountCents: rows.reduce((sum, item) => sum + Number(item.amountCents || 0), 0), ledgerIds: rows.map(item => item.id) }).then(() => { this.$modal.msgSuccess('提现申请已创建'); this.refresh(); this.activeTab = 'withdrawal'; this.loadWithdrawals() }) },
    auditSettlement(row, action) {
      if (action === 'pay') {
        this.$prompt(`确认将结算单 ${row.settlementNo} 的税后金额 ${this.money(row.netAmountCents)} 入账？请输入付款凭证号。`, '确认结算入账', { confirmButtonText: '确认入账', cancelButtonText: '取消', inputPlaceholder: '银行流水号或支付交易号', closeOnClickModal: false, inputValidator: value => (value || '').trim() ? true : '付款凭证号不能为空' }).then(({ value }) => auditFinanceSettlement(row.id, { action, paymentVoucherNo: value.trim(), paymentChannel: 'bank_transfer' })).then(() => { this.$modal.msgSuccess('收益已进入可提现账户'); this.refresh(); this.loadSettlements() }).catch(() => {})
        return
      }
      if (action === 'cancel') { this.promptReason('取消结算单', `确认取消结算单 ${row.settlementNo}？`, reason => auditFinanceSettlement(row.id, { action, remark: reason }).then(() => { this.$modal.msgSuccess('结算单已取消'); this.refresh(); this.loadSettlements() })); return }
      auditFinanceSettlement(row.id, { action }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadSettlements() })
    },
    auditWithdrawal(row, action) {
      const submit = remark => auditFinanceWithdrawal(row.id, { action, remark }).then(() => { this.$modal.msgSuccess('操作成功'); this.refresh(); this.loadWithdrawals() })
      if (action !== 'reject') { submit(); return }
      this.$prompt(`确认驳回申请单 ${row.withdrawalNo}？请填写驳回原因。`, '驳回提现申请', {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '请输入驳回原因',
        inputValidator: value => {
          const reason = (value || '').trim()
          if (!reason) return '驳回原因不能为空'
          if (reason.length > 500) return '驳回原因不能超过500个字符'
          return true
        },
        closeOnClickModal: false
      }).then(({ value }) => submit(value.trim())).catch(() => {})
    },
    openPaymentDialog(row) { this.paymentForm = { id: row.id, withdrawalNo: row.withdrawalNo, paymentVoucherNo: '', paymentChannel: '' }; this.paymentDialogVisible = true; this.$nextTick(() => this.$refs.paymentForm && this.$refs.paymentForm.clearValidate()) },
    resetPaymentForm() { this.paymentForm = { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' }; this.paymentSubmitting = false; this.$refs.paymentForm && this.$refs.paymentForm.clearValidate() },
    submitWithdrawalPayment() { this.$refs.paymentForm.validate(valid => { if (!valid || this.paymentSubmitting) return; this.paymentSubmitting = true; const data = { action: 'pay', paymentVoucherNo: this.paymentForm.paymentVoucherNo.trim(), paymentChannel: this.paymentForm.paymentChannel || undefined }; payFinanceWithdrawal(this.paymentForm.id, data).then(() => { this.$modal.msgSuccess('付款登记成功'); this.paymentDialogVisible = false; this.refresh(); this.loadWithdrawals() }).finally(() => { this.paymentSubmitting = false }) }) },
    refresh() { this.loadOverview(); this.loadLedgers() }
  }
}
</script>
<style scoped>
.summary-row{margin-bottom:16px}.summary-card{min-height:76px;padding:14px;border:1px solid #dcdfe6;border-radius:4px;background:#fff}.summary-card strong{display:block;margin-top:10px;font-size:21px;font-variant-numeric:tabular-nums}.mb16{margin-bottom:16px}.query-form{padding:14px 14px 0;margin-bottom:14px;background:#f8f9fb;border:1px solid #ebeef5}.query-form .el-input{width:210px}.query-form .el-select{width:160px}.table-subtext{color:#606266;font-size:12px;line-height:20px}.danger{color:#f56c6c}.toolbar-row{display:flex;align-items:center;gap:10px;margin-bottom:14px}.vehicle-profit-summary{margin-bottom:16px}.vehicle-profit-detail{min-height:180px}.commission-config-form{max-width:980px}.commission-config-form .el-input-number{width:150px}.form-suffix{margin-left:8px;color:#606266;font-size:12px}.member-tag{margin:0 6px 6px 0}.member-tag--salesman{cursor:pointer}.member-tag--salesman:hover{border-color:#409eff;color:#409eff}.el-table{font-variant-numeric:tabular-nums}
@media (max-width:768px){.summary-card{margin-bottom:10px}.query-form{padding:12px 12px 0}.query-form .el-input,.query-form .el-select{width:100%}.toolbar-row{align-items:stretch;flex-direction:column}.toolbar-row .el-date-editor,.toolbar-row .el-button{width:100%;margin-left:0}}
</style>

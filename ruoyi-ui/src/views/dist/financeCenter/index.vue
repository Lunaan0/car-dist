<template>
  <div class="app-container">
    <el-row :gutter="16" class="summary-row">
      <el-col v-for="item in cards" :key="item.label" :xs="12" :sm="8" :md="4"><div class="summary-card"><div>{{ item.label }}</div><strong>{{ item.value }}</strong></div></el-col>
    </el-row>
    <el-alert :title="overview.cashCaliberRemark" type="info" :closable="false" show-icon class="mb16" />
    <el-tabs v-model="activeTab" @tab-click="loadCurrentTab">
      <el-tab-pane label="分佣台账" name="ledger">
        <el-tabs v-model="ledgerTypeTab" class="ledger-type-tabs" @tab-click="switchLedgerType">
          <el-tab-pane label="常规层级佣金" name="commission" />
          <el-tab-pane label="门店无层级交付服务费" name="delivery_service_fee" />
        </el-tabs>
        <el-form :inline="true" :model="query" size="small">
          <el-form-item label="台账编号"><el-input v-model.trim="query.ledgerNo" clearable placeholder="请输入台账编号" @keyup.enter.native="searchLedgers" /></el-form-item><el-form-item label="归属人"><el-input v-model.trim="query.beneficiaryName" clearable placeholder="请输入归属人姓名" @keyup.enter.native="searchLedgers" /></el-form-item>
          <el-form-item v-if="ledgerTypeTab === 'commission'" label="佣金来源"><el-select v-model="query.commissionCategory" clearable placeholder="全部来源"><el-option label="个人直推奖励" value="direct_referral" /><el-option label="普通层级佣金" value="hierarchy" /></el-select></el-form-item>
          <el-form-item label="状态"><el-select v-model="query.ledgerStatus" clearable placeholder="全部"><el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="searchLedgers">查询</el-button><el-button icon="el-icon-refresh" @click="reset">重置</el-button></el-form-item>
          <el-form-item><el-button v-hasPermi="['dist:finance:settlement:add']" type="success" :disabled="!selectedLedgerCount" @click="createSettlement">创建结算单</el-button><el-button v-hasPermi="['dist:finance:withdrawal:add']" type="warning" :disabled="!selected.length" @click="createWithdrawal">创建提现申请</el-button></el-form-item>
        </el-form>
        <el-alert v-if="selectedLedgerCount" :title="selectedLedgerSummary" type="info" :closable="false" show-icon class="mb16" />
        <el-table ref="ledgerTable" v-loading="loading" :data="ledgers" row-key="id" @select="handleLedgerSelect" @selection-change="handleLedgerSelectionChange"><el-table-column type="selection" width="50" :selectable="ledgerSelectable" /><el-table-column label="台账编号" min-width="220"><template slot-scope="scope"><span class="ledger-no-cell" :title="scope.row.ledgerNo">{{ scope.row.ledgerNo || '-' }}</span></template></el-table-column><el-table-column label="账目" prop="ledgerType" :formatter="formatType" width="120" /><el-table-column label="归属人" prop="beneficiaryName" /><el-table-column label="来源信息" min-width="220"><template slot-scope="scope"><div class="source-cell"><div class="source-cell__title"><el-tag size="mini" type="info">{{ sourceTypeLabel(scope.row) }}</el-tag><el-tooltip :content="sourceSummary(scope.row)" placement="top"><span class="source-cell__summary">{{ sourceSummary(scope.row) }}</span></el-tooltip></div><el-button type="text" icon="el-icon-view" class="source-cell__action" @click="openLedgerSourceDetail(scope.row)">查看</el-button></div></template></el-table-column><el-table-column label="推荐奖励组" min-width="260"><template slot-scope="scope"><div v-if="scope.row.referralSettlementGroupKey" class="referral-group"><el-tag size="mini" :type="scope.row.referralSettlementGroupComplete ? 'success' : 'warning'">{{ scope.row.referralRewardType === 'car_order_bonus' ? '下单奖励' : '交付奖励' }}</el-tag><el-tooltip :content="scope.row.referralSettlementGroupComplete ? '同订单奖励已具备成组结算条件' : (scope.row.referralSettlementGroupBlockReason || '需等待同订单下单奖励与交付奖励同时可结算')" placement="top"><span class="group-status">{{ scope.row.referralSettlementGroupComplete ? '可成组结算' : (scope.row.referralSettlementGroupBlockReason || '需等待同订单另一笔奖励') }}</span></el-tooltip></div><span v-else>-</span></template></el-table-column><el-table-column label="税前/扣税/审核后" min-width="190" align="right"><template slot-scope="scope"><div v-if="scope.row.settlementNo" class="ledger-net-cell"><div>税前 {{ money(scope.row.grossAmountCents) }}</div><div class="ledger-tax">扣税 {{ money(scope.row.taxAmountCents) }}</div><div class="ledger-net">审核后 {{ money(scope.row.netAmountCents) }}</div></div><span v-else>{{ money(scope.row.amountCents) }}</span></template></el-table-column><el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" /><el-table-column label="发生时间" prop="occurredTime" width="170" /></el-table>
        <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="loadLedgers" />
      </el-tab-pane>
      <el-tab-pane label="利润明细" name="profit">
        <el-form :inline="true" :model="profitQuery" size="small" class="query-form profit-query-form">
          <el-form-item label="购车订单"><el-input-number v-model="profitQuery.carOrderId" :min="1" :controls="false" placeholder="请输入订单ID" /></el-form-item>
          <el-form-item label="利润分类"><el-select v-model="profitQuery.category" clearable placeholder="全部分类"><el-option v-for="item in profitCategories" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
          <el-form-item label="资料状态"><el-select v-model="profitQuery.itemStatus" clearable placeholder="全部状态"><el-option label="草稿" value="draft" /><el-option label="已确认" value="confirmed" /><el-option label="已冲正" value="reversed" /></el-select></el-form-item>
          <el-form-item class="profit-query-form__actions"><el-button type="primary" icon="el-icon-search" @click="loadProfits">查询</el-button><el-button icon="el-icon-data-analysis" :disabled="!profitQuery.carOrderId" @click="showVehicleProfit">单车全链路</el-button><el-button v-hasPermi="['dist:finance:profit:edit']" icon="el-icon-plus" @click="openProfitDialog()">录入</el-button></el-form-item>
        </el-form>
        <el-alert v-if="profitStatistics.caliberRemark" :title="profitStatistics.caliberRemark" type="info" :closable="false" show-icon class="mb16" />
        <div class="profit-summary-row">
          <div v-for="item in profitSummaryCards" :key="item.label" class="profit-summary-item" :class="`profit-summary-item--${item.tone || 'default'}`">
            <span>{{ item.label }}</span>
            <strong>{{ item.value }}</strong>
          </div>
        </div>
        <TableScroll :min-width="1450" aria-label="利润明细表">
          <el-table v-loading="profitLoading" :data="profits" border stripe empty-text="暂无利润明细" class="profit-table">
            <el-table-column label="来源单号" prop="sourceNo" min-width="220" show-overflow-tooltip />
            <el-table-column label="利润分类" prop="category" :formatter="formatProfitCategory" min-width="125" />
            <el-table-column label="收入" prop="revenueCents" :formatter="formatCents" align="right" min-width="130" class-name="profit-table__money" />
            <el-table-column label="直接成本" align="right" min-width="130" class-name="profit-table__money"><template slot-scope="scope">{{ scope.row.costCents === null || scope.row.costCents === undefined ? '待补录' : money(scope.row.costCents) }}</template></el-table-column>
            <el-table-column label="经营税" prop="businessTaxCents" :formatter="formatCents" align="right" min-width="125" class-name="profit-table__money" />
            <el-table-column label="佣金支出" prop="commissionExpenseCents" :formatter="formatCents" align="right" min-width="135" class-name="profit-table__money" />
            <el-table-column label="净利润" align="right" min-width="135" class-name="profit-table__money profit-table__net"><template slot-scope="scope">{{ profitDisplay(scope.row) }}</template></el-table-column>
            <el-table-column label="资料状态" min-width="120" class-name="profit-table__status"><template slot-scope="scope"><el-tag size="small" :type="scope.row.itemStatus === 'confirmed' ? 'success' : scope.row.itemStatus === 'reversed' ? 'info' : 'warning'">{{ profitStatusLabel(scope.row.itemStatus) }}</el-tag></template></el-table-column>
            <el-table-column label="发生时间" prop="occurredTime" min-width="185" />
            <el-table-column label="操作" min-width="190" fixed="right"><template slot-scope="scope"><el-button v-if="scope.row.itemStatus === 'draft'" v-hasPermi="['dist:finance:profit:edit']" type="text" @click="openProfitDialog(scope.row)">补录</el-button><el-button v-if="scope.row.itemStatus === 'draft'" v-hasPermi="['dist:finance:profit:edit']" type="text" @click="confirmProfit(scope.row)">确认</el-button><el-button v-if="scope.row.itemStatus === 'confirmed'" v-hasPermi="['dist:finance:profit:reverse']" type="text" class="danger" @click="reverseProfit(scope.row)">冲正</el-button></template></el-table-column>
          </el-table>
        </TableScroll>
        <pagination v-show="profitTotal > 0" :total="profitTotal" :page.sync="profitQuery.pageNum" :limit.sync="profitQuery.pageSize" @pagination="loadProfits" />
      </el-tab-pane>
      <el-tab-pane label="收益归属" name="allocation">
        <el-form :inline="true" :model="allocationQuery" size="small" class="query-form"><el-form-item label="订单ID"><el-input-number v-model="allocationQuery.orderId" :min="1" :controls="false" /></el-form-item><el-form-item label="来源业务"><el-select v-model="allocationQuery.sourceType" clearable placeholder="全部来源"><el-option v-for="item in allocationSourceOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="日期"><el-date-picker v-model="allocationDateRange" type="daterange" value-format="yyyy-MM-dd HH:mm:ss" range-separator="至" start-placeholder="开始" end-placeholder="结束" /></el-form-item><el-form-item label="层级"><el-select v-model="allocationQuery.roleLevel" clearable placeholder="全部层级"><el-option v-for="item in roleLevels" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item label="状态"><el-select v-model="allocationQuery.allocationStatus" clearable placeholder="全部状态"><el-option v-for="item in allocationStatuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item><el-form-item><el-button type="primary" icon="el-icon-search" @click="loadAllocations">查询</el-button></el-form-item></el-form>
        <el-table v-loading="allocationLoading" :data="allocations" border stripe empty-text="暂无收益归属"><el-table-column label="订单号" prop="orderNo" min-width="150" show-overflow-tooltip /><el-table-column label="来源业务" min-width="120"><template slot-scope="scope">{{ allocationSourceBusinessLabel(scope.row) }}</template></el-table-column><el-table-column label="受益人" prop="beneficiaryName" min-width="100" show-overflow-tooltip /><el-table-column label="层级" prop="roleLevel" :formatter="formatRoleLevel" width="90" /><el-table-column label="收益类型" prop="benefitType" :formatter="formatBenefitType" min-width="130" /><el-table-column label="默认金额" prop="defaultAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="结算金额" prop="adjustedAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="展示粒度" width="100"><template slot-scope="scope">{{ scope.row.settlementMode === 'monthly' ? '月度汇总' : '逐单' }}</template></el-table-column><el-table-column label="状态" prop="allocationStatus" :formatter="formatAllocationStatus" width="100" /><el-table-column label="待生效原因" min-width="240"><template slot-scope="scope">{{ scope.row.allocationStatus === 'pending' ? allocationActivationBlockerText(scope.row) : '-' }}</template></el-table-column><el-table-column label="操作" width="150"><template slot-scope="scope"><el-button v-if="scope.row.allocationStatus === 'pending'" v-hasPermi="['dist:finance:allocation:activate']" type="text" :disabled="!scope.row.canActivateImmediately" @click="activatePendingAllocation(scope.row)">校验并立即生效</el-button><span v-else>-</span></template></el-table-column></el-table>
        <pagination v-show="allocationTotal > 0" :total="allocationTotal" :page.sync="allocationQuery.pageNum" :limit.sync="allocationQuery.pageSize" @pagination="loadAllocations" />
      </el-tab-pane>
      <el-tab-pane label="固定分佣" name="fixedCommission">
        <el-alert title="保存后仅影响之后创建的新车和二手车订单；以租代购沿用新车路径。已创建订单使用下单时冻结的金额和主管归属。" type="info" :closable="false" show-icon class="mb16" />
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
        <pagination v-show="storeOrganizationTotal > 0" :total="storeOrganizationTotal" :page.sync="storeOrganizationQuery.pageNum" :limit.sync="storeOrganizationQuery.pageSize" @pagination="loadStoreOrganizations" />
      </el-tab-pane>
      <el-tab-pane label="代理团队分红" name="dividend" lazy><team-dividend /></el-tab-pane>
      <el-tab-pane label="历史月度批次" name="legacyDividend">
        <div v-if="false" class="toolbar-row"><el-date-picker v-model="dividendMonth" type="month" value-format="yyyy-MM" placeholder="选择已结束月份" :picker-options="closedMonthOptions" /><el-button type="primary" icon="el-icon-view" :loading="dividendPreviewLoading" @click="previewDividend">预览</el-button><el-button v-hasPermi="['dist:finance:dividend:manage']" icon="el-icon-document-add" :disabled="!dividendPreview" @click="createDividend">创建批次</el-button></div>
        <el-alert v-if="dividendPreview" :title="`预览：${dividendPreview.allocationCount || 0} 笔归属，${dividendPreview.beneficiaryCount || 0} 位代理，税前 ${money(dividendPreview.grossAmountCents)}`" type="info" :closable="false" class="mb16" />
        <el-table v-loading="dividendLoading" :data="dividendBatches" border stripe empty-text="暂无分红批次"><el-table-column label="批次号" prop="batchNo" min-width="190" /><el-table-column label="所属月份" prop="periodMonth" width="115" /><el-table-column label="归属笔数" prop="allocationCount" width="90" align="right" /><el-table-column label="税前" prop="grossAmountCents" :formatter="formatCents" align="right" width="120" /><el-table-column label="扣税" prop="taxAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="税后" prop="netAmountCents" :formatter="formatCents" align="right" width="120" /><el-table-column label="状态" width="100"><template slot-scope="scope">{{ scope.row.batchStatus === 'paid' ? '已入账' : scope.row.batchStatus === 'cancelled' ? '已取消' : '待复核' }}</template></el-table-column><el-table-column label="操作" width="150"><template slot-scope="scope"><el-button type="text" @click="showDividendDetail(scope.row)">明细</el-button><el-button v-if="scope.row.batchStatus === 'draft'" v-hasPermi="['dist:finance:dividend:manage']" type="text" @click="settleDividend(scope.row)">封账入账</el-button></template></el-table-column></el-table>
        <pagination v-show="dividendTotal > 0" :total="dividendTotal" :page.sync="dividendQuery.pageNum" :limit.sync="dividendQuery.pageSize" @pagination="loadDividendBatches" />
      </el-tab-pane>
      <el-tab-pane label="结算核税" name="settlement"><el-form :inline="true" :model="settlementQuery" size="small" class="query-form settlement-query-form"><el-form-item label="账目类型"><el-select v-model="settlementQuery.ledgerType" clearable placeholder="全部普通结算" @change="handleSettlementQuery"><el-option label="常规层级佣金" value="commission" /><el-option label="门店无层级交付服务费" value="delivery_service_fee" /></el-select></el-form-item><el-button icon="el-icon-refresh" @click="resetSettlementQuery">重置</el-button></el-form><el-table v-loading="settlementLoading" :data="settlements" border stripe empty-text="暂无结算单"><el-table-column label="结算单号" prop="settlementNo" min-width="180" /><el-table-column label="账目类型" prop="ledgerType" :formatter="formatType" width="150" /><el-table-column label="结算对象" prop="beneficiaryName" /><el-table-column label="税前" prop="grossAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="扣税" prop="finalTaxCents" :formatter="formatCents" align="right" width="100" /><el-table-column label="税后" prop="netAmountCents" :formatter="formatCents" align="right" width="110" /><el-table-column label="状态" width="100"><template slot-scope="scope">{{ settlementStatusLabel(scope.row.settlementStatus) }}</template></el-table-column><el-table-column label="操作" width="250" fixed="right"><template slot-scope="scope"><el-button type="text" icon="el-icon-view" @click="openSettlementDetail(scope.row)">详细</el-button><el-button v-if="scope.row.settlementStatus === 'draft'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="openSettlementConfirm(scope.row)">复核核税</el-button><el-button v-if="scope.row.settlementStatus === 'confirmed'" v-hasPermi="['dist:finance:settlement:audit']" type="text" @click="auditSettlement(scope.row, 'pay')">确认入账</el-button><el-button v-if="scope.row.settlementStatus !== 'paid' && scope.row.settlementStatus !== 'cancelled'" v-hasPermi="['dist:finance:settlement:audit']" type="text" class="danger" @click="auditSettlement(scope.row, 'cancel')">取消</el-button></template></el-table-column></el-table><pagination v-show="settlementTotal > 0" :total="settlementTotal" :page.sync="settlementQuery.pageNum" :limit.sync="settlementQuery.pageSize" @pagination="loadSettlements" /></el-tab-pane>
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
          <el-table-column label="收款渠道" min-width="175" show-overflow-tooltip><template slot-scope="scope"><div>{{ payoutChannelLabel(scope.row.payoutChannel) }}</div><span class="table-subtext">{{ scope.row.bankName || scope.row.applicantName || '-' }}</span></template></el-table-column>
          <el-table-column label="申请金额" prop="applyAmountCents" :formatter="formatCents" align="right" width="120" />
          <el-table-column label="申请时间" prop="createTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template></el-table-column>
          <el-table-column label="状态" prop="auditStatus" width="105" align="center"><template slot-scope="scope"><el-tag size="small" :type="withdrawalStatusMeta(scope.row.auditStatus).type">{{ withdrawalStatusMeta(scope.row.auditStatus).label }}</el-tag></template></el-table-column>
          <el-table-column label="出款状态" min-width="165"><template slot-scope="scope"><span>{{ payoutStateLabel(scope.row) }}</span></template></el-table-column>
          <el-table-column label="处理信息" min-width="155" show-overflow-tooltip><template slot-scope="scope"><div>{{ scope.row.paidBy || scope.row.auditBy || '-' }}</div><span class="table-subtext">{{ parseTime(scope.row.paidTime || scope.row.auditTime) || '尚未处理' }}</span></template></el-table-column>
          <el-table-column label="备注/付款凭证" min-width="180" show-overflow-tooltip><template slot-scope="scope"><template v-if="scope.row.auditStatus === 'paid'"><div>{{ scope.row.paymentVoucherNo || '-' }}</div><span class="table-subtext">{{ paymentChannelLabel(scope.row.paymentChannel) }}</span></template><template v-else>{{ scope.row.auditRemark || '-' }}</template></template></el-table-column>
          <el-table-column label="操作" width="240" fixed="right">
            <template slot-scope="scope">
              <el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-check" @click="auditWithdrawal(scope.row, 'approve')">通过</el-button>
              <el-button v-if="scope.row.auditStatus === 'pending'" v-hasPermi="['dist:finance:withdrawal:audit']" type="text" icon="el-icon-close" class="danger" @click="auditWithdrawal(scope.row, 'reject')">驳回</el-button>
              <el-button v-if="scope.row.auditStatus === 'approved' && !isOnlinePayoutChannel(scope.row)" v-hasPermi="['dist:finance:withdrawal:pay']" type="text" icon="el-icon-wallet" @click="openPaymentDialog(scope.row)">登记付款</el-button>
              <el-button v-if="scope.row.onlinePayout && scope.row.auditStatus === 'approved' && scope.row.payoutStatus === 'not_started'" v-hasPermi="['dist:finance:withdrawal:pay']" type="text" :disabled="!!payoutBusy[scope.row.id]" @click="handleOnlinePayout(scope.row, 'start')">发起打款</el-button>
              <el-button v-if="scope.row.onlinePayout && scope.row.payoutStatus !== 'not_started' && !scope.row.payoutBusinessSettled" v-hasPermi="['dist:finance:withdrawal:pay']" type="text" :disabled="!!payoutBusy[scope.row.id]" @click="handleOnlinePayout(scope.row, 'refresh')">查询恢复</el-button>
              <el-button v-if="scope.row.onlinePayout && scope.row.canCancelOnlinePayout" v-hasPermi="['dist:finance:withdrawal:pay']" type="text" class="danger" :disabled="!!payoutBusy[scope.row.id]" @click="handleOnlinePayout(scope.row, 'cancel')">申请撤销</el-button>
              <span v-if="payoutBusy[scope.row.id]" class="table-subtext" role="status">处理中…</span>
              <el-dropdown v-if="scope.row.payoutEnvironment === 'mock' && scope.row.auditStatus === 'approved' && ['processing', 'waiting_user_confirm', 'unknown'].includes(scope.row.payoutStatus)" v-hasPermi="['dist:finance:withdrawal:pay']" :disabled="!!payoutBusy[scope.row.id]" @command="handleMockPayout(scope.row, $event)">
                <el-button type="text" :disabled="!!payoutBusy[scope.row.id]">模拟结果<i class="el-icon-arrow-down el-icon--right" /></el-button>
                <el-dropdown-menu slot="dropdown">
                  <el-dropdown-item command="SUCCESS">模拟成功（不涉及真实资金）</el-dropdown-item>
                  <el-dropdown-item command="FAILED">模拟最终失败</el-dropdown-item>
                  <el-dropdown-item command="UNKNOWN">模拟结果未知</el-dropdown-item>
                  <el-dropdown-item command="PROCESSING">模拟处理中</el-dropdown-item>
                  <el-dropdown-item v-if="scope.row.payoutChannel === 'wechat_transfer'" command="WAITING_USER_CONFIRM">模拟待确认</el-dropdown-item>
                  <el-dropdown-item command="CLOSED">模拟最终关闭</el-dropdown-item>
                </el-dropdown-menu>
              </el-dropdown>
              <span v-else-if="!['pending', 'approved'].includes(scope.row.auditStatus)" class="table-subtext">已处理</span>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="withdrawalTotal > 0" :total="withdrawalTotal" :page.sync="withdrawalQuery.pageNum" :limit.sync="withdrawalQuery.pageSize" @pagination="loadWithdrawals" />
      </el-tab-pane>
    </el-tabs>
    <el-dialog title="结算单详情" :visible.sync="settlementDetailVisible" width="min(900px, 94vw)" append-to-body>
      <div v-loading="settlementDetailLoading" class="record-detail">
        <el-descriptions v-if="settlementDetail.settlement" :column="3" border size="small"><el-descriptions-item label="结算单号">{{ settlementDetail.settlement.settlementNo || '-' }}</el-descriptions-item><el-descriptions-item label="状态">{{ settlementStatusLabel(settlementDetail.settlement.settlementStatus) }}</el-descriptions-item><el-descriptions-item label="结算对象">{{ settlementDetail.settlement.beneficiaryName || '-' }}</el-descriptions-item><el-descriptions-item label="账目类型">{{ formatType(null, null, settlementDetail.settlement.ledgerType) }}</el-descriptions-item><el-descriptions-item label="归属笔数">{{ settlementDetail.settlement.ledgerCount == null ? '-' : settlementDetail.settlement.ledgerCount }}</el-descriptions-item><el-descriptions-item label="税前">{{ money(settlementDetail.settlement.grossAmountCents) }}</el-descriptions-item><el-descriptions-item label="扣税">{{ money(settlementDetail.settlement.finalTaxCents) }}</el-descriptions-item><el-descriptions-item label="审核后">{{ money(settlementDetail.settlement.netAmountCents) }}</el-descriptions-item><el-descriptions-item label="结算周期">{{ settlementDetail.settlement.periodStart || '-' }} 至 {{ settlementDetail.settlement.periodEnd || '-' }}</el-descriptions-item><el-descriptions-item label="审核人">{{ settlementDetail.settlement.confirmedBy || '-' }}</el-descriptions-item><el-descriptions-item label="审核时间">{{ settlementDetail.settlement.confirmedTime || '-' }}</el-descriptions-item><el-descriptions-item label="入账人">{{ settlementDetail.settlement.paidBy || '-' }}</el-descriptions-item><el-descriptions-item label="入账时间">{{ settlementDetail.settlement.paidTime || '-' }}</el-descriptions-item><el-descriptions-item label="付款凭证">{{ settlementDetail.settlement.paymentVoucherNo || '-' }}</el-descriptions-item><el-descriptions-item label="备注" :span="3">{{ settlementDetail.settlement.remark || '-' }}</el-descriptions-item></el-descriptions>
        <el-table :data="settlementDetail.ledgers || []" border stripe size="small" class="record-detail__table"><el-table-column label="台账编号" min-width="220"><template slot-scope="scope"><span class="ledger-no-cell">{{ scope.row.ledgerNo || '-' }}</span></template></el-table-column><el-table-column label="来源单号" min-width="220"><template slot-scope="scope"><span class="ledger-no-cell">{{ scope.row.sourceNo || '-' }}</span></template></el-table-column><el-table-column label="税前" width="120" align="right"><template slot-scope="scope">{{ money(scope.row.grossAmountCents || scope.row.amountCents) }}</template></el-table-column><el-table-column label="扣税" width="120" align="right"><template slot-scope="scope">{{ money(scope.row.taxAmountCents) }}</template></el-table-column><el-table-column label="税后" width="120" align="right"><template slot-scope="scope">{{ money(scope.row.netAmountCents) }}</template></el-table-column><el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" width="100" /><el-table-column label="详细" width="80"><template slot-scope="scope"><el-button type="text" icon="el-icon-view" @click="openSettlementLedgerDetail(scope.row)">查看</el-button></template></el-table-column></el-table>
        <pagination v-show="settlementDetailTotal > 0" :total="settlementDetailTotal" :page.sync="settlementDetailPage" :limit.sync="settlementDetailPageSize" @pagination="loadSettlementDetailPage" />
      </div>
    </el-dialog>
    <el-dialog title="提现申请详情" :visible.sync="withdrawalDetailVisible" width="min(900px, 94vw)" append-to-body>
      <div v-loading="withdrawalDetailLoading" class="record-detail">
        <el-descriptions v-if="withdrawalDetail.withdrawal" :column="3" border size="small"><el-descriptions-item label="申请单号">{{ withdrawalDetail.withdrawal.withdrawalNo || '-' }}</el-descriptions-item><el-descriptions-item label="状态">{{ withdrawalStatusMeta(withdrawalDetail.withdrawal.auditStatus).label }}</el-descriptions-item><el-descriptions-item label="申请人">{{ withdrawalDetail.withdrawal.applicantName || '-' }}</el-descriptions-item><el-descriptions-item label="申请金额">{{ money(withdrawalDetail.withdrawal.applyAmountCents) }}</el-descriptions-item><el-descriptions-item label="收款银行">{{ withdrawalDetail.withdrawal.bankName || '-' }}</el-descriptions-item><el-descriptions-item label="付款凭证">{{ withdrawalDetail.withdrawal.paymentVoucherNo || '-' }}</el-descriptions-item></el-descriptions>
        <el-table :data="withdrawalDetail.ledgers || []" border stripe size="small" class="record-detail__table"><el-table-column label="台账编号" min-width="220"><template slot-scope="scope"><span class="ledger-no-cell">{{ scope.row.ledgerNo || '-' }}</span></template></el-table-column><el-table-column label="来源单号" min-width="220"><template slot-scope="scope"><span class="ledger-no-cell">{{ scope.row.sourceNo || '-' }}</span></template></el-table-column><el-table-column label="金额" width="120" align="right"><template slot-scope="scope">{{ money(scope.row.amountCents) }}</template></el-table-column><el-table-column label="状态" prop="ledgerStatus" :formatter="formatStatus" width="100" /></el-table></div>
    </el-dialog>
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
           <el-table-column label="成本" align="right" width="110"><template slot-scope="scope">{{ scope.row.costCents === null || scope.row.costCents === undefined ? '待补录' : money(scope.row.costCents) }}</template></el-table-column>
           <el-table-column label="利润" align="right" width="110"><template slot-scope="scope">{{ scope.row.costCents === null || scope.row.costCents === undefined ? '待补录' : money(Number(scope.row.revenueCents || 0) - Number(scope.row.costCents || 0)) }}</template></el-table-column>
          <el-table-column label="状态" width="100"><template slot-scope="scope"><el-tag size="small" :type="scope.row.itemStatus === 'confirmed' ? 'success' : 'warning'">{{ profitStatusLabel(scope.row.itemStatus) }}</el-tag></template></el-table-column>
          <el-table-column label="发生时间" prop="occurredTime" width="165" />
        </el-table>
      </div>
    </el-dialog>
    <el-dialog title="利润明细" :visible.sync="profitDialogVisible" width="min(760px, 94vw)" append-to-body>
      <el-form ref="profitForm" :model="profitForm" :rules="profitRules" label-width="112px" class="profit-entry-form">
        <div class="profit-entry-section">
          <div class="profit-entry-section__title">基础信息</div>
          <el-row :gutter="20">
            <el-col :xs="24" :sm="12"><el-form-item label="利润分类" prop="category"><el-select v-model="profitForm.category" filterable style="width:100%"><el-option v-for="item in profitCategories" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
            <el-col :xs="24" :sm="12"><el-form-item label="购车订单ID"><el-input-number v-model="profitForm.carOrderId" :min="1" :controls="false" style="width:100%" /></el-form-item></el-col>
          </el-row>
          <el-row :gutter="20">
            <el-col :xs="24" :sm="12"><el-form-item label="来源类型" prop="sourceType"><el-select v-model="profitForm.sourceType" placeholder="请选择来源类型" style="width:100%"><el-option v-for="item in profitSourceTypeOptions()" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
            <el-col :xs="24" :sm="12"><el-form-item label="来源单号"><el-input v-model.trim="profitForm.sourceNo" maxlength="64" clearable /></el-form-item></el-col>
          </el-row>
        </div>
        <div class="profit-entry-section">
          <div class="profit-entry-section__title">金额信息 <span>单位：元</span></div>
          <el-row :gutter="20">
            <el-col :xs="24" :sm="8"><el-form-item label="收入" prop="revenueYuan"><el-input-number v-model="profitForm.revenueYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
            <el-col :xs="24" :sm="8"><el-form-item label="直接成本" prop="costYuan"><el-input-number v-model="profitForm.costYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
            <el-col :xs="24" :sm="8"><el-form-item label="实收分母" prop="marginBaseYuan"><el-input-number v-model="profitForm.marginBaseYuan" :min="0" :precision="2" :controls="false" style="width:100%" /></el-form-item></el-col>
          </el-row>
        </div>
        <div class="profit-entry-section">
          <div class="profit-entry-section__title">确认信息</div>
          <el-form-item label="发生时间" prop="occurredTime"><el-date-picker v-model="profitForm.occurredTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" style="width:100%" /></el-form-item>
          <el-form-item label="备注"><el-input v-model.trim="profitForm.remark" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
        </div>
      </el-form>
      <div slot="footer"><el-button @click="profitDialogVisible=false">取消</el-button><el-button type="primary" :loading="profitSubmitting" @click="submitProfit">保存草稿</el-button></div>
    </el-dialog>
    <el-dialog title="结算核税复核" :visible.sync="settlementConfirmVisible" width="min(1180px, 96vw)" append-to-body>
      <div v-loading="settlementConfirmLoading" class="settlement-tax-review">
        <el-alert :title="`结算单 ${settlementTaxReview.settlement.settlementNo || '-'} · ${settlementTaxReview.settlement.beneficiaryName || '-'} · 共 ${settlementTaxTotal} 笔`" type="info" :closable="false" class="mb16" />
        <div class="settlement-tax-summary"><div><span>税前</span><strong>{{ money(settlementTaxReview.grossAmountCents) }}</strong></div><div><span>系统参考税额</span><strong>{{ money(settlementTaxReview.computedTaxCents) }}</strong></div><div><span>当前扣税合计</span><strong class="settlement-tax-summary__tax">{{ money(settlementTaxReview.finalTaxCents) }}</strong></div><div><span>税后合计</span><strong class="settlement-tax-summary__net">{{ money(settlementTaxReview.netAmountCents) }}</strong></div><div><span>已处理 / 未人工调整</span><strong>{{ settlementTaxReview.manuallyAdjustedCount || 0 }} / {{ settlementTaxReview.unadjustedCount || 0 }}</strong></div><div><span>未保存修改</span><strong>{{ settlementTaxDirtyCount }}</strong></div></div>
        <el-table :data="settlementTaxItems" border stripe size="small" empty-text="暂无关联台账" class="settlement-tax-review__table">
          <el-table-column label="台账编号" min-width="200" show-overflow-tooltip><template slot-scope="scope"><span class="ledger-no-cell">{{ scope.row.ledgerNo || '-' }}</span></template></el-table-column>
          <el-table-column label="订单类型" min-width="140"><template slot-scope="scope"><el-tag size="mini" type="info">{{ sourceTypeLabel(scope.row) }}</el-tag></template></el-table-column>
          <el-table-column label="订单号" min-width="200" show-overflow-tooltip><template slot-scope="scope"><span>{{ scope.row.sourceNo || scope.row.sourceSummary || '-' }}</span></template></el-table-column>
          <el-table-column label="归属人" prop="beneficiaryName" min-width="100" />
          <el-table-column label="税前" width="115" align="right"><template slot-scope="scope">{{ money(scope.row.grossAmountCents) }}</template></el-table-column>
          <el-table-column label="系统建议扣税" width="125" align="right"><template slot-scope="scope">{{ money(scope.row.suggestedTaxCents) }}</template></el-table-column>
          <el-table-column label="本笔扣税（元）" width="150" align="right"><template slot-scope="scope"><el-input-number v-if="settlementTaxReview.settlement.settlementStatus === 'draft'" v-model="scope.row.taxAmountYuan" :min="0" :max="Number(scope.row.grossAmountCents || 0) / 100" :precision="2" :controls="false" size="small" @change="settlementTaxChanged(scope.row)" /><span v-else>{{ money(scope.row.taxAmountCents) }}</span></template></el-table-column>
          <el-table-column label="税后" width="115" align="right"><template slot-scope="scope">{{ money(scope.row.netAmountCents) }}</template></el-table-column>
          <el-table-column label="最近调整" min-width="145"><template slot-scope="scope"><span v-if="scope.row.adjustedBy">{{ scope.row.adjustedBy }}<br><span class="table-subtext">{{ scope.row.adjustedTime || '-' }}</span></span><span v-else>-</span></template></el-table-column>
          <el-table-column label="处理状态" width="105"><template slot-scope="scope">{{ scope.row.manuallyAdjusted ? '已人工调整' : '系统建议' }}</template></el-table-column>
          <el-table-column label="详细" width="80"><template slot-scope="scope"><el-button type="text" icon="el-icon-view" @click="openSettlementLedgerDetail(scope.row)">查看</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="settlementTaxTotal > 0" :total="settlementTaxTotal" :page.sync="settlementTaxPage" :limit.sync="settlementTaxPageSize" @pagination="loadSettlementTaxReview" />
        <el-form v-if="settlementTaxReview.settlement.settlementStatus === 'draft'" label-width="120px" class="settlement-tax-review__form mt16"><el-form-item label="调整原因（可选）"><el-input v-model.trim="settlementConfirmForm.taxAdjustmentReason" type="textarea" maxlength="500" show-word-limit placeholder="可填写本次人工调整说明" /></el-form-item></el-form>
      </div>
      <div slot="footer"><el-button @click="settlementConfirmVisible=false">关闭</el-button><el-button v-if="settlementTaxReview.settlement.settlementStatus === 'draft'" :loading="settlementTaxSaving" @click="saveSettlementTaxPage">保存当前页</el-button><el-button v-if="settlementTaxReview.settlement.settlementStatus === 'draft'" type="primary" :loading="settlementConfirmSubmitting" :disabled="Object.keys(settlementTaxDirty).some(key => settlementTaxDirty[key])" @click="submitSettlementConfirm">确认核税</el-button></div>
    </el-dialog>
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
    <el-dialog title="来源详情" :visible.sync="sourceDetailVisible" width="min(680px, 94vw)" append-to-body @closed="sourceTechnicalTraceActive = []">
      <div v-loading="sourceDetailLoading" class="source-detail">
        <el-alert v-if="!sourceDetailLoading && sourceDetail && ((sourceDetail.sourceContext && (sourceDetail.sourceContext.sourceRecordExists === false || sourceDetail.sourceContext.relatedRecordExists === false)) || (!sourceDetail.sourceContext && sourceDetail.sourceExists === false))" title="关联业务记录不存在，已保留业务编号和来源追溯信息。" type="warning" :closable="false" show-icon class="mb16" />
        <el-empty v-if="!sourceDetailLoading && !sourceDetail.ledgerId" description="无法解析该台账的来源详情" />
        <template v-else>
          <div class="source-detail__section"><div class="source-detail__heading">来源概览</div><el-descriptions :column="2" border size="small"><el-descriptions-item label="来源类型">{{ sourceTypeLabel(sourceDetail) }}</el-descriptions-item><el-descriptions-item label="业务类型">{{ sourceBusinessTypeLabel(sourceDetail) }}</el-descriptions-item><el-descriptions-item label="来源摘要" :span="2">{{ sourceSummary(sourceDetail) }}</el-descriptions-item><el-descriptions-item label="来源状态">{{ sourceDetail.sourceStatusLabel || '状态暂不可用' }}</el-descriptions-item><el-descriptions-item label="发生时间">{{ sourceDetail.occurredTime || '-' }}</el-descriptions-item></el-descriptions></div>
          <div class="source-detail__section"><div class="source-detail__heading">业务摘要</div><el-descriptions :column="2" border size="small"><el-descriptions-item label="门店">{{ sourceDetail.storeName || '暂无门店信息' }}</el-descriptions-item><el-descriptions-item label="受益人">{{ sourceDetail.beneficiaryName || '暂无受益人信息' }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.settlementNo" label="税前金额">{{ money(sourceDetail.grossAmountCents) }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.settlementNo" label="扣税金额">{{ money(sourceDetail.taxAmountCents) }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.settlementNo" label="审核后金额">{{ money(sourceDetail.netAmountCents) }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.settlementNo" label="结算单号">{{ sourceDetail.settlementNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.taxLedgerNo" label="扣税流水号">{{ sourceDetail.taxLedgerNo }}</el-descriptions-item><el-descriptions-item v-else label="金额">{{ money(sourceDetail.amountCents) }}</el-descriptions-item><el-descriptions-item label="台账状态">{{ formatStatus(null, null, sourceDetail.ledgerStatus) }}</el-descriptions-item></el-descriptions></div>
          <div class="source-detail__section source-detail__audit"><div class="source-detail__heading">审计信息</div><el-descriptions :column="1" border size="small"><el-descriptions-item label="来源类型">{{ sourceTypeLabel(sourceDetail) }}</el-descriptions-item><el-descriptions-item label="业务类型">{{ sourceBusinessTypeLabel(sourceDetail) }}</el-descriptions-item><el-descriptions-item :label="sourceBusinessNoLabel(sourceDetail)"><div v-if="sourceBusinessNo(sourceDetail)" class="source-detail__business-no-row"><span class="source-detail__business-no" :title="sourceBusinessNo(sourceDetail)">{{ sourceBusinessNo(sourceDetail) }}</span><el-tooltip content="复制完整编号" placement="top"><el-button type="text" icon="el-icon-document-copy" class="source-detail__copy" aria-label="复制完整编号" @click="copySourceBusinessNo" /></el-tooltip></div><span v-else>{{ sourceNumberUnavailableText(sourceDetail) }}</span></el-descriptions-item></el-descriptions></div>
          <el-collapse v-model="sourceTechnicalTraceActive" class="source-detail__trace"><el-collapse-item title="技术追溯信息" name="technical"><el-descriptions :column="1" border size="small"><el-descriptions-item label="原始来源类型">{{ sourceDetail.audit && sourceDetail.audit.sourceType || '-' }}</el-descriptions-item><el-descriptions-item label="原始来源记录ID">{{ sourceDetail.audit && sourceDetail.audit.sourceId || '-' }}</el-descriptions-item><el-descriptions-item label="原始来源单号">{{ sourceDetail.audit && sourceDetail.audit.sourceNo || '-' }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.audit && sourceDetail.audit.referralRecordId" label="推荐记录ID">{{ sourceDetail.audit.referralRecordId }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.audit && sourceDetail.audit.carOrderId" label="关联购车订单ID">{{ sourceDetail.audit.carOrderId }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.sourceSubtype" label="来源子类型">{{ sourceDetail.sourceContext.sourceSubtype }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.businessNo" label="来源业务号">{{ sourceDetail.sourceContext.businessNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.orderId" label="关联订单ID">{{ sourceDetail.sourceContext.orderId }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.orderNo" label="关联订单号">{{ sourceDetail.sourceContext.orderNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.storeId" label="关联门店ID">{{ sourceDetail.sourceContext.storeId }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.storeName" label="关联门店名称">{{ sourceDetail.sourceContext.storeName }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.policyNo" label="保单号">{{ sourceDetail.sourceContext.policyNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.settlementNo" label="结算单号">{{ sourceDetail.sourceContext.settlementNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.dividendBatchNo" label="分红批次号">{{ sourceDetail.sourceContext.dividendBatchNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.periodMonth" label="分红月份">{{ sourceDetail.sourceContext.periodMonth }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.targetLedgerNo" label="目标台账编号">{{ sourceDetail.sourceContext.targetLedgerNo }}</el-descriptions-item><el-descriptions-item v-if="sourceDetail.sourceContext && sourceDetail.sourceContext.reason" label="处理原因">{{ sourceDetail.sourceContext.reason }}</el-descriptions-item></el-descriptions></el-collapse-item></el-collapse>
        </template>
      </div>
      <div slot="footer" class="source-detail__footer"><el-button v-if="sourceDetail.sourceRouteName" type="primary" icon="el-icon-right" @click="openSourceBusiness">进入业务记录</el-button><el-button @click="sourceDetailVisible = false">关闭</el-button></div>
    </el-dialog>
    <el-dialog title="调整业务员门店" :visible.sync="moveSalesmanDialogVisible" width="520px" append-to-body>
      <el-form ref="moveSalesmanForm" :model="moveSalesmanForm" :rules="moveSalesmanRules" label-width="100px">
        <el-form-item label="业务员"><el-input :value="moveSalesmanForm.salesmanName" disabled /></el-form-item>
        <el-form-item label="目标门店" prop="storeId"><el-select v-model="moveSalesmanForm.storeId" filterable placeholder="请选择门店" style="width:100%"><el-option v-for="item in storeOrganizationOptions" :key="item.id" :label="item.storeName" :value="item.id" /></el-select></el-form-item>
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
import { startFinancePayout, cancelFinancePayout, refreshFinancePayout, simulateFinancePayout } from '@/api/dist/financeCenter'
import { activatePendingIncomeAllocation, adjustDividendBatchItemTax, auditFinanceSettlement, auditFinanceWithdrawal, confirmProfitItem, createDividendBatch, ensureFinanceSettlement, ensureFinanceWithdrawal, excludeDividendAllocation, getDividendBatch, getFinanceLedgerSourceDetail, getFinanceOverview, getFinanceSettlementDetail, getFinanceSettlementTaxReview, getFinanceWithdrawalDetail, getFixedCommissionRule, getProfitStatistics, getVehicleProfit, listDividendBatches, listFinanceLedgers, listFinanceSettlements, listFinanceWithdrawals, listIncomeAllocations, listProfitItems, listStoreOrganizationOptions, listStoreOrganizations, listTaxRules, moveStoreSalesman, payFinanceWithdrawal, previewDividendBatch, reverseProfitItem, saveFinanceSettlementTaxReview, saveProfitItem, saveTaxRule, settleDividendBatch, updateFixedCommissionRule } from '@/api/dist/financeCenter'
import TeamDividend from './TeamDividend.vue'
export default {
  name: 'DistFinanceCenter',
  components: { TeamDividend },
  data() {
    return {
      activeTab: 'ledger', ledgerTypeTab: 'commission', overview: {}, ledgers: [], settlements: [], withdrawals: [], selected: [], selectedLedgerMap: {}, sourceDetailVisible: false, sourceDetailLoading: false, sourceDetail: {}, sourceDetailCache: {}, sourceTechnicalTraceActive: [], settlementDetailVisible: false, settlementDetailLoading: false, settlementDetail: {}, settlementDetailRequestId: null, settlementRouteKey: '', withdrawalDetailVisible: false, withdrawalDetailLoading: false, withdrawalDetail: {},
      loading: false, settlementLoading: false, withdrawalLoading: false, payoutBusy: {}, total: 0, settlementTotal: 0, withdrawalTotal: 0,
      query: { pageNum: 1, pageSize: 20, ledgerNo: undefined, beneficiaryName: undefined, ledgerType: 'commission', commissionCategory: undefined },
      settlementQuery: { pageNum: 1, pageSize: 20, ledgerType: undefined },
      withdrawalQuery: { pageNum: 1, pageSize: 20, id: undefined, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined },
      paymentDialogVisible: false, paymentSubmitting: false,
      paymentForm: { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' },
      paymentRules: { paymentVoucherNo: [{ required: true, message: '请输入付款凭证号', trigger: 'blur' }, { max: 64, message: '付款凭证号不能超过64个字符', trigger: 'blur' }], paymentChannel: [{ max: 32, message: '付款渠道不能超过32个字符', trigger: 'change' }] },
      paymentChannels: [{ label: '银行转账', value: 'bank_transfer' }, { label: '微信支付', value: 'wechat_pay' }, { label: '支付宝', value: 'alipay' }, { label: '其他', value: 'other' }],
      statuses: [{ label: '待生效', value: 'pending' }, { label: '待结算', value: 'available' }, { label: '待入账', value: 'settling' }, { label: '可提现', value: 'settled' }, { label: '提现中', value: 'withdrawing' }, { label: '已提现', value: 'withdrawn' }, { label: '已冲正', value: 'reversed' }],
      withdrawalStatuses: [{ label: '待审核', value: 'pending', type: 'warning' }, { label: '已通过', value: 'approved', type: 'primary' }, { label: '已驳回', value: 'rejected', type: 'danger' }, { label: '已付款', value: 'paid', type: 'success' }, { label: '已取消', value: 'cancelled', type: 'info' }],
      profitLoading: false, profits: [], profitTotal: 0, profitStatistics: {}, profitQuery: { pageNum: 1, pageSize: 20 },
      profitDialogVisible: false, profitSubmitting: false,
      vehicleProfitVisible: false, vehicleProfitLoading: false, vehicleProfit: {},
      profitForm: {},
      profitRules: { category: [{ required: true, message: '请选择利润分类', trigger: 'change' }], sourceType: [{ required: true, message: '请选择来源类型', trigger: 'change' }], revenueYuan: [{ required: true, message: '请输入收入', trigger: 'change' }], marginBaseYuan: [{ required: true, message: '请输入实收分母', trigger: 'change' }], occurredTime: [{ required: true, message: '请选择发生时间', trigger: 'change' }] },
      profitCategories: [{ label: '车辆差价', value: 'vehicle_margin' }, { label: '保险利润', value: 'insurance' }, { label: '保险返佣（历史）', value: 'insurance_rebate' }, { label: '金融返点', value: 'finance_rebate' }, { label: '上牌', value: 'license' }, { label: 'GPS', value: 'gps' }, { label: '客户服务', value: 'customer_service' }, { label: '购置税', value: 'purchase_tax' }, { label: '装潢', value: 'decoration' }, { label: '保养产品', value: 'maintenance_product' }, { label: '上门维保', value: 'onsite_maintenance' }, { label: '道路救援', value: 'road_rescue' }, { label: '充电', value: 'charging' }, { label: '配件商城', value: 'accessory' }, { label: '人工调整', value: 'manual_adjustment' }],
      profitSourceTypes: [
        { label: '人工录入', value: 'manual' },
        { label: '购车订单', value: 'car_order' },
        { label: '保险保单', value: 'insurance_policy' },
        { label: '配件订单', value: 'accessory_order' },
        { label: '充电订单', value: 'charging_order' },
        { label: '上门维保订单', value: 'maintenance_order' },
        { label: '道路救援订单', value: 'rescue_order' }
      ],
      allocationLoading: false, allocations: [], allocationTotal: 0, allocationDateRange: [], allocationQuery: { pageNum: 1, pageSize: 20 },
      allocationSourceOptions: [{ label: '购车订单佣金', value: 'car_order_commission', aliases: ['car_order'] }, { label: '未识别来源', value: '__unclassified__' }],
      roleLevels: [{ label: '业务员', value: 'salesman' }, { label: '门店', value: 'store' }, { label: '业务主管', value: 'manager' }, { label: '省代', value: 'province' }, { label: '市代', value: 'city' }, { label: '区县代', value: 'district' }],
      allocationStatuses: [{ label: '待生效', value: 'pending' }, { label: '可结算', value: 'eligible' }, { label: '已入账', value: 'settled' }, { label: '已冲正', value: 'reversed' }],
      fixedCommissionLoading: false, fixedCommissionSaving: false,
      fixedCommissionForm: { fixedNewCarCommissionEnabled: true, salesmanDirectRewardYuan: 5000, storeDirectRewardYuan: 5000, storeAssistRewardYuan: 1000, managerRewardYuan: 1000, provinceCarDividendYuan: 500, cityCarDividendYuan: 500, districtCarDividendYuan: 500, managerTargetOrderCount: 3 },
      fixedCommissionRules: { salesmanDirectRewardYuan: [{ required: true, message: '请输入业务员直推金额', trigger: 'change' }], storeDirectRewardYuan: [{ required: true, message: '请输入门店自营金额', trigger: 'change' }], storeAssistRewardYuan: [{ required: true, message: '请输入门店协作金额', trigger: 'change' }], managerRewardYuan: [{ required: true, message: '请输入营销主管团队管理奖', trigger: 'change' }], provinceCarDividendYuan: [{ required: true, message: '请输入省代分红', trigger: 'change' }], cityCarDividendYuan: [{ required: true, message: '请输入市代分红', trigger: 'change' }], districtCarDividendYuan: [{ required: true, message: '请输入区县代分红', trigger: 'change' }], managerTargetOrderCount: [{ required: true, message: '请输入主管资格订单数', trigger: 'change' }] },
      storeOrganizationLoading: false, storeOrganizations: [], storeOrganizationOptions: [], storeOrganizationTotal: 0, storeOrganizationQuery: { pageNum: 1, pageSize: 20 },
      moveSalesmanDialogVisible: false, moveSalesmanSaving: false, moveSalesmanForm: { userId: undefined, salesmanName: '', storeId: undefined, reason: '' },
      moveSalesmanRules: { storeId: [{ required: true, message: '请选择目标门店', trigger: 'change' }], reason: [{ required: true, message: '请输入调整原因', trigger: 'blur' }] },
      dividendMonth: '', dividendPreview: null, dividendPreviewLoading: false, dividendLoading: false, dividendBatches: [], dividendTotal: 0, dividendQuery: { pageNum: 1, pageSize: 20 }, dividendDetailVisible: false, dividendDetail: {},
      closedMonthOptions: { disabledDate: date => date >= new Date(new Date().getFullYear(), new Date().getMonth(), 1) },
      settlementConfirmVisible: false, settlementConfirmSubmitting: false, settlementConfirmLoading: false, settlementConfirmForm: { id: null, grossAmountCents: 0, taxAdjustmentYuan: 0, taxAdjustmentReason: '' }, settlementTaxReview: { settlement: {}, page: { records: [], total: 0 }, grossAmountCents: 0, computedTaxCents: 0, finalTaxCents: 0, netAmountCents: 0, manuallyAdjustedCount: 0, unadjustedCount: 0, version: 0 }, settlementTaxItems: [], settlementTaxTotal: 0, settlementTaxPage: 1, settlementTaxPageSize: 20, settlementTaxDirty: {}, settlementTaxSaving: false, settlementDetailPage: 1, settlementDetailPageSize: 20, settlementDetailTotal: 0,
      taxLoading: false, taxRules: [], taxDialogVisible: false, taxSubmitting: false, taxForm: {},
      taxRulesForm: { roleLevel: [{ required: true, message: '请选择角色层级', trigger: 'change' }], incomeType: [{ required: true, message: '请输入收益类型', trigger: 'blur' }], taxRate: [{ required: true, message: '请输入税率', trigger: 'change' }], exemptionYuan: [{ required: true, message: '请输入免征额', trigger: 'change' }], effectiveFrom: [{ required: true, message: '请选择生效时间', trigger: 'change' }] }
    }
  },
  computed: { cards() { return [{ label: '全网营收', value: this.yuan(this.overview.totalRevenueYuan) }, { label: '现金支出', value: this.yuan(this.overview.cashExpenseYuan) }, { label: '现金净营收', value: this.yuan(this.overview.cashNetRevenueYuan) }, { label: '可结算', value: this.money(this.overview.availableAmountCents) }, { label: '结算中', value: this.money(this.overview.settlingAmountCents) }, { label: '待审核提现', value: this.overview.pendingWithdrawalCount || 0 }] }, profitSummaryCards() { const stats = this.profitStatistics || {}; return [{ label: '利润项', value: `${stats.itemCount || 0} 笔` }, { label: '收入合计', value: this.money(stats.revenueCents), tone: 'revenue' }, { label: '直接成本', value: this.money(stats.directCostCents), tone: 'cost' }, { label: '净利润', value: this.money(stats.netProfitCents), tone: 'profit' }, { label: '待补资料', value: `${stats.incompleteItemCount || 0} 笔`, tone: 'warning' }] }, selectedLedgerCount() { return Object.keys(this.selectedLedgerMap).length }, selectedLedgerSummary() { const total = Object.values(this.selectedLedgerMap).reduce((sum, item) => sum + Number(item.amountCents || 0), 0); return `已选择 ${this.selectedLedgerCount} 笔台账${this.selectedLedgerCount > 1 ? '（推荐奖励已自动成组）' : ''}，合计 ${this.money(total)}` }, settlementTaxDirtyCount() { return Object.keys(this.settlementTaxDirty).filter(key => this.settlementTaxDirty[key]).length } },
  created() { this.loadOverview(); this.loadLedgers(); this.syncRecordFromRoute() },
  watch: {
    '$route.query.withdrawalId'() { this.syncRecordFromRoute() },
    '$route.query.settlementId'() { this.syncRecordFromRoute() },
    '$route.query.tab'() { this.syncRecordFromRoute() }
  },
  methods: {
    money(value) { return `¥${((value || 0) / 100).toFixed(2)}` },
    yuan(value) { return `¥${Number(value || 0).toFixed(2)}` },
    yuanToCents(value) { return Math.round(Number(value || 0) * 100) },
    nullableYuanToCents(value) { return value === null || value === undefined || value === '' ? null : Math.round(Number(value) * 100) },
    percent(value) { return `${Number(value || 0).toFixed(2)}%` },
    formatCents(row, col, value) { return this.money(value) },
    formatType(row, col, value) { const labels = { commission: '常规佣金', delivery_service_fee: '交付服务费', monthly_dividend: '月度分红', platform_retained: '平台留存' }; return labels[value] || (value ? '其他账目' : '账目暂不可用') },
    formatStatus(row, col, value) { const item = this.statuses.find(s => s.value === value); return item ? item.label : '状态暂不可用' },
    sourceTypeLabel(row) {
      const labels = {
        car_order_commission: '购车订单佣金', car_order_salesman_reward: '业务员下单提成', car_order_service_fee: '购车交付服务费',
        accessory_order_commission: '配件订单佣金', charging_order_commission: '充电订单佣金', maintenance_order_commission: '维保订单佣金',
        rescue_order_commission: '道路救援佣金', insurance_policy_commission: '保险保单佣金', income_allocation: '订单收益归属',
        income_allocation_recovery: '订单收益追偿', monthly_agent_dividend: '月度代理分红', team_dividend_recovery: '团队分红追偿',
        settlement_tax: '结算扣税', manual_adjustment: '人工调账', manual_recovery: '人工追偿', commission_recovery: '佣金追偿抵扣',
        free_car_commission_recovery: '赠车订单佣金追偿'
      }
      const referralLabels = {
        car_order_bonus: '推荐下单奖励', car_delivery_bonus: '推荐交付奖励', store_sign_bonus: '荐店奖励',
        store_referral_10000: '荐店奖励', store_referral_30000: '荐店奖励', manager_bonus: '营销主管奖励',
        debt_recovery: '推荐奖励追偿', province_car_reward: '省级购车奖励', province_new_store_reward: '省级新店奖励',
        milestone_bonus: '推荐里程碑奖励', milestone_paid_installment_refund: '贷款推荐还款奖励', reverse: '推荐收益冲正'
      }
      if (!row) return '来源类型待补充'
      const context = row.sourceContext || {}
      const subtype = context.sourceSubtype || row.referralRewardType
      if (row.sourceType === 'referral_income') return referralLabels[subtype] || (context.relatedEntityType === 'store' ? '荐店奖励' : (row.sourceTypeLabel && row.sourceTypeLabel !== '其他来源' ? row.sourceTypeLabel : '推荐收益类型待补充'))
      if (row.sourceType === 'income_allocation' && labels[subtype]) return labels[subtype]
      if (row.sourceTypeLabel && row.sourceTypeLabel !== '其他来源') return row.sourceTypeLabel
      return labels[row.sourceType] || '来源类型待补充'
    },
    sourceBusinessTypeLabel(row) {
      if (!row) return '业务类型待补充'
      if (row.businessTypeLabel && row.businessTypeLabel !== '其他业务') return row.businessTypeLabel
      const bySource = {
        income_allocation: '订单收益归属', income_allocation_recovery: '订单收益追偿', monthly_agent_dividend: '月度分红',
        team_dividend_recovery: '团队分红追偿', settlement_tax: '结算扣税', manual_adjustment: '人工财务调整',
        manual_recovery: '人工财务追偿', commission_recovery: '佣金追偿', free_car_commission_recovery: '赠车订单佣金追偿'
      }
      const byBusiness = { new_car: '新车销售', used_car: '二手车', accessory: '配件', charging: '充电', after_sale: '售后服务', insurance: '保险', referral: '推荐奖励', tax_withholding: '结算扣税' }
      return bySource[row.sourceType] || byBusiness[row.businessType] || (row.businessType ? `业务类型待补充（${row.businessType}）` : '业务类型待补充')
    },
    sourceSummary(row) {
      if (!row) return '来源编号缺失'
      const context = row.sourceContext || {}
      if (row.sourceType === 'monthly_agent_dividend' && context.periodMonth && context.dividendBatchNo) return `${context.periodMonth} 分红批次：${context.dividendBatchNo}`
      const businessNo = context.orderNo || context.storeName || context.policyNo || context.settlementNo || context.dividendBatchNo || context.targetLedgerNo || context.businessNo || row.displayBusinessNo || row.sourceNo
      let missingText = ''
      if (context.relatedRecordExists === false) {
        const entityLabels = { order: '关联订单', store: '关联门店', policy: '关联保单', settlement: '关联结算单', dividend_batch: '关联分红批次', ledger: '目标台账' }
        missingText = `${entityLabels[context.relatedEntityType] || '关联业务记录'}不存在`
      } else if (context.sourceRecordExists === false) {
        missingText = '关联来源记录不存在'
      }
      if (missingText) return businessNo ? `${missingText}：${businessNo}` : `${missingText}（来源记录ID ${row.sourceId || '-'}）`
      return businessNo || (row.sourceId ? `来源记录ID ${row.sourceId}` : '来源编号缺失')
    },
    sourceBusinessNo(row) {
      if (!row) return ''
      const context = row.sourceContext || {}
      return row.displayBusinessNo || context.orderNo || context.storeName || context.policyNo || context.settlementNo || context.dividendBatchNo || context.targetLedgerNo || context.businessNo || row.sourceNo || ''
    },
    sourceNumberUnavailableText(row) {
      return row && row.sourceId ? `业务编号缺失（来源记录ID ${row.sourceId}）` : '来源编号缺失'
    },
    sourceBusinessNoLabel(row) {
      if (row && row.displayBusinessNoLabel) return row.displayBusinessNoLabel
      const context = row && row.sourceContext || {}
      const labels = { order: '订单号', store: '门店名称', policy: '保单号', settlement: '结算单号', dividend_batch: '分红批次号', ledger: '目标台账号' }
      if (context.orderNo) return '订单号'
      if (context.storeName) return '门店名称'
      if (context.policyNo) return '保单号'
      if (context.settlementNo) return '结算单号'
      if (context.dividendBatchNo) return '分红批次号'
      if (context.targetLedgerNo) return '目标台账号'
      return labels[context.relatedEntityType] || '来源业务号'
    },
    allocationSourceBusinessLabel(row) { const sourceType = row && row.sourceType; const option = this.allocationSourceOptions.find(item => item.value !== '__unclassified__' && (item.value === sourceType || (item.aliases || []).includes(sourceType))); return option ? option.label : this.allocationSourceOptions.find(item => item.value === '__unclassified__').label },
    allocationActivationBlockerText(row) {
      const labels = {
        UNSUPPORTED_SOURCE_TYPE: '来源业务暂不支持此生效入口',
        UNSUPPORTED_SETTLEMENT_MODE: '当前不是逐单结算归属',
        UNSUPPORTED_VISIBILITY_SCOPE: '收益归属范围不支持当前入口',
        UNSUPPORTED_BENEFICIARY_LEVEL: '受益层级不支持当前入口',
        LEDGER_ALREADY_LINKED: '已关联收益台账，需核查状态一致性',
        BATCH_ALREADY_LINKED: '已关联分红批次，需核查状态一致性',
        INVALID_AMOUNT: '结算金额缺失或不是正数',
        ATTRIBUTION_SNAPSHOT_MISSING: '缺少下单时的收益归属快照',
        ORDER_ID_MISSING: '缺少来源订单编号',
        ORDER_NOT_FOUND: '来源订单不存在',
        ORDER_CANCELLED: '订单已取消',
        ORDER_NOT_COMPLETED: '订单尚未完成',
        CONTRACT_NOT_SIGNED: '购车合同尚未签署',
        FINAL_PAYMENT_NOT_PAID: '购车尾款尚未支付',
        VEHICLE_NOT_DELIVERED: '车辆尚未交付',
        COMMISSION_DISABLED: '该订单不符合计佣资格',
        RECONCILIATION_DID_NOT_ADVANCE: '条件已满足但重算未推进，请联系财务核查'
      }
      const codes = row && Array.isArray(row.activationBlockerCodes) ? row.activationBlockerCodes : []
      if (codes.length) return codes.map(code => labels[code] || code).join('；')
      return row && row.canActivateImmediately ? '生效条件已满足，可重新校验' : '阻塞原因暂不可用，请联系财务核查'
    },

    formatProfitCategory(row, col, value) { const item = this.profitCategories.find(s => s.value === value); return item ? item.label : value },
    profitSourceTypeOptions() {
      const currentSourceType = this.profitForm && this.profitForm.sourceType
      if (!currentSourceType || this.profitSourceTypes.some(item => item.value === currentSourceType)) return this.profitSourceTypes
      // 历史草稿可能带有当前选项表未覆盖的来源编码；保留原值供保存时回传，但界面统一显示中文兜底文案。
      return [...this.profitSourceTypes, { label: '其他历史来源', value: currentSourceType }]
    },
    profitStatusLabel(value) { return value === 'confirmed' ? '已确认' : value === 'reversed' ? '已冲正' : '资料不完整' },
    formatRoleLevel(row, col, value) { const item = this.roleLevels.find(s => s.value === value); return value === 'all' ? '全部角色' : item ? item.label : value },
    formatAllocationStatus(row, col, value) { const item = this.allocationStatuses.find(s => s.value === value); return item ? item.label : value },
    formatBenefitType(row, col, value) {
      const labels = {
        salesman_direct: '业务员直推',
        store_direct: '门店自营',
        store_assist: '门店协作',
        store_fulfillment: '门店履约',
        manager: '主管管理奖',
        region_dividend: '区域分红',
        store_milestone: '门店里程碑',
        salesman_direct_recovery: '业务员直推追偿',
        store_direct_recovery: '门店自营追偿',
        store_assist_recovery: '门店协作追偿',
        store_fulfillment_recovery: '门店履约追偿',
        manager_recovery: '主管管理奖追偿',
        region_dividend_recovery: '区域分红追偿',
        store_milestone_recovery: '门店里程碑追偿'
      }
      return labels[value] || (value ? '其他收益' : '收益类型暂不可用')
    },
    settlementStatusLabel(value) { return { draft: '待复核', confirmed: '待入账', paid: '已入账', cancelled: '已取消' }[value] || '状态暂不可用' },
    withdrawalStatusMeta(value) { return this.withdrawalStatuses.find(item => item.value === value) || { label: value || '未知', type: 'info' } },
    paymentChannelLabel(value) { const item = this.paymentChannels.find(channel => channel.value === value); return item ? item.label : value || '-' },
    loadOverview() { getFinanceOverview().then(res => { this.overview = res.data || {} }) },
    loadLedgers() { this.clearLedgerSelection(); this.sourceDetailCache = {}; this.sourceDetail = {}; this.sourceTechnicalTraceActive = []; this.sourceDetailVisible = false; this.loading = true; listFinanceLedgers(this.query).then(res => { const page = res.data || {}; this.ledgers = page.records || []; this.total = Number(page.total || 0) }).finally(() => { this.loading = false }) },
    openLedgerSourceDetail(row) { if (!row || !row.id) return; this.sourceTechnicalTraceActive = []; const cached = this.sourceDetailCache[row.id]; if (cached) { this.sourceDetail = cached; this.sourceDetailVisible = true; return } this.sourceDetail = {}; this.sourceDetailVisible = true; this.sourceDetailLoading = true; getFinanceLedgerSourceDetail(row.id).then(res => { const detail = res.data || {}; this.$set(this.sourceDetailCache, row.id, detail); this.sourceDetail = detail }).catch(() => { this.sourceDetailVisible = false; this.$modal.msgError('来源详情加载失败，请稍后重试') }).finally(() => { this.sourceDetailLoading = false }) },
    copySourceBusinessNo() { const value = this.sourceBusinessNo(this.sourceDetail); if (!value) return; const done = () => this.$modal.msgSuccess('业务编号已复制'); if (navigator.clipboard && window.isSecureContext) { navigator.clipboard.writeText(value).then(done).catch(() => this.fallbackCopy(value, done)) } else { this.fallbackCopy(value, done) } },
    fallbackCopy(value, done) { const input = document.createElement('textarea'); input.value = value; input.setAttribute('readonly', 'readonly'); input.style.position = 'fixed'; input.style.opacity = '0'; document.body.appendChild(input); input.select(); try { document.execCommand('copy'); done() } finally { document.body.removeChild(input) } },
    openSourceBusiness() { const detail = this.sourceDetail || {}; if (!detail.sourceRouteName) { this.$modal.msgError('暂无可用业务记录'); return }; const query = Object.keys(detail.sourceRouteQuery || {}).reduce((result, key) => { const value = detail.sourceRouteQuery[key]; if (value !== null && value !== undefined && value !== '') result[key] = String(value); return result }, {}); this.sourceDetailVisible = false; this.$router.push({ name: detail.sourceRouteName, query }).catch(() => { this.$modal.msgError('业务记录页面打开失败，请检查菜单权限') }) },
    loadSettlements() { this.settlementLoading = true; listFinanceSettlements(this.settlementQuery).then(res => { const page = res.data || {}; this.settlements = page.records || []; this.settlementTotal = Number(page.total || 0); const id = Number(this.$route.query.settlementId); if (this.activeTab === 'settlement' && Number.isSafeInteger(id) && id > 0) this.openSettlementDetail({ id }) }).finally(() => { this.settlementLoading = false }) },
    loadProfits() { this.profitLoading = true; Promise.all([listProfitItems(this.profitQuery), getProfitStatistics(this.profitQuery)]).then(([items, statistics]) => { const page = items.data || {}; this.profits = page.records || []; this.profitTotal = Number(page.total || 0); this.profitStatistics = statistics.data || {} }).finally(() => { this.profitLoading = false }) },
    profitDisplay(row) { return row.netProfitCents === null || row.netProfitCents === undefined ? '待补录' : this.money(row.netProfitCents) },
    showVehicleProfit() {
      const orderId = Number(this.profitQuery.carOrderId)
      if (!Number.isSafeInteger(orderId) || orderId <= 0) return this.$modal.msgError('请先输入有效的购车订单ID')
      this.vehicleProfit = { carOrderId: orderId, items: [] }
      this.vehicleProfitVisible = true
      this.vehicleProfitLoading = true
      getVehicleProfit(orderId).then(res => { this.vehicleProfit = res.data || { carOrderId: orderId, items: [] } }).finally(() => { this.vehicleProfitLoading = false })
    },
    loadAllocations() { this.allocationLoading = true; const selectedSource = this.allocationQuery.sourceType; const query = { ...this.allocationQuery, sourceType: selectedSource === '__unclassified__' ? undefined : selectedSource, unclassifiedSource: selectedSource === '__unclassified__', beginTime: this.allocationDateRange[0], endTime: this.allocationDateRange[1] }; listIncomeAllocations(query).then(res => { const page = res.data || {}; this.allocations = page.records || []; this.allocationTotal = Number(page.total || 0) }).finally(() => { this.allocationLoading = false }) },
    activatePendingAllocation(row) {
      if (!row || !row.canActivateImmediately) return this.$modal.msgError(this.allocationActivationBlockerText(row || {}))
      this.$confirm(`将重新校验订单 ${row.orderNo || row.orderId}。只有合同签署、尾款支付、车辆交付和订单完成条件均满足时才会生效，不会跳过业务校验。`, '确认校验并立即生效', { type: 'warning', closeOnClickModal: false })
        .then(() => activatePendingIncomeAllocation(row.id))
        .then(res => {
          const updated = res.data || {}
          if (updated.allocationStatus === 'pending') {
            this.$modal.msgError(this.allocationActivationBlockerText(updated))
          } else if (updated.allocationStatus === 'eligible' && updated.ledgerId) {
            this.$modal.msgSuccess('收益归属已生效并关联台账')
          } else {
            this.$modal.msgInfo('收益归属状态已变化，列表已刷新')
          }
          this.loadAllocations()
        })
        .catch(() => {})
    },
    loadDividendBatches() { this.dividendLoading = true; listDividendBatches(this.dividendQuery).then(res => { const page = res.data || {}; this.dividendBatches = page.records || []; this.dividendTotal = Number(page.total || 0) }).finally(() => { this.dividendLoading = false }) },
    loadTaxRules() { this.taxLoading = true; listTaxRules().then(res => { this.taxRules = res.data || [] }).finally(() => { this.taxLoading = false }) },
    loadFixedCommission() { this.fixedCommissionLoading = true; getFixedCommissionRule().then(res => { const rule = res.data || {}; this.fixedCommissionForm = { ...this.fixedCommissionForm, ...rule, fixedNewCarCommissionEnabled: rule.fixedNewCarCommissionEnabled !== false, salesmanDirectRewardYuan: Number(rule.salesmanDirectRewardCents || 0) / 100, storeDirectRewardYuan: Number(rule.storeDirectRewardCents || 0) / 100, storeAssistRewardYuan: Number(rule.storeAssistRewardCents || 0) / 100, managerRewardYuan: Number(rule.managerRewardCents || 0) / 100, provinceCarDividendYuan: Number(rule.provinceCarDividendCents || 0) / 100, cityCarDividendYuan: Number(rule.cityCarDividendCents || 0) / 100, districtCarDividendYuan: Number(rule.districtCarDividendCents || 0) / 100 } }).finally(() => { this.fixedCommissionLoading = false }) },
    saveFixedCommission() { this.$refs.fixedCommissionForm.validate(valid => { if (!valid || this.fixedCommissionSaving) return; this.fixedCommissionSaving = true; const form = this.fixedCommissionForm; const data = { fixedNewCarCommissionEnabled: true, salesmanDirectRewardCents: this.yuanToCents(form.salesmanDirectRewardYuan), storeDirectRewardCents: this.yuanToCents(form.storeDirectRewardYuan), storeAssistRewardCents: this.yuanToCents(form.storeAssistRewardYuan), managerRewardCents: this.yuanToCents(form.managerRewardYuan), provinceCarDividendCents: this.yuanToCents(form.provinceCarDividendYuan), cityCarDividendCents: this.yuanToCents(form.cityCarDividendYuan), districtCarDividendCents: this.yuanToCents(form.districtCarDividendYuan), managerTargetOrderCount: Number(form.managerTargetOrderCount) }; updateFixedCommissionRule(data).then(() => { this.$modal.msgSuccess('固定分佣已保存，仅影响新订单'); this.loadFixedCommission() }).finally(() => { this.fixedCommissionSaving = false }) }) },
    loadStoreOrganizations() { this.storeOrganizationLoading = true; listStoreOrganizations(this.storeOrganizationQuery).then(res => { const page = res.data || {}; this.storeOrganizations = page.records || []; this.storeOrganizationTotal = Number(page.total || 0) }).finally(() => { this.storeOrganizationLoading = false }) },
    openMoveSalesman(store, salesman) { this.moveSalesmanForm = { userId: salesman.userId, salesmanName: salesman.realName || salesman.username, storeId: store.storeId, reason: '' }; this.moveSalesmanDialogVisible = true; listStoreOrganizationOptions().then(res => { this.storeOrganizationOptions = res.data || [] }).finally(() => { this.$nextTick(() => this.$refs.moveSalesmanForm && this.$refs.moveSalesmanForm.clearValidate()) }) },
    saveMoveSalesman() { this.$refs.moveSalesmanForm.validate(valid => { if (!valid || this.moveSalesmanSaving) return; this.moveSalesmanSaving = true; const form = this.moveSalesmanForm; moveStoreSalesman(form.userId, { storeId: form.storeId, reason: form.reason }).then(() => { this.$modal.msgSuccess('业务员门店归属已更新，仅影响新订单'); this.moveSalesmanDialogVisible = false; this.loadStoreOrganizations() }).finally(() => { this.moveSalesmanSaving = false }) }) },
    openProfitDialog(row) {
      this.profitForm = row ? { ...row, revenueYuan: row.revenueCents === null || row.revenueCents === undefined ? null : Number(row.revenueCents) / 100, costYuan: row.costCents === null || row.costCents === undefined ? null : Number(row.costCents) / 100, marginBaseYuan: row.marginBaseCents === null || row.marginBaseCents === undefined ? null : Number(row.marginBaseCents) / 100 } : { category: 'manual_adjustment', sourceType: 'manual', revenueYuan: 0, costYuan: null, marginBaseYuan: 0, occurredTime: this.parseTime(new Date(), '{y}-{m}-{d} {h}:{i}:{s}'), remark: '' }
      this.profitDialogVisible = true
      this.$nextTick(() => this.$refs.profitForm && this.$refs.profitForm.clearValidate())
    },
    submitProfit() { this.$refs.profitForm.validate(valid => { if (!valid || this.profitSubmitting) return; this.profitSubmitting = true; const data = { ...this.profitForm, revenueCents: this.yuanToCents(this.profitForm.revenueYuan), costCents: this.nullableYuanToCents(this.profitForm.costYuan), marginBaseCents: this.yuanToCents(this.profitForm.marginBaseYuan) }; delete data.revenueYuan; delete data.costYuan; delete data.marginBaseYuan; saveProfitItem(data).then(() => { this.$modal.msgSuccess('利润草稿已保存'); this.profitDialogVisible = false; this.loadProfits() }).finally(() => { this.profitSubmitting = false }) }) },
    promptReason(title, message, submit) { this.$prompt(message, title, { confirmButtonText: '确认', cancelButtonText: '取消', inputType: 'textarea', inputPlaceholder: '请输入操作原因', closeOnClickModal: false, inputValidator: value => { const reason = (value || '').trim(); if (!reason) return '操作原因不能为空'; if (reason.length > 500) return '操作原因不能超过500个字符'; return true } }).then(({ value }) => submit(value.trim())).catch(() => {}) },
    confirmProfit(row) { this.promptReason('确认利润明细', `确认后不可直接覆盖 ${row.sourceNo || row.id}，请填写确认依据。`, reason => confirmProfitItem(row.id, { reason }).then(() => { this.$modal.msgSuccess('利润明细已确认'); this.loadProfits() })) },
    reverseProfit(row) { this.promptReason('冲正利润明细', `冲正会保留原始记录 ${row.sourceNo || row.id}，请填写冲正原因。`, reason => reverseProfitItem(row.id, { reason }).then(() => { this.$modal.msgSuccess('利润明细已冲正'); this.loadProfits() })) },
    previewDividend() { if (!this.dividendMonth) return this.$modal.msgError('请选择已结束月份'); this.dividendPreviewLoading = true; previewDividendBatch({ periodMonth: `${this.dividendMonth}-01` }).then(res => { this.dividendPreview = res.data || null }).finally(() => { this.dividendPreviewLoading = false }) },
    createDividend() { this.$confirm(`确认按 ${this.dividendMonth} 的预览结果创建分红批次？`, '创建月度分红批次', { type: 'warning', closeOnClickModal: false }).then(() => createDividendBatch({ periodMonth: `${this.dividendMonth}-01` })).then(() => { this.$modal.msgSuccess('分红批次已创建'); this.dividendPreview = null; this.loadDividendBatches() }).catch(() => {}) },
    showDividendDetail(row) { getDividendBatch(row.id).then(res => { this.dividendDetail = res.data || {}; this.dividendDetailVisible = true }) },
    reloadDividendDetail() { if (this.dividendDetail.id) this.showDividendDetail({ id: this.dividendDetail.id }) },
    excludeDividendRow(row) { this.promptReason('排除异常归属', `排除订单 ${row.orderNo || row.orderId} 后将保留底层记录，但不参与本批次封账。`, reason => excludeDividendAllocation(row.id, { reason }).then(() => { this.$modal.msgSuccess('异常归属已排除'); this.reloadDividendDetail(); this.loadDividendBatches() })) },
    adjustDividendTax(item) { this.$prompt(`当前税额修正 ${this.money(item.taxAdjustmentCents)}，请输入新的修正金额（元；正数补扣，负数减扣）。`, '调整月度分红税额', { confirmButtonText: '下一步', cancelButtonText: '取消', inputPattern: /^-?\d+(\.\d{1,2})?$/, inputErrorMessage: '请输入最多两位小数的金额', closeOnClickModal: false }).then(({ value }) => { const taxAdjustmentCents = this.yuanToCents(value); this.promptReason('填写调税原因', '税额修正属于高风险操作，请填写核税依据。', reason => adjustDividendBatchItemTax(item.id, { taxAdjustmentCents, reason }).then(() => { this.$modal.msgSuccess('税额修正已保存'); this.reloadDividendDetail() })) }).catch(() => {}) },
    settleDividend(row) { this.$confirm(`封账后将自动核税，并向每位代理生成一条税后月度可提现记录。确认入账批次 ${row.batchNo}？`, '月度分红封账', { type: 'warning', closeOnClickModal: false }).then(() => settleDividendBatch(row.id, { remark: '财务月度分红封账入账' })).then(() => { this.$modal.msgSuccess('月度分红已入账'); this.loadDividendBatches() }).catch(() => {}) },
    openTaxDialog(row) { this.taxForm = row ? { ...row, exemptionYuan: Number(row.exemptionCents || 0) / 100 } : { roleLevel: 'all', incomeType: 'all', taxRate: 0, exemptionYuan: 0, effectiveFrom: this.parseTime(new Date(), '{y}-{m}-{d} {h}:{i}:{s}'), enabled: true, remark: '' }; this.taxDialogVisible = true; this.$nextTick(() => this.$refs.taxForm && this.$refs.taxForm.clearValidate()) },
    submitTaxRule() { this.$refs.taxForm.validate(valid => { if (!valid || this.taxSubmitting) return; this.taxSubmitting = true; const data = { ...this.taxForm, exemptionCents: this.yuanToCents(this.taxForm.exemptionYuan) }; delete data.exemptionYuan; saveTaxRule(data).then(() => { this.$modal.msgSuccess('核税规则已保存'); this.taxDialogVisible = false; this.loadTaxRules() }).finally(() => { this.taxSubmitting = false }) }) },
    openSettlementConfirm(row) { this.settlementConfirmForm = { id: row.id, grossAmountCents: row.totalAmountCents, taxAdjustmentYuan: 0, taxAdjustmentReason: '' }; this.settlementTaxReview = { settlement: {}, page: { records: [], total: 0 }, grossAmountCents: 0, computedTaxCents: 0, finalTaxCents: 0, netAmountCents: 0, manuallyAdjustedCount: 0, unadjustedCount: 0, version: 0 }; this.settlementTaxItems = []; this.settlementTaxDirty = {}; this.settlementTaxPage = 1; this.settlementConfirmVisible = true; this.loadSettlementTaxReview() },
    loadSettlementTaxReview() { const id = this.settlementConfirmForm.id; if (!id) return; this.settlementConfirmLoading = true; getFinanceSettlementTaxReview(id, { pageNum: this.settlementTaxPage, pageSize: this.settlementTaxPageSize }).then(res => { const data = res.data || {}; this.settlementTaxReview = { ...data, _serverFinalTaxCents: Number(data.finalTaxCents || 0) }; this.settlementTaxItems = ((data.page || {}).records || []).map(item => ({ ...item, taxAmountYuan: Number(item.taxAmountCents || 0) / 100, _originalTaxAmountCents: Number(item.taxAmountCents || 0) })); this.settlementTaxTotal = Number((data.page || {}).total || 0); this.settlementTaxDirty = {}; }).finally(() => { this.settlementConfirmLoading = false }) },
    settlementTaxChanged(row) { const max = Math.max(0, Number(row.grossAmountCents || 0)); const tax = Math.min(max, Math.max(0, this.yuanToCents(row.taxAmountYuan))); this.$set(row, 'taxAmountCents', tax); this.$set(row, 'taxAmountYuan', tax / 100); this.$set(row, 'netAmountCents', Number(row.grossAmountCents || 0) - tax); this.$set(this.settlementTaxDirty, row.ledgerId, tax !== row._originalTaxAmountCents); const pageDelta = this.settlementTaxItems.reduce((sum, item) => sum + Number(item.taxAmountCents || 0) - Number(item._originalTaxAmountCents || 0), 0); this.$set(this.settlementTaxReview, 'finalTaxCents', Number(this.settlementTaxReview._serverFinalTaxCents || 0) + pageDelta); this.$set(this.settlementTaxReview, 'netAmountCents', Number(this.settlementTaxReview.grossAmountCents || 0) - Number(this.settlementTaxReview.finalTaxCents || 0)) },
    saveSettlementTaxPage() { const ids = Object.keys(this.settlementTaxDirty).filter(id => this.settlementTaxDirty[id]).map(Number); if (!ids.length) return this.$modal.msgInfo('当前页没有待保存修改'); const reason = (this.settlementConfirmForm.taxAdjustmentReason || '').trim(); const items = this.settlementTaxItems.filter(item => ids.includes(Number(item.ledgerId))).map(item => ({ ledgerId: item.ledgerId, taxAmountCents: Number(item.taxAmountCents || 0) })); this.settlementTaxSaving = true; saveFinanceSettlementTaxReview(this.settlementConfirmForm.id, { version: this.settlementTaxReview.version, reason, items }).then(res => { this.$modal.msgSuccess('当前页核税已保存'); this.settlementTaxReview = res.data || this.settlementTaxReview; this.settlementConfirmForm.taxAdjustmentReason = ''; this.loadSettlementTaxReview() }).finally(() => { this.settlementTaxSaving = false }) },
    submitSettlementConfirm() { const form = this.settlementConfirmForm; if (Object.keys(this.settlementTaxDirty).some(key => this.settlementTaxDirty[key])) return this.$modal.msgError('请先保存当前页修改'); this.settlementConfirmSubmitting = true; auditFinanceSettlement(form.id, { action: 'confirm', taxAdjustmentCents: 0 }).then(() => { this.$modal.msgSuccess('核税复核完成'); this.settlementConfirmVisible = false; this.refresh(); this.loadSettlements() }).finally(() => { this.settlementConfirmSubmitting = false }) },
    loadWithdrawals() { this.withdrawalLoading = true; listFinanceWithdrawals(this.withdrawalQuery).then(res => { const page = res.data || {}; this.withdrawals = page.records || []; this.withdrawalTotal = Number(page.total || 0) }).finally(() => { this.withdrawalLoading = false }) },
    handleWithdrawalQuery() { this.withdrawalQuery.pageNum = 1; this.loadWithdrawals() },
    resetWithdrawalQuery() { this.$refs.withdrawalQueryForm && this.$refs.withdrawalQueryForm.resetFields(); this.withdrawalQuery = { pageNum: 1, pageSize: 20, id: undefined, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }; this.loadWithdrawals() },
    syncRecordFromRoute() {
      const tab = this.$route.query.tab
      const settlementId = Number(this.$route.query.settlementId)
      const withdrawalId = Number(this.$route.query.withdrawalId)
      if (tab === 'settlement' && Number.isSafeInteger(settlementId) && settlementId > 0) {
        this.activeTab = 'settlement'
        const routeKey = `settlement:${settlementId}`
        // 路由参数可能由多个 watcher 分别触发；同一结算单只允许自动打开一次，避免重复请求详情。
        if (this.settlementRouteKey !== routeKey) { this.settlementRouteKey = routeKey; this.loadSettlements() }
        return
      }
      this.settlementRouteKey = ''
      if (tab === 'withdrawal' && Number.isSafeInteger(withdrawalId) && withdrawalId > 0) { this.activeTab = 'withdrawal'; this.withdrawalQuery = { pageNum: 1, pageSize: 20, id: withdrawalId, withdrawalNo: undefined, applicantName: undefined, auditStatus: undefined }; this.loadWithdrawals(); this.openWithdrawalDetail({ id: withdrawalId }) }
    },
    loadCurrentTab() { const loaders = { settlement: this.loadSettlements, withdrawal: this.loadWithdrawals, profit: this.loadProfits, allocation: this.loadAllocations, fixedCommission: this.loadFixedCommission, storeOrganization: this.loadStoreOrganizations, legacyDividend: this.loadDividendBatches, tax: this.loadTaxRules }; const loader = loaders[this.activeTab]; if (loader) loader.call(this) },
    searchLedgers() { this.query.pageNum = 1; this.loadLedgers() },
    switchLedgerType() { this.query.ledgerType = this.ledgerTypeTab; this.query.commissionCategory = undefined; this.query.pageNum = 1; this.loadLedgers() },
    reset() { this.query = { pageNum: 1, pageSize: 20, ledgerNo: undefined, beneficiaryName: undefined, ledgerType: this.ledgerTypeTab, commissionCategory: undefined }; this.loadLedgers() },
    handleSettlementQuery() { this.settlementQuery.pageNum = 1; this.loadSettlements() },
    resetSettlementQuery() { this.settlementQuery = { pageNum: 1, pageSize: 20, ledgerType: undefined }; this.loadSettlements() },
    ledgerSelectable(row) { return !(row.referralSettlementGroupKey && row.ledgerStatus === 'available' && row.referralSettlementGroupComplete === false) },
    handleLedgerSelectionChange(selection) {
      const visibleIds = new Set(this.ledgers.map(row => row.id))
      visibleIds.forEach(id => { this.$delete(this.selectedLedgerMap, id) })
      selection.forEach(row => { this.$set(this.selectedLedgerMap, row.id, row) })
      this.selected = this.ledgers.filter(row => this.selectedLedgerMap[row.id])
    },
    handleLedgerSelect(selection, row) {
      if (!row.referralSettlementGroupKey || row.ledgerStatus !== 'available') return
      const checked = selection.some(item => item.id === row.id)
      if (!row.referralSettlementGroupComplete) {
        if (checked) {
          this.$nextTick(() => this.$refs.ledgerTable.toggleRowSelection(row, false))
          this.$modal.msgError(row.referralSettlementGroupBlockReason || '需等待同订单下单奖励与交付奖励同时可结算')
        }
        return
      }
      const paired = row.pairedLedgerId && this.ledgers.find(item => item.id === row.pairedLedgerId)
      if (paired) this.$nextTick(() => this.$refs.ledgerTable.toggleRowSelection(paired, checked))
      if (row.pairedLedgerId) {
        if (checked) this.$set(this.selectedLedgerMap, row.pairedLedgerId, paired || { id: row.pairedLedgerId, amountCents: row.pairedLedgerAmountCents, ledgerStatus: 'available' })
        else this.$delete(this.selectedLedgerMap, row.pairedLedgerId)
      }
      if (!checked) this.$delete(this.selectedLedgerMap, row.id)
      this.selected = this.ledgers.filter(item => this.selectedLedgerMap[item.id])
    },
    clearLedgerSelection() { this.selected = []; this.selectedLedgerMap = {}; if (this.$refs.ledgerTable) this.$refs.ledgerTable.clearSelection() },
    navigateResolution(result, successText) { const data = result.data || {}; const id = Number(data.recordId); if (!Number.isSafeInteger(id) || id <= 0) return this.$modal.msgError('财务记录定位失败，请刷新后重试'); if (data.action === 'created') this.$modal.msgSuccess(successText); const tab = data.recordType === 'settlement' ? 'settlement' : 'withdrawal'; const query = tab === 'settlement' ? { tab, settlementId: String(id) } : { tab, withdrawalId: String(id) }; this.activeTab = tab; this.$router.push({ query }).then(() => { if (tab === 'withdrawal') this.openWithdrawalDetail({ id }) }).catch(() => { tab === 'settlement' ? this.openSettlementDetail({ id }) : this.openWithdrawalDetail({ id }) }) },
    createSettlement() { const rows = Object.values(this.selectedLedgerMap); if (!rows.length) return; ensureFinanceSettlement({ ledgerIds: rows.map(item => item.id) }).then(res => { this.navigateResolution(res, '结算单已创建'); this.refresh() }) },
    createWithdrawal() { const rows = this.selected; if (!rows.length) return; if (new Set(rows.map(item => item.beneficiaryUserId)).size !== 1) return this.$modal.msgError('提现只能选择同一申请人的台账'); ensureFinanceWithdrawal({ applicantUserId: rows[0].beneficiaryUserId, applyAmountCents: rows.reduce((sum, item) => sum + Number(item.amountCents || 0), 0), ledgerIds: rows.map(item => item.id) }).then(res => { this.navigateResolution(res, '提现申请已创建'); this.refresh() }) },
    openSettlementDetail(row) { const id = Number(row && row.id); if (!Number.isSafeInteger(id) || id <= 0) return; if (this.settlementDetailLoading && this.settlementDetailRequestId === id) return; this.settlementDetailRequestId = id; this.settlementDetail = {}; this.settlementDetailPage = 1; this.settlementDetailVisible = true; this.settlementDetailLoading = true; getFinanceSettlementDetail(id).then(res => { this.settlementDetail = res.data || {}; return getFinanceSettlementTaxReview(id, { pageNum: this.settlementDetailPage, pageSize: this.settlementDetailPageSize }) }).then(res => { const review = res.data || {}; this.settlementDetail = { ...this.settlementDetail, settlement: review.settlement || this.settlementDetail.settlement, ledgers: ((review.page || {}).records || []).map(item => ({ ...item, id: item.ledgerId, amountCents: item.grossAmountCents })) }; this.settlementDetailTotal = Number((review.page || {}).total || 0) }).finally(() => { if (this.settlementDetailRequestId === id) { this.settlementDetailRequestId = null; this.settlementDetailLoading = false } }) },
    loadSettlementDetailPage() { const id = Number(this.settlementDetail && this.settlementDetail.recordId); if (!id) return; this.settlementDetailLoading = true; getFinanceSettlementTaxReview(id, { pageNum: this.settlementDetailPage, pageSize: this.settlementDetailPageSize }).then(res => { const review = res.data || {}; this.settlementDetail = { ...this.settlementDetail, settlement: review.settlement || this.settlementDetail.settlement, ledgers: ((review.page || {}).records || []).map(item => ({ ...item, id: item.ledgerId, amountCents: item.grossAmountCents })) }; this.settlementDetailTotal = Number((review.page || {}).total || 0) }).finally(() => { this.settlementDetailLoading = false }) },
    openSettlementLedgerDetail(row) { this.openLedgerSourceDetail({ id: row && row.ledgerId }) },
    openWithdrawalDetail(row) { const id = Number(row && row.id); if (!Number.isSafeInteger(id) || id <= 0) return; this.withdrawalDetailVisible = true; this.withdrawalDetailLoading = true; getFinanceWithdrawalDetail(id).then(res => { this.withdrawalDetail = res.data || {} }).finally(() => { this.withdrawalDetailLoading = false }) },
    auditSettlement(row, action) {
      if (action === 'pay') {
        this.$confirm(`确认将结算单 ${row.settlementNo} 的税后金额 ${this.money(row.netAmountCents)} 转入可提现账户？`, '确认结算入账', { confirmButtonText: '确认入账', cancelButtonText: '取消', type: 'warning', closeOnClickModal: false }).then(() => auditFinanceSettlement(row.id, { action })).then(() => { this.$modal.msgSuccess('收益已进入可提现账户'); this.refresh(); this.loadSettlements() }).catch(() => {})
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
    isOnlinePayoutChannel(row) { return ['alipay_transfer', 'wechat_transfer'].includes(row.payoutChannel) },
    payoutChannelLabel(channel) { return ({ alipay_transfer: '支付宝转账', wechat_transfer: '微信转账', bank_card: '银行卡人工打款' })[channel] || '银行卡人工打款' },
    payoutStateLabel(row) {
      if (row.payoutEnvironment === 'mock') return ({ success: row.payoutBusinessSettled ? '模拟成功（无真实到账）' : '模拟成功，待核销', waiting_user_confirm: '模拟待确认', failed: '模拟失败', closed: '模拟关闭', unknown: '模拟结果未知', processing: '模拟处理中', not_started: '待财务模拟打款', queued: '模拟已授权，待发起', canceling: '模拟撤销中' })[row.payoutStatus] || '模拟出款'
      if (row.onlinePayout && row.payoutStatus === 'success' && !row.payoutBusinessSettled) return '渠道成功，待核销'
      return ({ not_started: '待财务打款', queued: '已授权，待发起', submitting: '正在发起', processing: '渠道处理中', waiting_user_confirm: '待用户确认收款', unknown: '结果待核实，请查单', canceling: '撤销处理中', success: '已到账', failed: '渠道失败', closed: '已关闭' })[row.payoutStatus] || '-'
    },
    async handleOnlinePayout(row, action) {
      if (this.payoutBusy[row.id]) return
      this.$set(this.payoutBusy, row.id, true)
      try {
        if (action === 'start') {
          await this.$confirm(`确认向申请人发起 ${this.money(row.applyAmountCents)} 元${this.payoutChannelLabel(row.payoutChannel)}？申请单：${row.withdrawalNo}。`, '确认在线打款', { type: 'warning', confirmButtonText: '发起打款', cancelButtonText: '取消', closeOnClickModal: false })
        } else if (action === 'cancel') {
          await this.$confirm('提交撤销后仍需查询最终结果；撤销处理中会继续冻结金额。', '申请撤销出款', { type: 'warning', confirmButtonText: '申请撤销', cancelButtonText: '返回', closeOnClickModal: false })
        }
        // 授权成功只表示指令已保存；到账与核销始终以服务端查询结果为准。
        const request = ({ start: startFinancePayout, cancel: cancelFinancePayout, refresh: refreshFinancePayout })[action]
        const response = await request(row.id)
        if (action === 'refresh') {
          const data = response.data || {}
          const label = this.payoutStateLabel({ onlinePayout: true, payoutEnvironment: data.environment, payoutStatus: String(data.status || '').toLowerCase(), payoutBusinessSettled: data.businessSettled })
          if (data.status === 'SUCCESS' && data.businessSettled) this.$modal.msgSuccess(`最新状态：${label}`)
          else this.$modal.msgWarning(`最新状态：${label}`)
        } else this.$modal.msgSuccess(action === 'start' ? '打款已授权，请查询后续结果' : '撤销请求已保存，请查询最终结果')
        this.loadWithdrawals()
        this.refresh()
      } catch (error) {
        // 取消弹窗无需报错；请求失败由公共拦截器显示服务端原因，并保留查询恢复入口。
        if (error !== 'cancel' && error !== 'close') this.loadWithdrawals()
      } finally { this.$delete(this.payoutBusy, row.id) }
    },
    async handleMockPayout(row, state) {
      if (row.payoutEnvironment !== 'mock' || this.payoutBusy[row.id]) return
      this.$set(this.payoutBusy, row.id, true)
      try {
        await this.$confirm('本操作仅推进模拟渠道结果，不涉及真实资金；终态不能改写。', '模拟出款测试', { type: 'warning', closeOnClickModal: false })
        await simulateFinancePayout(row.id, state)
        this.$modal.msgSuccess('模拟结果已保存，请核对提现账务')
        this.refresh()
      } catch (error) {
        // 取消弹窗不报错；渠道终态可能已保存，接口失败后继续保留查询恢复入口。
        if (error !== 'cancel' && error !== 'close') this.$modal.msgWarning('请查询出款状态，核对模拟结果与账务恢复情况')
      } finally { this.$delete(this.payoutBusy, row.id); this.loadWithdrawals() }
    },
    openPaymentDialog(row) {
      if (this.isOnlinePayoutChannel(row)) { this.$modal.msgWarning('在线提现需发起打款并查询渠道结果'); return }
      this.paymentForm = { id: row.id, withdrawalNo: row.withdrawalNo, paymentVoucherNo: '', paymentChannel: '' }; this.paymentDialogVisible = true; this.$nextTick(() => this.$refs.paymentForm && this.$refs.paymentForm.clearValidate())
    },
    resetPaymentForm() { this.paymentForm = { id: undefined, withdrawalNo: '', paymentVoucherNo: '', paymentChannel: '' }; this.paymentSubmitting = false; this.$refs.paymentForm && this.$refs.paymentForm.clearValidate() },
    submitWithdrawalPayment() { this.$refs.paymentForm.validate(valid => { if (!valid || this.paymentSubmitting) return; this.paymentSubmitting = true; const data = { action: 'pay', paymentVoucherNo: this.paymentForm.paymentVoucherNo.trim(), paymentChannel: this.paymentForm.paymentChannel || undefined }; payFinanceWithdrawal(this.paymentForm.id, data).then(() => { this.$modal.msgSuccess('付款登记成功'); this.paymentDialogVisible = false; this.refresh(); this.loadWithdrawals() }).finally(() => { this.paymentSubmitting = false }) }) },
    refresh() { this.loadOverview(); this.loadLedgers() }
  }
}
</script>
<style scoped>
.summary-row{margin-bottom:16px}.summary-card{min-height:76px;padding:14px;border:1px solid #dcdfe6;border-radius:4px;background:#fff}.summary-card strong{display:block;margin-top:10px;font-size:21px;font-variant-numeric:tabular-nums}.mb16{margin-bottom:16px}.query-form{padding:14px 14px 0;margin-bottom:14px;background:#f8f9fb;border:1px solid #ebeef5}.query-form .el-input{width:210px}.query-form .el-select{width:160px}.table-subtext{color:#606266;font-size:12px;line-height:20px}.referral-group{display:flex;align-items:center;min-width:0;min-height:28px;white-space:nowrap}.referral-group .el-tag{flex:0 0 auto}.group-status{display:block;overflow:hidden;min-width:0;margin-left:8px;color:#606266;font-size:12px;text-overflow:ellipsis;white-space:nowrap}.danger{color:#f56c6c}.toolbar-row{display:flex;align-items:center;gap:10px;margin-bottom:14px}.vehicle-profit-summary{margin-bottom:16px}.vehicle-profit-detail{min-height:180px}.commission-config-form{max-width:980px}.commission-config-form .el-input-number{width:150px}.form-suffix{margin-left:8px;color:#606266;font-size:12px}.member-tag{margin:0 6px 6px 0}.member-tag--salesman{cursor:pointer}.member-tag--salesman:hover{border-color:#409eff;color:#409eff}.source-cell{display:flex;align-items:center;min-width:0;gap:8px}.source-cell__title{display:flex;align-items:center;min-width:0;flex:1;gap:6px}.source-cell__summary{display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:#303133;min-width:0}.source-cell__action{flex:0 0 auto;padding:0}.source-detail__section{margin-bottom:18px}.source-detail__heading{margin-bottom:8px;font-size:14px;font-weight:600;color:#303133}.source-detail .el-descriptions__body{word-break:break-all}.source-detail__audit{margin-bottom:8px}.source-detail__business-no-row{display:flex;align-items:center;min-width:0;gap:6px}.source-detail__business-no{display:block;max-width:100%;overflow-x:auto;overflow-y:hidden;text-overflow:clip;white-space:nowrap;word-break:normal}.source-detail__copy{flex:0 0 auto;padding:4px}.source-detail__footer{display:flex;justify-content:flex-end;gap:8px}.ledger-no-cell{display:block;overflow-x:auto;overflow-y:hidden;text-overflow:clip;white-space:nowrap;word-break:normal}.source-detail__trace{border-bottom:0}.source-detail__trace ::v-deep .el-collapse-item__header{height:42px;color:#606266;font-size:13px}.source-detail__trace ::v-deep .el-collapse-item__wrap{border-bottom:0}.source-detail__trace ::v-deep .el-collapse-item__content{padding-bottom:0}.ledger-net-cell{line-height:20px;white-space:nowrap}.ledger-tax{color:#e6a23c}.ledger-net{color:#67c23a;font-weight:600}.el-table{font-variant-numeric:tabular-nums}
.profit-query-form{display:flex;align-items:flex-start;flex-wrap:wrap;gap:0 4px;padding:16px 16px 2px}.profit-query-form .el-form-item{margin-right:12px;margin-bottom:14px}.profit-query-form .el-input-number{width:210px}.profit-query-form .el-input-number .el-input__inner{text-align:left}.profit-query-form__actions{margin-left:auto;margin-right:0!important;white-space:nowrap}.profit-summary-row{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:12px;margin:0 0 16px}.profit-summary-item{min-width:0;padding:12px 14px;border:1px solid #ebeef5;border-radius:4px;background:#fff}.profit-summary-item span{display:block;overflow:hidden;color:#909399;font-size:12px;text-overflow:ellipsis;white-space:nowrap}.profit-summary-item strong{display:block;margin-top:7px;overflow:hidden;color:#303133;font-size:18px;font-variant-numeric:tabular-nums;text-overflow:ellipsis;white-space:nowrap}.profit-summary-item--revenue strong{color:#409eff}.profit-summary-item--cost strong{color:#e6a23c}.profit-summary-item--profit strong{color:#67c23a}.profit-summary-item--warning strong{color:#f56c6c}.profit-table ::v-deep .cell{white-space:nowrap}.profit-table ::v-deep th{height:46px;background:#f7f8fa;color:#606266;font-weight:600}.profit-table ::v-deep td{height:52px}.profit-table__money ::v-deep .cell{font-variant-numeric:tabular-nums}.profit-table__net ::v-deep .cell{color:#389e62;font-weight:600}.profit-table__status ::v-deep .cell{overflow:visible}.profit-entry-form{padding:0 4px}.profit-entry-section{padding:0 0 6px;margin-bottom:18px;border-bottom:1px solid #f0f2f5}.profit-entry-section:last-child{padding-bottom:0;margin-bottom:0;border-bottom:0}.profit-entry-section__title{margin:0 0 14px;color:#303133;font-size:14px;font-weight:600;line-height:20px}.profit-entry-section__title span{margin-left:8px;color:#909399;font-size:12px;font-weight:400}.profit-entry-form ::v-deep .el-form-item__label{white-space:nowrap}.profit-entry-form ::v-deep .el-input-number,.profit-entry-form ::v-deep .el-date-editor{width:100%!important}
@media (max-width:1024px){.profit-query-form__actions{width:100%;margin-left:0!important}.profit-summary-row{grid-template-columns:repeat(3,minmax(0,1fr))}}
@media (max-width:768px){.summary-card{margin-bottom:10px}.query-form{padding:12px 12px 0}.query-form .el-input,.query-form .el-select{width:100%}.profit-query-form{display:block;padding:12px 12px 0}.profit-query-form .el-form-item,.profit-query-form .el-input-number,.profit-query-form .el-select{width:100%;margin-right:0}.profit-query-form__actions{display:flex;gap:8px;flex-wrap:wrap}.profit-query-form__actions .el-button{flex:1;min-width:110px;margin-left:0}.profit-summary-row{grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.profit-summary-item{padding:10px 12px}.profit-summary-item strong{font-size:16px}.toolbar-row{align-items:stretch;flex-direction:column}.toolbar-row .el-date-editor,.toolbar-row .el-button{width:100%;margin-left:0}.source-cell{gap:4px}.source-cell__title{display:flex;flex:1;min-width:0}.source-cell__title .el-tag{margin-right:4px}.source-cell__summary{display:block;min-width:0;white-space:nowrap;word-break:normal}.source-detail .el-descriptions{width:100%}.source-detail .el-descriptions-item__label{width:88px}.profit-entry-form{padding:0}.profit-entry-form ::v-deep .el-form-item__label{width:96px!important}.profit-entry-form ::v-deep .el-form-item__content{margin-left:96px!important}}
.settlement-tax-review{min-height:220px}.settlement-tax-summary{display:grid;grid-template-columns:repeat(6,minmax(0,1fr));gap:10px;margin-bottom:16px}.settlement-tax-summary>div{padding:11px 12px;border:1px solid #ebeef5;border-radius:4px;background:#f8f9fb}.settlement-tax-summary span{display:block;color:#909399;font-size:12px}.settlement-tax-summary strong{display:block;margin-top:6px;color:#303133;font-size:17px;font-variant-numeric:tabular-nums}.settlement-tax-summary__tax{color:#e6a23c!important}.settlement-tax-summary__net{color:#67c23a!important}.settlement-tax-review__form ::v-deep .el-form-item__label{white-space:nowrap}.mt16{margin-top:16px}
@media (max-width:1024px){.settlement-tax-summary{grid-template-columns:repeat(3,minmax(0,1fr))}}
@media (max-width:768px){.settlement-tax-summary{grid-template-columns:repeat(2,minmax(0,1fr))}.settlement-tax-summary strong{font-size:15px}}
</style>

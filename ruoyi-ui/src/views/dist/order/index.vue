<template>
  <div class="app-container">
    <el-alert
      title="交付费归属仅展示当前规则预览，不冻结历史台账；正式员工标记或规则配置变更后，预览结果会动态变化。"
      type="warning"
      :closable="false"
      class="mb12"
    />

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch" label-width="92px">
      <el-form-item label="订单状态" prop="orderStatus">
        <el-select v-model="queryParams.orderStatus" placeholder="请选择订单状态" clearable>
          <el-option v-for="item in orderStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="后台显示" prop="adminDeleted">
        <el-select v-model="queryParams.adminDeleted" placeholder="请选择显示状态" clearable>
          <el-option label="正常订单" value="0" />
          <el-option label="已隐藏订单" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="客户姓名" prop="customerName">
        <el-input v-model="queryParams.customerName" placeholder="请输入客户姓名" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="客户手机号" prop="customerPhone">
        <el-input v-model="queryParams.customerPhone" placeholder="请输入客户手机号" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="orderList">
      <el-table-column label="订单编号" align="center" prop="orderNo" width="180" />
      <el-table-column label="客户姓名" align="center" prop="customerName" width="120" />
      <el-table-column label="客户手机号" align="center" prop="customerPhone" width="130" />
      <el-table-column label="门店" align="center" prop="storeName" :show-overflow-tooltip="true" />
      <el-table-column label="经办归属" align="center" min-width="130">
        <template slot-scope="scope">
          <span v-if="scope.row.handlerSysUserId">{{ scope.row.handlerDeptName || '-' }} / {{ scope.row.handlerUserName || '-' }}</span>
          <el-tag v-else size="small" type="warning">待领取</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="订单状态" align="center" width="110">
        <template slot-scope="scope">
          <el-tag size="small" :type="orderStatusType(scope.row.orderStatus)">{{ formatOrderStatus(scope.row.orderStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="购车阶段" align="center" width="130">
        <template slot-scope="scope">
          <template v-if="isNewPurchaseFlow(scope.row) && !['canceled', 'cancelled'].includes(scope.row.orderStatus)">
            <el-tag v-if="needsDepositSetup(scope.row)" size="small" type="warning">待设置定金</el-tag>
            <el-tag v-else size="small" effect="plain">{{ formatPurchaseStage(scope.row.purchaseStage) }}</el-tag>
          </template>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="实车状态" align="center" width="110">
        <template slot-scope="scope">
          <el-tag v-if="scope.row.vehicleInventoryStatus" size="small" :type="vehicleStatusType(scope.row.vehicleInventoryStatus)">
            {{ formatVehicleStatus(scope.row.vehicleInventoryStatus) }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="VIN" align="center" prop="vin" width="155" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.vin || '-' }}</template>
      </el-table-column>
      <el-table-column label="尾款状态" align="center" width="165">
        <template slot-scope="scope">
          <template v-if="isNewPurchaseFlow(scope.row)">
            <el-tag v-if="scope.row.finalPaymentPaidTime" size="small" type="success">{{ isFreeCarOrder(scope.row) ? '已结算' : '已支付' }}</el-tag>
            <el-tag v-else size="small" type="warning">待支付</el-tag>
            <div class="payment-time">{{ parseTime(scope.row.finalPaymentPaidTime) || '-' }}</div>
          </template>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="付款方式" align="center" width="100">
        <template slot-scope="scope">
          <span>{{ formatPaymentType(scope.row.paymentType, scope.row) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="员工交付费（元）" align="center" width="130">
        <template slot-scope="scope">
          <span>{{ fenToYuan(scope.row.serviceFee) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="服务费状态" align="center" width="120">
        <template slot-scope="scope">
          <el-tag size="small" :type="serviceFeeStatusType(scope.row.serviceFeeStatus)">{{ formatServiceFeeStatus(scope.row.serviceFeeStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="当前归属预览" align="center" min-width="180">
        <template slot-scope="scope">
          <div>{{ scope.row.currentDeliveryOwnerName || '-' }}</div>
          <div class="preview-remark">{{ scope.row.currentDeliveryOwnerRemark || '' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" align="center" prop="createTime" width="160">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.createTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="330" class-name="small-padding fixed-width">
        <template slot-scope="scope">
          <el-button size="mini" type="text" icon="el-icon-view" @click="handleView(scope.row)" v-hasPermi="['order:query']">详情</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && needsDepositSetup(scope.row)" size="mini" type="text" icon="el-icon-coin" @click="handleSetDepositFromList(scope.row)" v-hasPermi="['order:edit']">设置定金</el-button>
          <el-button v-if="scope.row.adminDeleted === '1'" size="mini" type="text" icon="el-icon-refresh-left" @click="handleRestore(scope.row)" v-hasPermi="['order:edit']">恢复显示</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && ['completed', 'canceled', 'cancelled'].includes(scope.row.orderStatus)" size="mini" type="text" icon="el-icon-remove-outline" @click="handleHide(scope.row)" v-hasPermi="['order:edit']">隐藏</el-button>
          <el-button size="mini" type="text" icon="el-icon-folder-opened" @click="handleVehicleArchive(scope.row)" v-hasPermi="['dist:vehicle-archive:query']">车辆档案</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row) && !scope.row.handlerSysUserId" size="mini" type="text" icon="el-icon-s-claim" @click="handleClaim(scope.row)" v-hasPermi="['order:edit']">领取</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && scope.row.contractFeeFlowVersion === 2 && scope.row.handlerSysUserId && scope.row.contractSignedTime" size="mini" type="text" icon="el-icon-view" @click="handleContractQuote(scope.row)" v-hasPermi="['order:query']">查看签约报价</el-button>
          <el-button v-else-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row) && scope.row.contractFeeFlowVersion === 2 && scope.row.handlerSysUserId" size="mini" type="text" icon="el-icon-edit" @click="handleContractQuote(scope.row)" v-hasPermi="['order:edit']">修改签约报价</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row) && (scope.row.vehicleInventoryStatus === 'reserved' || scope.row.vehicleInventoryStatus === 'locked') && !scope.row.contractSignedTime && !scope.row.depositPaidTime" size="mini" type="text" icon="el-icon-delete" @click="handleReleaseVehicle(scope.row)" v-hasPermi="['order:edit']">释放车辆</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && canCancelBeforeDepositConfirmation(scope.row)" size="mini" type="text" icon="el-icon-close" @click="handleCancelBeforeDepositConfirmation(scope.row)" v-hasPermi="['order:edit']">取消订单</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && canRefundDeposit(scope.row)" size="mini" type="text" icon="el-icon-money" @click="handleRefundDeposit(scope.row)" v-hasPermi="['order:edit']">退定金</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row) && (scope.row.contractFeeFlowVersion !== 2 || scope.row.contractSignedTime)" size="mini" type="text" icon="el-icon-coin" @click="handleFeeConfirmation(scope.row)" v-hasPermi="['order:edit']">费用确认</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row)" size="mini" type="text" icon="el-icon-document" @click="handleLicense(scope.row)" v-hasPermi="['dist:car-order-license:add']">牌证</el-button>
          <el-button v-if="scope.row.adminDeleted !== '1' && !isCanceled(scope.row) && scope.row.orderType === 'new_car' && !isFreeCarOrder(scope.row)" size="mini" type="text" icon="el-icon-present" @click="handleGifts(scope.row)" v-hasPermi="['dist:car-gift:list']">配套礼品</el-button>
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

    <el-dialog
      ref="detailDialog"
      title="订单详情"
      :visible.sync="detailOpen"
      width="980px"
      append-to-body
      @closed="handleDepartmentDialogClosed"
    >
      <el-descriptions :column="2" border>
        <el-descriptions-item label="订单编号">{{ detail.orderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">{{ formatOrderStatus(detail.orderStatus) }}</el-descriptions-item>
        <el-descriptions-item label="购车阶段">{{ isNewPurchaseFlow(detail) && !['canceled', 'cancelled'].includes(detail.orderStatus) ? formatPurchaseStage(detail.purchaseStage) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="定金金额">{{ displayDepositAmount(detail.depositAmountCents) }}</el-descriptions-item>
        <el-descriptions-item label="客户姓名">{{ detail.customerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="客户手机号">{{ detail.customerPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="付款方式">{{ formatPaymentType(detail.paymentType, detail) }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付流水号">{{ payment.tradeNo || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付环境">{{ payment.paymentEnvironment || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付状态">{{ formatPaymentStatus(payment.status) }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="实际支付金额">{{ fenToYuan(payment.amountCents) }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail) && !isFreeCarOrder(detail)" label="定金支付时间">{{ parseTime(detail.depositPaidTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="合同生效时间">{{ parseTime(detail.contractSignedTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="尾款结算时间">{{ parseTime(detail.finalPaymentPaidTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="实车 VIN">{{ detail.vin || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="实车状态">{{ formatVehicleStatus(detail.vehicleInventoryStatus) }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="预占时间">{{ parseTime(detail.vehicleReservedTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="释放时间">{{ parseTime(detail.vehicleReservationReleaseTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="释放原因">{{ detail.vehicleReservationReleaseReason || '-' }}</el-descriptions-item>
        <el-descriptions-item label="员工交付费（元）">{{ fenToYuan(detail.serviceFee) }}</el-descriptions-item>
        <el-descriptions-item label="服务费状态">{{ formatServiceFeeStatus(detail.serviceFeeStatus) }}</el-descriptions-item>
        <el-descriptions-item label="订单总额">{{ fenToYuan(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.contractFeeFlowVersion === 2" label="签约报价状态">{{ contractFeeStatusText(detail.contractFeeStatus) }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.contractFeeFlowVersion === 2" label="签约报价确认时间">{{ parseTime(detail.contractFeeConfirmedTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item label="首付金额">{{ fenToYuan(detail.downPaymentCents) }}</el-descriptions-item>
        <el-descriptions-item label="贷款金额">{{ fenToYuan(detail.loanAmountCents) }}</el-descriptions-item>
        <el-descriptions-item label="月供">{{ fenToYuan(detail.monthlyPaymentCents) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ parseTime(detail.createTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="['canceled', 'cancelled'].includes(detail.orderStatus)" label="取消时间">{{ parseTime(detail.cancelledTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="['canceled', 'cancelled'].includes(detail.orderStatus)" label="取消原因">{{ detail.cancelReason || '-' }}</el-descriptions-item>
        <el-descriptions-item label="质保年限">{{ detail.warrantyYears || 0 }} 年</el-descriptions-item>
        <el-descriptions-item label="质保起止">{{ detail.warrantyStartDate || '-' }} 至 {{ detail.warrantyEndDate || '-' }}</el-descriptions-item>
        <el-descriptions-item label="质保范围" :span="2">{{ detail.warrantyScope || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-alert
        v-if="isNewPurchaseFlow(detail) && detail.flowBlockingReason && !isReadOnly(detail)"
        :title="detail.flowNextAction === 'DELIVERY_PREPARATION' ? deliveryBlockingReason : detail.flowBlockingReason"
        :type="detail.flowNextAction === 'DELIVERY_PREPARATION' ? 'success' : 'warning'"
        :closable="false"
        show-icon
        class="flow-guidance"
      >
        <template slot>
          <div v-if="flowResponsiblePartyText" class="flow-guidance__owner">
            当前责任方：{{ flowResponsiblePartyText }}
          </div>
          <div v-if="detail.missingFinalFeeItems && detail.missingFinalFeeItems.length" class="flow-guidance__missing">
            缺失项目：{{ detail.missingFinalFeeItems.join('、') }}
          </div>
          <el-button
            v-if="canHandleFlowNextAction"
            type="text"
            size="mini"
            icon="el-icon-right"
            @click="handleFlowNextAction"
          >{{ flowNextActionText }}</el-button>
        </template>
      </el-alert>
      <el-alert
        v-if="isReadOnly(detail)"
        :title="detail.adminDeleted === '1' ? '订单已隐藏，仅支持查看历史信息；恢复显示后才能继续后台操作' : '订单已取消，仅支持查看历史信息，不能继续推进或修改'"
        type="info"
        :closable="false"
        show-icon
        class="flow-guidance"
      />
      <div class="detail-section-title">配套礼品</div>
      <el-table :data="detail.gifts || []" size="mini" border empty-text="暂未配置配套礼品">
        <el-table-column label="礼品名称" prop="giftName" min-width="160" />
        <el-table-column label="规格" prop="specification" min-width="160"><template slot-scope="scope">{{ scope.row.specification || '-' }}</template></el-table-column>
        <el-table-column label="数量" width="100" align="center"><template slot-scope="scope">{{ scope.row.quantity }} {{ scope.row.unit }}</template></el-table-column>
        <el-table-column label="发放状态" width="100" align="center"><template slot-scope="scope"><el-tag size="small" :type="scope.row.issueStatus === 'issued' ? 'success' : 'warning'">{{ scope.row.issueStatus === 'issued' ? '已发放' : '待发放' }}</el-tag></template></el-table-column>
        <el-table-column label="发放时间" width="160"><template slot-scope="scope">{{ parseTime(scope.row.issuedTime) || '-' }}</template></el-table-column>
      </el-table>
      <template v-if="isNewPurchaseFlow(detail)">
        <template v-if="detail.contractFeeFlowVersion === 2">
          <div class="detail-section-title">签约报价（车主确认后写入合同）</div>
          <el-table :data="contractQuoteRows" size="mini" border>
            <el-table-column prop="label" label="费用项目" min-width="120" />
            <el-table-column label="下单试算（元）" min-width="130"><template slot-scope="scope">{{ fenToYuan(scope.row.initial) }}</template></el-table-column>
            <el-table-column label="签约报价（元）" min-width="130"><template slot-scope="scope">{{ fenToYuan(scope.row.contract) }}</template></el-table-column>
            <el-table-column label="确认金额（元）" min-width="130"><template slot-scope="scope">{{ fenToYuan(scope.row.actual) }}</template></el-table-column>
          </el-table>
        </template>
        <div class="detail-section-title">落地费用</div>
        <el-table :data="feeRows" size="mini" border>
          <el-table-column prop="label" label="费用项目" min-width="120" />
          <el-table-column label="报价金额（元）" min-width="130">
            <template slot-scope="scope">{{ fenToYuan(scope.row.quoted) }}</template>
          </el-table-column>
          <el-table-column label="核定金额（元）" min-width="130">
            <template slot-scope="scope">{{ fenToYuan(scope.row.confirmed) }}</template>
          </el-table-column>
        </el-table>
        <div class="detail-section-title">部门跟进任务</div>
        <el-table v-loading="taskLoading" :data="departmentTasks" size="mini" border empty-text="合同生效后生成部门任务">
          <el-table-column label="部门" min-width="100">
            <template slot-scope="scope">{{ formatDepartment(scope.row.departmentType) }}</template>
          </el-table-column>
          <el-table-column label="任务" min-width="150">
            <template slot-scope="scope">{{ formatDepartmentTask(scope.row.taskType) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template slot-scope="scope">
              <el-tag size="small" :type="departmentTaskStatusType(scope.row.taskStatus)">{{ formatDepartmentTaskStatus(scope.row.taskStatus) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="阻塞原因" min-width="180" :show-overflow-tooltip="true">
            <template slot-scope="scope">{{ formatBlockingReason(scope.row.blockingReason) }}</template>
          </el-table-column>
          <el-table-column label="完成时间" width="160">
            <template slot-scope="scope">{{ parseTime(scope.row.completedTime) || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" align="center">
            <template slot-scope="scope">
              <el-button v-if="!isReadOnly(detail) && canNavigateDepartmentTask(scope.row)" type="text" size="mini" icon="el-icon-right" @click="navigateDepartmentTask(scope.row)">前往处理</el-button>
              <span v-else>-</span>
            </template>
          </el-table-column>
        </el-table>
      </template>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="canUpdateDeposit" type="primary" icon="el-icon-coin" @click="handleDepositAmount(detail)" v-hasPermi="['order:edit']">{{ detail.depositAmountCents == null ? '设置定金' : '调整定金' }}</el-button>
        <el-button v-if="isNewPurchaseFlow(detail) && !isReadOnly(detail) && (detail.contractFeeFlowVersion !== 2 || detail.contractSignedTime)" icon="el-icon-coin" @click="handleFeeConfirmation(detail)" v-hasPermi="['order:edit']">费用确认</el-button>
        <el-button v-if="canAllocateVehicle" type="primary" icon="el-icon-truck" @click="handleAllocateVehicle(detail)" v-hasPermi="['order:edit']">{{ detail.vehicleId ? '同步车辆分配' : '分配实车' }}</el-button>
        <el-button v-if="canRefundDeposit(detail)" type="danger" icon="el-icon-money" @click="handleRefundDeposit(detail)" v-hasPermi="['order:edit']">退定金</el-button>
        <el-button v-if="!isReadOnly(detail) && !isNewPurchaseFlow(detail) && !payment.id && !detail.orderPaidTime" type="primary" @click="handleCreatePayment(detail)">发起模拟支付</el-button>
        <el-button v-if="!isReadOnly(detail) && !isNewPurchaseFlow(detail) && payment.status === 'PENDING' && payment.paymentEnvironment === 'mock'" type="primary" @click="handleMockPayment(detail)">模拟支付成功</el-button>
        <el-button v-if="!isReadOnly(detail) && !isNewPurchaseFlow(detail) && payment.status === 'PAID' && !detail.deliveredTime" type="danger" @click="handleRefundPayment(detail)">退款</el-button>
        <el-button v-if="!isReadOnly(detail) && !isNewPurchaseFlow(detail) && !detail.orderPaidTime && payment.status !== 'PENDING'" type="primary" @click="handlePayment(detail)">确认收款</el-button>
        <el-tooltip v-if="!isReadOnly(detail) && (canRegisterDelivery || isNewPurchaseFlow(detail))" :content="deliveryBlockingReason || '登记交车资料'" placement="top">
          <span class="delivery-action-tooltip"><el-button type="primary" :disabled="!canRegisterDelivery" @click="handleDelivery(detail)">登记交车资料</el-button></span>
        </el-tooltip>
        <el-button @click="detailOpen = false">关闭</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="contractQuoteViewOnly ? '签约报价详情' : (contractQuoteAlreadyClaimed ? '修改签约报价' : '领取并设置签约报价')" :visible.sync="contractQuoteOpen" width="560px" append-to-body>
      <el-alert :title="contractQuoteViewOnly ? '购车合同已签署，签约报价已锁定。' : '请逐项核对并填写金额，明确填写的0元有效。车主确认报价后方可生成购车合同；合同签署后报价将锁定。'" :type="contractQuoteViewOnly ? 'success' : 'info'" :closable="false" class="mb12" />
      <el-form label-width="160px">
        <el-form-item label="订单编号"><el-input :value="contractQuoteForm.orderNo" disabled /></el-form-item>
        <el-form-item v-for="field in contractQuoteFields" :key="field.key" :label="field.label + '（元）'">
          <el-input-number v-model="contractQuoteForm[field.key]" :min="0" :max="10000000" :precision="2" :step="0.01" controls-position="right" :disabled="contractQuoteViewOnly" style="width: 100%" />
          <div class="form-tip">下单试算：{{ fenToYuan(contractQuoteForm[field.initialKey]) }} 元</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="!contractQuoteViewOnly" type="primary" :loading="contractQuoteSaving" @click="submitContractQuote">{{ contractQuoteAlreadyClaimed ? '保存修改' : '领取并保存' }}</el-button>
        <el-button @click="contractQuoteOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="depositForm.originalAmountCents == null ? '设置订单定金' : '调整订单定金'" :visible.sync="depositOpen" width="430px" append-to-body>
      <el-form ref="depositForm" :model="depositForm" :rules="depositRules" label-width="110px">
        <el-form-item label="订单编号">
          <el-input :value="depositForm.orderNo || '-'" disabled />
        </el-form-item>
        <el-form-item label="定金（元）" prop="depositAmountYuan">
          <el-input-number v-model="depositForm.depositAmountYuan" :min="0.01" :max="depositMaxYuan" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
          <div class="form-tip">定金不能超过订单当前应自付总额 {{ fenToYuan(detail.upfrontPaymentCents || detail.downPaymentCents) }} 元。</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitDepositAmount">确 定</el-button>
        <el-button @click="depositOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="订单费用确认" :visible.sync="feeConfirmOpen" width="560px" append-to-body>
      <el-alert
        :title="feeStatusHint"
        type="warning"
        :closable="false"
        class="mb12"
      />
      <el-form ref="feeConfirmForm" :model="feeConfirmForm" label-width="130px">
        <el-form-item label="订单编号">
          <el-input :value="feeConfirmForm.orderNo || '-'" disabled />
        </el-form-item>
        <div class="fee-form-section">用户应付费用</div>
        <el-form-item label="客户服务费（元）">
          <el-input v-if="feeConfirmForm.contractSigned" :value="displayLockedFee(feeConfirmForm.customerServiceFeeYuan)" disabled />
          <el-input-number v-else v-model="feeConfirmForm.customerServiceFeeYuan" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="GPS费（元）">
          <el-input v-if="feeConfirmForm.contractSigned" :value="displayLockedFee(feeConfirmForm.gpsFeeYuan)" disabled />
          <el-input-number v-else v-model="feeConfirmForm.gpsFeeYuan" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="购置税（元）">
          <el-input v-if="feeConfirmForm.contractSigned" :value="displayLockedFee(feeConfirmForm.purchaseTaxYuan)" disabled />
          <el-input-number v-else v-model="feeConfirmForm.purchaseTaxYuan" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="保险费（元）">
          <el-input v-if="feeConfirmForm.contractSigned" :value="displayLockedFee(feeConfirmForm.insuranceYuan)" disabled />
          <el-input-number v-else v-model="feeConfirmForm.insuranceYuan" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="上牌服务费（元）">
          <el-input v-if="feeConfirmForm.contractSigned" :value="displayLockedFee(feeConfirmForm.licenseFeeYuan)" disabled />
          <el-input-number v-else v-model="feeConfirmForm.licenseFeeYuan" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <div class="fee-form-section">员工交付结算</div>
        <div class="form-tip">员工交付费不计入用户付款。</div>
        <el-form-item label="员工交付费（元）">
          <el-input-number v-model="feeConfirmForm.employeeDeliveryFeeYuan" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结算状态">
          <el-select v-model="feeConfirmForm.employeeDeliveryFeeStatus" placeholder="请选择状态" style="width: 100%">
            <el-option
              v-for="item in serviceFeeStatusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
              :disabled="item.value === 'SETTLED' && !feeConfirmForm.finalPaymentPaidTime"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="!feeConfirmForm.contractSigned" type="primary" @click="saveFeeConfirmation">保存修改</el-button>
        <el-button v-if="!feeConfirmForm.contractSigned" type="success" :disabled="Boolean(feeConfirmForm.finalPaymentPaidTime)" @click="confirmFeeConfirmation">确认费用</el-button>
        <el-button v-else type="primary" @click="saveFeeConfirmation">保存员工交付费</el-button>
        <el-button @click="feeConfirmOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="登记交车资料" :visible.sync="deliveryOpen" width="680px" append-to-body>
      <el-form ref="deliveryForm" :model="deliveryForm" :rules="deliveryRules" label-width="130px">
        <el-alert v-if="isNewPurchaseFlow(detail) && deliveryBlockingReason" type="warning" :closable="false" show-icon :title="deliveryBlockingReason" class="mb12" />
        <el-form-item label="实际交付时间" prop="deliveredTime">
          <el-date-picker v-model="deliveryForm.deliveredTime" :disabled="deliveryRecord && !deliveryRecord.canEdit" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择交付时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="交车人" prop="deliveryEmployeeUserId">
          <el-select v-model="deliveryForm.deliveryEmployeeUserId" :disabled="deliveryRecord && !deliveryRecord.canEdit" :loading="deliveryEmployeeLoading" filterable clearable placeholder="请选择交车人" style="width: 100%">
            <el-option v-for="employee in deliveryEmployees" :key="employee.id" :label="employee.name + '（' + (employee.personType || '门店员工') + '）'" :value="employee.id" />
          </el-select>
          <div class="form-tip">可选择订单所属门店的有效员工或门店店主。</div>
        </el-form-item>
        <template v-if="deliveryRecord && deliveryRecord.status === 'OWNER_REJECTED'">
          <el-alert type="warning" :closable="false" :title="'客户已退回：' + (deliveryRecord.rejectedReason || '请完善交车资料')" class="mb12" />
          <div class="form-tip mb12">先创建新的整改版本，再补充、删除或替换本轮交车信息和资料；被退回的历史版本保持只读。</div>
        </template>
        <template v-if="deliveryRecord && deliveryRecord.status === 'PENDING_OWNER_CONFIRMATION'">
          <el-alert type="info" :closable="false" title="本轮交车资料已提交，等待客户在 App 确认已顺利提车。" class="mb12" />
        </template>
        <template v-if="deliveryRecord && deliveryRecord.status === 'OWNER_CONFIRMED'">
          <el-alert type="success" :closable="false" :title="'客户已确认提车：' + (deliveryRecord.customerConfirmedTime || '-')" class="mb12" />
        </template>
        <div v-if="!deliveryRecord || deliveryRecord.canEdit" class="delivery-materials">
          <div class="delivery-materials__title">交车资料（全部选填）</div>
          <div v-for="item in deliveryMaterialGroups" :key="item.type" class="delivery-material-row">
            <span>{{ item.label }}</span>
            <el-upload action="#" :show-file-list="false" :accept="item.accept" :http-request="request => uploadDeliveryMaterial(request, item.type)">
              <el-button size="mini" icon="el-icon-upload2">上传</el-button>
            </el-upload>
            <span v-for="material in materialsOf(item.type)" :key="material.id" class="delivery-material-file">
              <el-button type="text" size="mini" @click="previewDeliveryMaterial(material)">{{ material.fileName }}</el-button>
              <el-button type="text" size="mini" class="delivery-material-file__delete" icon="el-icon-delete" @click="deleteDeliveryMaterial(material)" />
            </span>
          </div>
          <div v-for="material in materialsOf('CUSTOM')" :key="'custom-' + material.id" class="delivery-material-row delivery-material-row--custom-record">
            <span :title="material.materialName">{{ material.materialName }}</span>
            <span class="delivery-material-file">
              <el-button type="text" size="mini" :title="material.fileName" @click="previewDeliveryMaterial(material)">{{ material.fileName }}</el-button>
              <el-button type="text" size="mini" class="delivery-material-file__delete" icon="el-icon-delete" title="删除资料" aria-label="删除资料" @click="deleteDeliveryMaterial(material)" />
            </span>
          </div>
          <div class="delivery-material-row delivery-material-row--custom">
            <el-input v-model="customMaterialName" size="mini" maxlength="50" show-word-limit placeholder="自定义资料名称" />
            <el-upload action="#" :show-file-list="false" accept="image/jpeg,image/png,image/webp,video/mp4,application/pdf,.doc,.docx" :http-request="request => uploadDeliveryMaterial(request, 'CUSTOM')">
              <el-button size="mini" icon="el-icon-upload2">上传自定义资料</el-button>
            </el-upload>
          </div>
        </div>
        <div v-if="deliveryRecord && deliveryRecord.materials && !deliveryRecord.canEdit" class="delivery-material-list">
          <span v-for="material in deliveryRecord.materials" :key="material.id" class="delivery-material-list__item" @click="previewDeliveryMaterial(material)">{{ material.materialName || material.fileName }}</span>
        </div>
        <el-collapse v-if="deliveryRecord && deliveryRecord.history && deliveryRecord.history.length" class="delivery-history">
          <el-collapse-item title="历史交车资料" name="history">
            <div v-for="history in deliveryRecord.history" :key="history.id" class="delivery-history__item">
              <span>第 {{ history.revisionNo }} 轮 · {{ deliveryStatusText(history.status) }}</span>
              <span v-if="history.rejectedReason" class="delivery-history__reason">退回原因：{{ history.rejectedReason }}</span>
              <div v-if="history.materials && history.materials.length" class="delivery-material-list">
                <span v-for="material in history.materials" :key="material.id" class="delivery-material-list__item" @click="previewDeliveryMaterial(material)">{{ material.materialName || material.fileName }}</span>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="deliveryRecord && deliveryRecord.canCreateRectification" type="warning" @click="createDeliveryRectification">整改并补充资料</el-button>
        <el-button v-else-if="!deliveryRecord || deliveryRecord.canSubmit" type="primary" :loading="deliverySubmitting" :disabled="deliverySubmitting || !canRegisterDelivery" @click="submitDelivery">提交客户确认</el-button>
        <el-button @click="deliveryOpen = false">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { allocateCarOrderVehicle, cancelCarOrderBeforeDepositConfirmation, claimCarOrder, confirmCarOrderPayment, confirmCarOrderDelivery, confirmOrderFinalFees, createCarOrderDeliveryRectificationDraft, createCarOrderPayment, confirmMockCarOrderPayment, deleteCarOrderDeliveryMaterial, getCarOrder, getCarOrderDeliveryEmployees, getCarOrderDeliveryRecord, getCarOrderPayment, getOrderDepartmentTasks, hideCarOrder, listCarOrder, previewCarOrderDeliveryMaterial, refundCarOrderPayment, refundCarOrderDepositAndCancel, releaseCarOrderVehicle, restoreCarOrder, saveCarOrderDeliveryDraft, saveOrderFinalFees, updateOrderDepositAmount, uploadCarOrderDeliveryMaterial } from '@/api/dist/order'
import { createCarOrderLicense } from '@/api/dist/carOrderLicense'

export default {
  name: 'CarOrderAdmin',
  data() {
    return {
      loading: false,
      showSearch: true,
      total: 0,
      orderList: [],
      detailOpen: false,
      contractQuoteOpen: false,
      contractQuoteSaving: false,
      contractQuoteViewOnly: false,
      contractQuoteAlreadyClaimed: false,
      contractQuoteForm: {},
      contractQuoteFields: [
        { key: 'customerServiceFeeYuan', label: '客户服务费', initialKey: 'initialCustomerServiceFeeCents' },
        { key: 'gpsFeeYuan', label: 'GPS费', initialKey: 'initialGpsFeeCents' },
        { key: 'purchaseTaxYuan', label: '购置税', initialKey: 'initialPurchaseTaxCents' },
        { key: 'insuranceYuan', label: '保险费', initialKey: 'initialInsuranceCents' },
        { key: 'licenseFeeYuan', label: '上牌服务费', initialKey: 'initialLicenseFeeCents' }
      ],
      feeConfirmOpen: false,
      depositOpen: false,
      deliveryOpen: false,
      detail: {},
      payment: {},
      departmentTasks: [],
      pendingDepartmentRoute: null,
      taskLoading: false,
      deliveryEmployees: [],
      deliveryEmployeeLoading: false,
      deliverySubmitting: false,
      deliveryRecord: null,
      customMaterialName: '',
      openDeliveryFromRoute: false,
      openFeesFromRoute: false,
      deliveryMaterialGroups: [
        { type: 'PHOTO', label: '提车照片', accept: 'image/jpeg,image/png,image/webp' },
        { type: 'VIDEO', label: '提车视频', accept: 'video/mp4' },
        { type: 'CONFIRMATION', label: '交车确认书', accept: 'image/jpeg,image/png,image/webp,application/pdf,.doc,.docx' }
      ],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        orderStatus: undefined,
        adminDeleted: '0',
        customerName: undefined,
        customerPhone: undefined
      },
      feeConfirmForm: {
        orderId: undefined,
        orderNo: undefined,
        feeRevision: 0,
        customerServiceFeeYuan: 0,
        gpsFeeYuan: 0,
        purchaseTaxYuan: 0,
        insuranceYuan: 0,
        licenseFeeYuan: 0,
        employeeDeliveryFeeYuan: 0,
        employeeDeliveryFeeStatus: 'UNSETTLED',
        finalPaymentPaidTime: undefined,
        contractSigned: false,
        lockedFeeSnapshotComplete: false
      },
      depositForm: {
        id: undefined,
        orderNo: undefined,
        depositAmountYuan: undefined,
        originalAmountCents: undefined
      },
      deliveryForm: {
        orderId: undefined,
        deliveredTime: undefined,
        deliveryEmployeeUserId: undefined
      },
      deliveryRules: {
        deliveredTime: [
          { required: true, message: '请选择实际交付时间', trigger: 'change' }
        ],
        deliveryEmployeeUserId: [
          { required: true, message: '请选择交车工作人员', trigger: 'change' }
        ]
      },
      depositRules: {
        depositAmountYuan: [
          { required: true, message: '请输入定金金额', trigger: 'change' },
          { type: 'number', min: 0.01, message: '定金金额必须大于0', trigger: 'change' }
        ]
      },
      orderStatusOptions: [
        { label: '待处理', value: 'pending' },
        { label: '处理中', value: 'processing' },
        { label: '已完成', value: 'completed' },
        { label: '已取消', value: 'canceled' },
        { label: '已跳过', value: 'skipped' }
      ],
      serviceFeeStatusOptions: [
        { label: '未结算', value: 'UNSETTLED' },
        { label: '已结算', value: 'SETTLED' }
      ]
    }
  },
  computed: {
    contractQuoteRows() {
      const d = this.detail
      const contractQuoteConfirmed = d.contractFeeStatus === 'confirmed'
      const customerFeeReviewed = contractQuoteConfirmed || (d.feeAdjustmentStatus && d.feeAdjustmentStatus !== 'collecting')
      return [
        { label: '客户服务费', initial: 0, contract: d.contractCustomerServiceFeeCents, actual: customerFeeReviewed ? d.customerServiceFeeCents : null },
        { label: 'GPS费', initial: 0, contract: d.contractGpsFeeCents, actual: customerFeeReviewed ? d.gpsFeeCents : null },
        { label: '购置税', initial: d.quotedPurchaseTaxCents, contract: d.contractPurchaseTaxCents, actual: contractQuoteConfirmed ? d.contractPurchaseTaxCents : d.confirmedPurchaseTaxCents },
        { label: '保险费', initial: d.quotedInsuranceCents, contract: d.contractInsuranceCents, actual: contractQuoteConfirmed ? d.contractInsuranceCents : d.confirmedInsuranceCents },
        { label: '上牌服务费', initial: d.quotedLicenseFeeCents, contract: d.contractLicenseFeeCents, actual: contractQuoteConfirmed ? d.contractLicenseFeeCents : d.confirmedLicenseFeeCents }
      ]
    },
    feeRows() {
      const contractQuoteConfirmed = this.detail.contractFeeStatus === 'confirmed'
      const rows = [
        { label: '客户服务费', quoted: this.detail.contractFeeFlowVersion === 2 ? this.detail.contractCustomerServiceFeeCents : null, confirmed: this.detail.customerServiceFeeCents },
        { label: 'GPS费', quoted: this.detail.contractFeeFlowVersion === 2 ? this.detail.contractGpsFeeCents : null, confirmed: this.detail.gpsFeeCents },
        { label: '购置税', quoted: this.detail.contractFeeFlowVersion === 2 ? this.detail.contractPurchaseTaxCents : this.detail.quotedPurchaseTaxCents, confirmed: contractQuoteConfirmed ? this.detail.contractPurchaseTaxCents : this.detail.confirmedPurchaseTaxCents },
        { label: '保险费', quoted: this.detail.contractFeeFlowVersion === 2 ? this.detail.contractInsuranceCents : this.detail.quotedInsuranceCents, confirmed: contractQuoteConfirmed ? this.detail.contractInsuranceCents : this.detail.confirmedInsuranceCents },
        { label: '上牌服务费', quoted: this.detail.contractFeeFlowVersion === 2 ? this.detail.contractLicenseFeeCents : this.detail.quotedLicenseFeeCents, confirmed: contractQuoteConfirmed ? this.detail.contractLicenseFeeCents : this.detail.confirmedLicenseFeeCents }
      ]
      if (!this.isFreeCarOrder(this.detail)) return rows
      return [
        { label: '裸车配置价', quoted: this.detail.baseVehiclePriceCents, confirmed: this.detail.baseVehiclePriceCents },
        { label: '套餐调整金额', quoted: this.detail.packageAdjustmentCents, confirmed: this.detail.packageAdjustmentCents },
        { label: '补贴上限', quoted: this.detail.freeCarSubsidyCapCents, confirmed: this.detail.freeCarSubsidyCapCents },
        { label: '实际补贴抵扣', quoted: this.detail.freeCarSubsidyAppliedCents, confirmed: this.detail.freeCarSubsidyAppliedCents },
        { label: '车辆及套餐自付', quoted: this.detail.freeCarVehicleSelfPayCents, confirmed: this.detail.freeCarVehicleSelfPayCents },
        ...rows
      ]
    },
    canAllocateVehicle() {
      const allocationTask = (this.departmentTasks || []).find(task =>
        task.departmentType === 'vehicle' && task.taskType === 'allocate_vehicle'
      )
      const allocationTaskPending = !allocationTask || allocationTask.taskStatus !== 'completed'
      const hasNoVehicle = !this.detail.vehicleId
      const canReconcileExistingVehicle = allocationTaskPending
        && ['reserved', 'locked'].includes(this.detail.vehicleInventoryStatus)
      return this.isNewPurchaseFlow(this.detail)
        && !this.isReadOnly(this.detail)
        && (this.isFreeCarOrder(this.detail) || this.detail.depositPaidTime)
        && this.detail.contractSignedTime
        && (hasNoVehicle || canReconcileExistingVehicle)
        && !this.detail.deliveredTime
    },
    canUpdateDeposit() {
      return this.isNewPurchaseFlow(this.detail)
        && !this.isReadOnly(this.detail)
        && !this.detail.depositPaidTime
        && !this.detail.deliveredTime
        && this.detail.orderStatus !== 'canceled'
        && ['wait_deposit_confirmation', 'wait_deposit'].includes(this.detail.purchaseStage)
    },
    // 新购车订单的尾款到账时间保存在 finalPaymentPaidTime；旧订单继续沿用 orderPaidTime。
    // 不能以旧字段判断新车订单，否则从牌证页跳转后详情中没有可继续登记交车资料的入口。
    canRegisterDelivery() {
      return !this.deliveryBlockingReason
    },
    deliveryBlockingReason() {
      if (!this.detail || !this.detail.id) return '订单详情尚未加载完成'
      if (this.detail.deliveredTime) return '订单已经完成正式交付'
      if (this.isCanceled(this.detail)) return '订单已经取消，不能登记交车资料'
      if (this.detail.orderStatus === 'completed') return '订单已经完成，不能重复登记交车资料'
      const paidTime = this.isNewPurchaseFlow(this.detail)
        ? this.detail.finalPaymentPaidTime
        : this.detail.orderPaidTime
      if (!paidTime) return this.isNewPurchaseFlow(this.detail)
        ? (this.detail.flowBlockingReason || '订单尾款尚未支付，暂不能登记交车资料')
        : '订单尚未完成付款，暂不能登记交车资料'
      if (this.detail.orderStatus !== 'processing') return '订单尚未进入办理中状态，请刷新订单进度后重试'
      if (this.isNewPurchaseFlow(this.detail) && this.detail.purchaseStage !== 'ready_for_delivery') {
        if (this.taskLoading) {
          return this.detail.flowBlockingReason || '正在核对车辆分配、保险、贷款和临牌等交车前置事项，请稍后刷新。'
        }
        const requiredTaskKeys = new Set([
          'payment:final_payment',
          'insurance:issue_policy',
          'vehicle:allocate_vehicle',
          ...(this.detail.paymentType === 'loan'
            ? ['finance:review_loan_materials', 'finance_payment:confirm_bank_funding']
            : [])
        ])
        const pendingTasks = (this.departmentTasks || []).filter(task =>
          requiredTaskKeys.has(`${task.departmentType}:${task.taskType}`)
          && task.taskStatus !== 'completed'
          && task.taskStatus !== 'cancelled'
          && task.taskStatus !== 'closed'
        )
        const blockers = pendingTasks.map(task => this.formatDepartmentTask(task.taskType))
        if (this.detail.licenseStatus !== 'TEMP_PLATE_COMPLETED') blockers.push('临牌审核放行')
        if (blockers.length) {
          return `暂不能登记交车资料，请先完成：${Array.from(new Set(blockers)).join('、')}。全部交车前置事项完成后，订单会进入待交车阶段。`
        }
        return this.detail.flowBlockingReason
          || '交车前置事项已完成，订单阶段尚未同步到待交车；请刷新订单，若仍未更新请联系管理员核查流程任务。'
      }
      return ''
    },
    canHandleFlowNextAction() {
      return ['BACKEND_CONTRACT_FEES', 'FINANCE_PROCESSING', 'LICENSE_ACTUAL_FEES', 'INSURANCE_ACTUAL_FEE', 'BACKEND_FINAL_FEES']
        .includes(this.detail.flowNextAction)
    },
    flowNextActionText() {
      return ({
        BACKEND_CONTRACT_FEES: '打开签约报价',
        FINANCE_PROCESSING: '去金融工单查看办理进度',
        LICENSE_ACTUAL_FEES: '去牌证工单登记订单实额',
        INSURANCE_ACTUAL_FEE: '去保险工单登记保费实额',
        BACKEND_FINAL_FEES: '打开最终费用确认'
      })[this.detail.flowNextAction] || '查看下一步'
    },
    flowResponsiblePartyText() {
      return ({
        FINANCE: '金融部',
        LICENSE: '牌证部',
        INSURANCE: '保险部',
        ORDER_OPERATOR: '订单经办人',
        OWNER: '车主',
        STORE: '门店'
      })[this.detail.flowResponsibleParty] || ''
    },
    depositMaxYuan() {
      const maximumCents = this.detail.upfrontPaymentCents == null
        ? this.detail.downPaymentCents : this.detail.upfrontPaymentCents
      return maximumCents == null ? undefined : Number(maximumCents) / 100
    },
    feeStatusHint() {
      const status = this.detail.feeAdjustmentStatus
      if (this.feeConfirmForm.contractSigned) {
        return this.feeConfirmForm.lockedFeeSnapshotComplete
          ? '购车合同已签署，五项用户应付费用已按合同锁定；仅可维护员工交付费结算。'
          : '购车合同已签署，五项用户应付费用只读；合同金额快照不完整，请核查合同资料。'
      }
      if (this.feeConfirmForm.finalPaymentPaidTime) {
        return '尾款已支付，五项用户应付费用已锁定；员工交付结算仍可按现有规则维护。'
      }
      const map = {
        collecting: '待录入：请完整维护五项用户应付费用后保存。',
        backend_confirmation_required: '待后台确认：保存后请复核并确认费用。',
        owner_confirmation_required: '待用户确认：修改任一用户费用会撤销本次后台确认。',
        confirmed: '已确认：用户已确认最终费用，可以支付尾款或首付差额。'
      }
      return map[status] || '请核对五项用户应付费用和员工交付结算。'
    }
  },
  created() {
    this.getList()
    this.openOrderFromRoute()
  },
  watch: {
    $route() {
      this.openOrderFromRoute()
    }
  },
  methods: {
    contractFeeStatusText(status) {
      return ({ pending_claim: '待领取录价', owner_confirmation_required: '待车主确认', confirmed: '车主已确认' })[status] || '-'
    },
    displayLockedFee(value) {
      return value === null || value === undefined ? '—' : Number(value).toFixed(2)
    },
    lockedCentsToYuan(value) {
      return value === null || value === undefined ? null : this.centsToYuan(value)
    },
    needsDepositSetup(row) {
      return this.isNewPurchaseFlow(row)
        && row.depositAmountCents == null
        && !row.depositPaidTime
        && ['wait_deposit_confirmation', 'wait_deposit'].includes(row.purchaseStage)
        && !['canceled', 'cancelled'].includes(row.orderStatus)
    },
    openOrderFromRoute() {
      const orderId = Number(this.$route.query.id)
      if (Number.isInteger(orderId) && orderId > 0) {
        this.openDeliveryFromRoute = this.$route.query.action === 'delivery'
        this.openFeesFromRoute = this.$route.query.action === 'fees'
        this.handleView({ id: orderId })
      }
    },
    handleGifts(row) {
      this.$router.push({ name: 'CarGiftAdmin', query: { orderId: row.id, orderNo: row.orderNo } })
    },
    getList() {
      this.loading = true
      listCarOrder(this.queryParams).then(response => {
        const page = response.data || {}
        this.orderList = page.records || []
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
      this.queryParams.adminDeleted = '0'
      this.getList()
    },
    formatOrderStatus(value) {
      const item = this.orderStatusOptions.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    orderStatusType(value) {
      if (value === 'completed') {
        return 'success'
      }
      if (value === 'processing') {
        return 'warning'
      }
      if (value === 'canceled') {
        return 'danger'
      }
      return 'info'
    },
    isNewPurchaseFlow(order) {
      return Boolean(order && ['new_car', 'used_car'].includes(order.orderType)
        && (order.purchaseStage || order.depositAmountCents !== undefined && order.depositAmountCents !== null
          || this.isFreeCarOrder(order)))
    },
    isFreeCarOrder(order) {
      return Boolean(order && (order.paymentType === 'free_car' || order.paymentType === 'FREE_CAR'))
    },
    formatPurchaseStage(value) {
      const map = {
        wait_deposit_confirmation: '等待确认定金',
        wait_deposit: '待支付定金',
        wait_contract: '待签署合同',
        wait_contract_signing: '待签署合同',
        wait_material: '待提交贷款资料',
        wait_materials: '待提交购车资料',
        wait_finance: '贷款审核及放款中',
        wait_loan_review: '贷款审核中',
        wait_bank_funding: '等待银行放款',
        wait_actual_fees: '待登记最终费用',
        wait_backend_fee_confirmation: '待后台确认最终费用',
        wait_owner_fee_confirmation: '待车主确认最终费用',
        wait_final_payment: '待支付尾款',
        wait_vehicle: '待分配实车',
        wait_invoice: '待开购车发票',
        wait_temp_plate: '待办临牌',
        wait_delivery: '待提车',
        ready_for_delivery: '待确认交付',
        awaiting_owner_delivery_confirmation: '待客户确认提车',
        delivered: '已交付',
        free_car_license_pending: '免费车牌证办理中'
      }
      if (!value) {
        return '-'
      }
      if (map[value]) {
        return map[value]
      }
      // purchaseStage 是后端业务状态码，后台只展示面向业务人员的中文阶段名称。
      // 未识别编码可能来自历史订单或后续新增流程，统一以中文兜底，避免原始英文编码直接暴露在界面中。
      return value.indexOf('free_car_') === 0 ? '免费车流程处理中' : '购车流程处理中'
    },
    formatVehicleStatus(value) {
      return ({
        available: '可售',
        reserved: '支付中预占',
        locked: '已锁定',
        delivered: '已交付',
        unavailable: '不可售'
      })[value] || (value ? '未绑定' : '未绑定')
    },
    vehicleStatusType(value) {
      return value === 'available' ? 'success' : ['reserved', 'locked'].includes(value) ? 'warning' : value === 'delivered' ? 'info' : 'danger'
    },
    canReleaseVehicle() {
      return this.isNewPurchaseFlow(this.detail)
        && !this.isReadOnly(this.detail)
        && ['reserved', 'locked'].includes(this.detail.vehicleInventoryStatus)
        && !this.detail.deliveredTime
        && !this.detail.contractSignedTime
        && this.detail.orderStatus !== 'canceled'
    },
    canCancelBeforeDepositConfirmation(order) {
      return Boolean(order
        && !this.isReadOnly(order)
        && ['new_car', 'used_car'].includes(order.orderType)
        && order.purchaseStage === 'wait_deposit_confirmation'
        && order.depositAmountCents == null
        && order.vehicleId == null
        && !order.depositPaidTime
        && !order.finalPaymentPaidTime
        && !order.orderPaidTime
        && !order.contractSignedTime
        && !order.deliveredTime
        && order.orderStatus !== 'canceled'
        && order.orderStatus !== 'cancelled')
    },
    canRefundDeposit(order) {
      return Boolean(order
        && !this.isReadOnly(order)
        && ['new_car', 'used_car'].includes(order.orderType)
        && order.depositPaidTime
        && !order.finalPaymentPaidTime
        && !order.orderPaidTime
        && !order.contractSignedTime
        && !order.deliveredTime
        && order.orderStatus !== 'canceled'
        && order.orderStatus !== 'cancelled')
    },
    isCanceled(order) {
      return Boolean(order && ['canceled', 'cancelled'].includes(String(order.orderStatus || '').toLowerCase()))
    },
    isReadOnly(order) {
      return Boolean(order && (order.readOnly === true || order.adminDeleted === '1' || this.isCanceled(order)))
    },
    formatPaymentType(value, order) {
      if (this.isFreeCarOrder(order)) {
        return '免费车'
      }
      if (value === 'full') {
        return '全款'
      }
      if (value === 'loan') {
        return '贷款'
      }
      if (value === 'free_car' || value === 'FREE_CAR') {
        return '免费车'
      }
      return value || '-'
    },
    formatServiceFeeStatus(value) {
      const map = {
        UNSETTLED: '未结算',
        SETTLED: '已结算',
        unsettled: '未结算',
        settled: '已结算'
      }
      return map[value] || value || '-'
    },
    formatPaymentStatus(value) {
      const map = {
        PENDING: '待支付',
        PAID: '已支付',
        REFUNDING: '退款中',
        REFUNDED: '已退款',
        CLOSED: '已关闭'
      }
      return map[value] || value || '-'
    },
    serviceFeeStatusType(value) {
      return value === 'SETTLED' || value === 'settled' ? 'success' : 'info'
    },
    formatDepartment(value) {
      const map = {
        finance: '金融审核',
        finance_payment: '银行放款',
        insurance: '保险',
        license: '牌证',
        payment: '财务收款',
        vehicle: '车辆调度',
        delivery: '车辆交付'
      }
      return map[value] || value || '-'
    },
    formatDepartmentTask(value) {
      const map = {
        confirm_deposit_amount: '确认订单定金',
        review_loan_materials: '审核贷款资料',
        confirm_bank_funding: '确认银行放款',
        issue_policy: '出具保险保单',
        register_vehicle: '办理车辆上牌',
        final_payment: '确认尾款到账',
        allocate_vehicle: '分配订单实车',
        owner_handover: '完成车主交付'
      }
      return map[value] || value || '-'
    },
    formatDepartmentTaskStatus(value) {
      const map = {
        pending: '待处理',
        processing: '处理中',
        blocked: '前置阻塞',
        completed: '已完成',
        rejected: '已驳回',
        canceled: '已取消',
        cancelled: '已取消',
        closed: '已关闭',
        skipped: '已跳过'
      }
      return value ? (map[value] || '未知状态') : '-'
    },
    departmentTaskStatusType(value) {
      const map = {
        completed: 'success',
        processing: 'warning',
        blocked: 'danger',
        rejected: 'danger',
        pending: 'info'
      }
      return map[value] || 'info'
    },
    formatBlockingReason(value) {
      const map = {
        'Waiting for finance approval': '等待贷款审批通过',
        'Waiting for final landed fees confirmation': '等待最终落地费用确认',
        'Waiting for finance/payment, insurance, license and vehicle allocation': '等待贷款或尾款、保险、牌证和配车流程完成'
      }
      return map[value] || value || '-'
    },
    // 部门菜单会按组织结构嵌套，完整 URL 不能写死；根据当前账号实际加载的动态路由解析页面路径。
    resolveBusinessMenuPath(menuPath) {
      const normalizedMenuPath = String(menuPath || '').replace(/^\/+|\/+$/g, '')
      if (!normalizedMenuPath) {
        return null
      }
      const findRoutePath = (routes, basePath = '/') => {
        for (const route of routes || []) {
          if (!route || !route.path || route.path === '*') {
            continue
          }
          const fullPath = route.path.startsWith('/')
            ? route.path.replace(/\/{2,}/g, '/')
            : `${basePath.replace(/\/+$/g, '')}/${route.path.replace(/^\/+/, '')}`.replace(/\/{2,}/g, '/')
          const normalizedFullPath = fullPath.replace(/^\/+|\/+$/g, '')
          if (normalizedFullPath === normalizedMenuPath || normalizedFullPath.endsWith(`/${normalizedMenuPath}`)) {
            return fullPath
          }
          const childPath = findRoutePath(route.children, fullPath)
          if (childPath) {
            return childPath
          }
        }
        return null
      }
      return findRoutePath(this.$store.state.permission.routes)
    },
    // 仅为已有且具备权限的部门办理页面提供入口。配车由当前订单页执行，尾款收款和车辆交付暂无可按订单定位的独立办理页面。
    departmentTaskNavigation(task) {
      const taskKey = `${task.departmentType}:${task.taskType}`
      const orderNo = this.detail.orderNo
      const routes = {
        'finance:review_loan_materials': { menuPath: 'dist-finance-case', permission: 'dist:finance:list' },
        'finance_payment:confirm_bank_funding': { menuPath: 'dist-finance-case', permission: 'dist:finance:list' },
        'insurance:issue_policy': { menuPath: 'dist-insurance', permission: 'dist:insurance:list' },
        'license:register_vehicle': { menuPath: 'carOrderLicense/handling', permission: 'dist:car-order-license:list' }
      }
      const target = routes[taskKey]
      if (!target) {
        return null
      }
      const resolvedPath = this.resolveBusinessMenuPath(target.menuPath)
      return resolvedPath ? { ...target, path: resolvedPath, query: { orderNo } } : null
    },
    canNavigateDepartmentTask(task) {
      const target = this.departmentTaskNavigation(task)
      if (!target) {
        return false
      }
      const permissions = this.$store.getters.permissions || []
      return permissions.includes('*:*:*') || permissions.includes(target.permission)
    },
    navigateDepartmentTask(task) {
      const target = this.departmentTaskNavigation(task)
      if (!target) {
        return
      }
      const openTarget = () => {
        this.pendingDepartmentRoute = {
          path: target.path,
          query: target.query
        }
        this.detailOpen = false
      }
      // 详情里的牌证任务入口也需要确保工单存在；创建接口按订单幂等，已有工单只返回原记录。
      if (task.departmentType === 'license' && task.taskType === 'register_vehicle' && this.detail && this.detail.id) {
        createCarOrderLicense(this.detail.id).then(openTarget)
        return
      }
      openTarget()
    },
    handleDepartmentDialogClosed() {
      if (!this.pendingDepartmentRoute) {
        return
      }
      const target = this.pendingDepartmentRoute
      this.pendingDepartmentRoute = null
      this.$router.push({
        path: target.path,
        query: target.query
      })
    },
    fenToYuan(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return (Number(value) / 100).toFixed(2)
    },
    displayDepositAmount(value) {
      return value === undefined || value === null || value === '' ? '待确认' : this.fenToYuan(value)
    },
    // 页面按元录入以符合财务人员的使用习惯；接口和数据库继续使用整数分，避免小数金额参与后端计算。
    centsToYuan(value) {
      if (value === undefined || value === null || value === '') {
        return 0
      }
      return Number(value) / 100
    },
    // 最终核定金额一旦存在（包括明确核定为 0 元），必须优先展示；只有尚未核定时才以创建订单时的报价快照作为录入建议。
    feeCentsToYuan(confirmedCents, quotedCents) {
      const cents = confirmedCents === undefined || confirmedCents === null || confirmedCents === ''
        ? quotedCents : confirmedCents
      return this.centsToYuan(cents)
    },
    yuanToCents(value) {
      if (value === undefined || value === null || value === '') {
        return undefined
      }
      return Math.round(Number(value) * 100)
    },
    handleView(row) {
      getCarOrder(row.id).then(response => {
        this.detail = response.data || {}
        this.payment = {}
        this.departmentTasks = []
        this.detailOpen = true
        if (this.openFeesFromRoute) {
          this.openFeesFromRoute = false
          this.$nextTick(() => this.handleFeeConfirmation(this.detail))
        }
        if (this.openDeliveryFromRoute) {
          this.openDeliveryFromRoute = false
          this.$nextTick(() => {
            if (this.canRegisterDelivery) {
              this.handleDelivery(this.detail)
            } else {
              this.$modal.msgWarning(this.deliveryBlockingReason)
            }
          })
        }
        // 新购车流程由定金和尾款两笔通用支付组成，不能再读取或操作旧整单流水。
        if (this.isNewPurchaseFlow(this.detail)) {
          this.loadDepartmentTasks(row.id)
        } else {
          this.loadPayment(row.id)
        }
      })
    },
    loadPayment(orderId) {
      getCarOrderPayment(orderId).then(response => {
        this.payment = response.data || {}
      })
    },
    loadDepartmentTasks(orderId) {
      this.taskLoading = true
      getOrderDepartmentTasks(orderId).then(response => {
        this.departmentTasks = response.data || []
      }).finally(() => {
        this.taskLoading = false
      })
    },
    handleCreatePayment(row) {
      createCarOrderPayment(row.id).then(response => {
        this.payment = response.data || {}
        this.$modal.msgSuccess('已生成模拟支付流水')
      })
    },
    handleMockPayment(row) {
      this.$modal.confirm('确认模拟该订单支付成功吗？').then(() => {
        return confirmMockCarOrderPayment(row.id)
      }).then(() => {
        this.$modal.msgSuccess('模拟支付成功，订单进入待交付流程')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleRefundPayment(row) {
      this.$prompt('请输入退款原因', '退款', {
        inputPattern: /\S+/,
        inputErrorMessage: '退款原因不能为空'
      }).then(({ value }) => {
        return refundCarOrderPayment(row.id, { amountCents: this.payment.amountCents, reason: value })
      }).then(() => {
        this.$modal.msgSuccess('退款成功，订单已恢复待处理状态')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleClaim(row) {
      getCarOrder(row.id).then(response => {
        const order = response.data || {}
        if (order.contractFeeFlowVersion === 2) {
          this.openContractQuoteForm(order, row.handlerSysUserId)
          return
        }
        this.$modal.confirm('确认领取订单“' + row.orderNo + '”吗？').then(() => claimCarOrder(row.id)).then(() => {
          this.$modal.msgSuccess('领取成功')
          this.getList()
        }).catch(() => {})
      })
    },
    handleSetDepositFromList(row) {
      getCarOrder(row.id).then(response => {
        this.detail = response.data || {}
        this.payment = {}
        if (!this.canUpdateDeposit) {
          this.$modal.msgWarning('该订单当前状态不可设置定金，请刷新订单后重试')
          return
        }
        this.handleDepositAmount(this.detail)
      })
    },
    handleContractQuote(row) {
      getCarOrder(row.id).then(response => this.openContractQuoteForm(response.data || {}, row.handlerSysUserId))
    },
    openContractQuoteForm(order, listHandlerSysUserId) {
      if (order.contractFeeFlowVersion !== 2) return
      this.contractQuoteViewOnly = Boolean(order.contractSignedTime)
      // 详情接口的经办人字段可能与列表投影不同步；用户是从已领取订单入口打开时，保留列表的状态判断。
      this.contractQuoteAlreadyClaimed = Boolean(order.handlerSysUserId || listHandlerSysUserId)
      this.contractQuoteForm = {
        id: order.id,
        orderNo: order.orderNo,
        handlerSysUserId: order.handlerSysUserId,
        contractFeeRevision: Number(order.contractFeeRevision || 0),
        customerServiceFeeYuan: order.contractCustomerServiceFeeCents == null ? null : this.centsToYuan(order.contractCustomerServiceFeeCents),
        gpsFeeYuan: order.contractGpsFeeCents == null ? null : this.centsToYuan(order.contractGpsFeeCents),
        purchaseTaxYuan: this.feeCentsToYuan(order.contractPurchaseTaxCents, order.quotedPurchaseTaxCents),
        insuranceYuan: this.feeCentsToYuan(order.contractInsuranceCents, order.quotedInsuranceCents),
        licenseFeeYuan: this.feeCentsToYuan(order.contractLicenseFeeCents, order.quotedLicenseFeeCents),
        initialCustomerServiceFeeCents: 0,
        initialGpsFeeCents: 0,
        initialPurchaseTaxCents: order.quotedPurchaseTaxCents,
        initialInsuranceCents: order.quotedInsuranceCents,
        initialLicenseFeeCents: order.quotedLicenseFeeCents
      }
      this.contractQuoteOpen = true
    },
    submitContractQuote() {
      if (this.contractQuoteViewOnly) return
      const form = this.contractQuoteForm
      const values = this.contractQuoteFields.map(field => form[field.key])
      if (values.some(value => value === null || value === undefined || value === '' ||
        !Number.isFinite(Number(value)) || Number(value) < 0 || Number(value) > 10000000)) {
        this.$modal.msgWarning('请逐项填写0至1000万元之间的五项签约报价')
        return
      }
      const payload = {
        contractFeeRevision: form.contractFeeRevision,
        customerServiceFeeCents: this.yuanToCents(form.customerServiceFeeYuan),
        gpsFeeCents: this.yuanToCents(form.gpsFeeYuan),
        purchaseTaxCents: this.yuanToCents(form.purchaseTaxYuan),
        insuranceCents: this.yuanToCents(form.insuranceYuan),
        licenseFeeCents: this.yuanToCents(form.licenseFeeYuan)
      }
      this.contractQuoteSaving = true
      claimCarOrder(form.id, payload).then(() => {
        this.$modal.msgSuccess('签约报价已保存，等待车主确认')
        this.contractQuoteOpen = false
        this.getList()
        if (this.detailOpen && this.detail.id === form.id) this.handleView({ id: form.id })
      }).finally(() => { this.contractQuoteSaving = false })
    },
    handleReleaseVehicle(row) {
      this.$prompt('请输入释放原因', '释放车辆并取消订单', {
        inputPattern: /\S+/,
        inputErrorMessage: '释放原因不能为空'
      }).then(({ value }) => {
        return releaseCarOrderVehicle(row.id, value)
      }).then(() => {
        this.$modal.msgSuccess('车辆已释放，订单已取消')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleRefundDeposit(row) {
      this.$prompt('请输入退定金原因', '退定金并取消订单', {
        inputPattern: /\S+/,
        inputErrorMessage: '退定金原因不能为空'
      }).then(({ value }) => {
        return refundCarOrderDepositAndCancel(row.id, value)
      }).then(() => {
        this.$modal.msgSuccess('定金已退回，订单已取消')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleCancelBeforeDepositConfirmation(row) {
      this.$prompt('请输入取消原因', '取消订单', {
        inputPattern: /\S+/,
        inputErrorMessage: '取消原因不能为空'
      }).then(({ value }) => {
        return cancelCarOrderBeforeDepositConfirmation(row.id, value)
      }).then(() => {
        this.$modal.msgSuccess('订单已取消')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleHide(row) {
      this.$modal.confirm('确认隐藏订单“' + row.orderNo + '”吗？仅从后台默认列表移除，订单数据、用户端历史和分佣记录均会保留。').then(() => {
        return hideCarOrder(row.id)
      }).then(() => {
        this.$modal.msgSuccess('订单已隐藏')
        this.getList()
      }).catch(() => {})
    },
    handleRestore(row) {
      this.$modal.confirm('确认恢复订单“' + row.orderNo + '”在后台订单中心显示吗？').then(() => {
        return restoreCarOrder(row.id)
      }).then(() => {
        this.$modal.msgSuccess('订单已恢复显示')
        this.getList()
      }).catch(() => {})
    },
    handlePayment(row) {
      this.$prompt('请输入实际收款时间，格式：yyyy-MM-dd HH:mm:ss', '确认收款', {
        inputValue: this.currentDateTime(),
        inputPattern: /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/,
        inputErrorMessage: '时间格式应为 yyyy-MM-dd HH:mm:ss'
      }).then(({ value }) => {
        return confirmCarOrderPayment(row.id, { id: row.id, paidTime: value })
      }).then(() => {
        this.$modal.msgSuccess('已确认收款，订单进入待交付流程')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    handleDelivery(row) {
      if (!this.canRegisterDelivery) {
        this.$modal.msgWarning(this.deliveryBlockingReason)
        return
      }
      this.deliveryForm = {
        orderId: row.id,
        deliveredTime: this.currentDateTime(),
        deliveryEmployeeUserId: row.deliveryBeneficiaryUserId || undefined
      }
      this.deliveryOpen = true
      this.deliveryRecord = null
      this.deliverySubmitting = false
      this.customMaterialName = ''
      this.$nextTick(() => this.$refs.deliveryForm && this.$refs.deliveryForm.clearValidate())
      this.loadDeliveryEmployees(row.id)
      getCarOrderDeliveryRecord(row.id).then(response => {
        this.deliveryRecord = response.data || null
        if (this.deliveryRecord && this.deliveryRecord.actualDeliveryTime) {
          this.deliveryForm.deliveredTime = this.deliveryRecord.actualDeliveryTime
          this.deliveryForm.deliveryEmployeeUserId = this.deliveryRecord.deliveryEmployeeUserId
        }
      })
    },
    materialsOf(type) { return (this.deliveryRecord && this.deliveryRecord.materials || []).filter(item => item.materialType === type) },
    deliveryStatusText(status) {
      return { DRAFT: '草稿', PENDING_OWNER_CONFIRMATION: '待客户确认', OWNER_REJECTED: '客户退回', OWNER_CONFIRMED: '客户已确认' }[status] || status
    },
    createDeliveryRectification() {
      this.$modal.confirm('将复制上一轮交车信息和资料创建新的整改版本，历史版本不会被修改。是否继续？').then(() => {
        return createCarOrderDeliveryRectificationDraft(this.deliveryForm.orderId)
      }).then(response => {
        this.deliveryRecord = response.data || null
        if (this.deliveryRecord) {
          this.deliveryForm.deliveredTime = this.deliveryRecord.actualDeliveryTime
          this.deliveryForm.deliveryEmployeeUserId = this.deliveryRecord.deliveryEmployeeUserId
        }
        this.$modal.msgSuccess('整改版本已创建，请补充后重新提交')
      }).catch(() => {})
    },
    uploadDeliveryMaterial(request, materialType) {
      if (!this.canRegisterDelivery) {
        this.$modal.msgWarning(this.deliveryBlockingReason)
        this.refreshDetailAndList(this.deliveryForm.orderId)
        if (request && request.onError) request.onError(new Error(this.deliveryBlockingReason))
        return
      }
      const materialName = materialType === 'CUSTOM' ? this.customMaterialName.trim() : ''
      if (materialType === 'CUSTOM' && !materialName) { this.$modal.msgWarning('请先填写自定义资料名称'); return }
      this.$refs.deliveryForm.validate(valid => {
        if (!valid) return
        saveCarOrderDeliveryDraft(this.deliveryForm.orderId, this.deliveryForm).then(() => {
          return uploadCarOrderDeliveryMaterial(this.deliveryForm.orderId, materialType, materialName, request.file)
        }).then(() => {
          this.customMaterialName = ''
          this.$modal.msgSuccess('资料已上传')
          return getCarOrderDeliveryRecord(this.deliveryForm.orderId)
        }).then(response => { this.deliveryRecord = response.data || null }).catch(() => {})
      })
    },
    previewDeliveryMaterial(material) {
      previewCarOrderDeliveryMaterial(this.deliveryForm.orderId, material.id).then(response => {
        window.open(response.data, '_blank', 'noopener')
      })
    },
    deleteDeliveryMaterial(material) {
      this.$modal.confirm('确认删除当前草稿中的“' + (material.fileName || material.materialName) + '”吗？').then(() => {
        return deleteCarOrderDeliveryMaterial(this.deliveryForm.orderId, material.id)
      }).then(() => {
        this.$modal.msgSuccess('资料已删除')
        return getCarOrderDeliveryRecord(this.deliveryForm.orderId)
      }).then(response => {
        this.deliveryRecord = response.data || null
      }).catch(() => {})
    },
    loadDeliveryEmployees(orderId) {
      this.deliveryEmployeeLoading = true
      this.deliveryEmployees = []
      // 员工范围由订单接口按门店和任职有效期计算，前端只显示姓名并提交对应的原始用户 ID。
      getCarOrderDeliveryEmployees(orderId).then(response => {
        this.deliveryEmployees = response.data || []
      }).finally(() => {
        this.deliveryEmployeeLoading = false
      })
    },
    submitDelivery() {
      if (this.deliverySubmitting) return
      if (!this.canRegisterDelivery) {
        this.$modal.msgWarning(this.deliveryBlockingReason)
        this.refreshDetailAndList(this.deliveryForm.orderId)
        return
      }
      this.$refs.deliveryForm.validate(valid => {
        if (!valid) {
          return
        }
        this.deliverySubmitting = true
        saveCarOrderDeliveryDraft(this.deliveryForm.orderId, this.deliveryForm).then(() => {
          return confirmCarOrderDelivery(this.deliveryForm.orderId)
        }).then(() => {
          this.$modal.msgSuccess('交车资料已提交，等待客户确认提车')
          this.deliveryOpen = false
          this.refreshDetailAndList(this.deliveryForm.orderId)
        }).catch(error => {
          if (!error || !error.__alreadyNotified) {
            this.$modal.msgWarning(error && error.message ? error.message : '交车资料提交失败，请刷新订单后重试')
          }
          this.refreshDetailAndList(this.deliveryForm.orderId)
        }).finally(() => {
          this.deliverySubmitting = false
        })
      })
    },
    handleFeeConfirmation(row) {
      // 列表返回的是管理摘要，打开确认弹窗前必须读取完整快照和费用版本。
      getCarOrder(row.id).then(response => {
        const order = response.data || {}
        const contractSigned = Boolean(order.contractSignedTime)
        const lockedFees = [
          order.contractCustomerServiceFeeCents,
          order.contractGpsFeeCents,
          order.contractFeeFlowVersion === 2 ? order.contractPurchaseTaxCents : order.confirmedPurchaseTaxCents,
          order.contractFeeFlowVersion === 2 ? order.contractInsuranceCents : order.confirmedInsuranceCents,
          order.contractFeeFlowVersion === 2 ? order.contractLicenseFeeCents : order.confirmedLicenseFeeCents
        ]
        const currentFees = [order.customerServiceFeeCents, order.gpsFeeCents,
          order.confirmedPurchaseTaxCents, order.confirmedInsuranceCents, order.confirmedLicenseFeeCents]
        // 签约快照作为新流程只读金额；旧流程没有快照时回退到当前最终费用，并保留缺项核查提示。
        const lockedFeeValues = lockedFees.map((fee, index) => fee == null ? currentFees[index] : fee)
        this.detail = order
        this.feeConfirmForm = {
          orderId: order.id,
          orderNo: order.orderNo,
          feeRevision: Number(order.feeRevision || 0),
          customerServiceFeeYuan: contractSigned ? this.lockedCentsToYuan(lockedFeeValues[0]) : this.centsToYuan(order.customerServiceFeeCents),
          gpsFeeYuan: contractSigned ? this.lockedCentsToYuan(lockedFeeValues[1]) : this.centsToYuan(order.gpsFeeCents),
          purchaseTaxYuan: contractSigned ? this.lockedCentsToYuan(lockedFeeValues[2]) : this.feeCentsToYuan(order.confirmedPurchaseTaxCents, order.contractFeeFlowVersion === 2 ? order.contractPurchaseTaxCents : order.quotedPurchaseTaxCents),
          insuranceYuan: contractSigned ? this.lockedCentsToYuan(lockedFeeValues[3]) : this.feeCentsToYuan(order.confirmedInsuranceCents, order.contractFeeFlowVersion === 2 ? order.contractInsuranceCents : order.quotedInsuranceCents),
          licenseFeeYuan: contractSigned ? this.lockedCentsToYuan(lockedFeeValues[4]) : this.feeCentsToYuan(order.confirmedLicenseFeeCents, order.contractFeeFlowVersion === 2 ? order.contractLicenseFeeCents : order.quotedLicenseFeeCents),
          employeeDeliveryFeeYuan: this.centsToYuan(order.serviceFee),
          employeeDeliveryFeeStatus: order.serviceFeeStatus === 'settled'
            ? 'SETTLED' : (order.serviceFeeStatus === 'unsettled' ? 'UNSETTLED' : (order.serviceFeeStatus || 'UNSETTLED')),
          finalPaymentPaidTime: order.finalPaymentPaidTime,
          contractSigned,
          lockedFeeSnapshotComplete: lockedFeeValues.every(value => value !== null && value !== undefined)
        }
        this.feeConfirmOpen = true
      })
    },
    handleFlowNextAction() {
      if (this.detail.flowNextAction === 'BACKEND_CONTRACT_FEES') {
        this.handleContractQuote(this.detail)
        return
      }
      if (this.detail.flowNextAction === 'BACKEND_FINAL_FEES') {
        this.handleFeeConfirmation(this.detail)
        return
      }
      if (this.detail.flowNextAction === 'LICENSE_ACTUAL_FEES') {
        const licensePath = this.resolveBusinessMenuPath('carOrderLicense/handling')
        if (!licensePath) {
          this.$modal.msgWarning('当前账号未加载牌证办理菜单，请联系牌证部登记购置税和上牌服务费')
          return
        }
        this.detailOpen = false
        this.$router.push({ path: licensePath, query: { orderNo: this.detail.orderNo, action: 'fees' } })
        return
      }
      const routeByAction = {
        FINANCE_PROCESSING: { menuPath: 'dist-finance-case', label: '金融办理' },
        INSURANCE_ACTUAL_FEE: { menuPath: 'dist-insurance', label: '保险办理' }
      }
      const target = routeByAction[this.detail.flowNextAction]
      if (!target) return
      const path = this.resolveBusinessMenuPath(target.menuPath)
      if (!path) {
        this.$modal.msgWarning(`当前账号未加载${target.label}菜单，请联系对应部门处理`)
        return
      }
      this.detailOpen = false
      this.$router.push({ path, query: { orderNo: this.detail.orderNo } })
    },
    finalFeePayload() {
      // 签约后锁定值缺失时仍提交合法占位金额以支持员工结算；服务端不会据此写入客户费用。
      const signedFeeCents = value => {
        const cents = this.yuanToCents(value)
        return this.feeConfirmForm.contractSigned && cents === undefined ? 0 : cents
      }
      return {
        feeRevision: this.feeConfirmForm.feeRevision,
        customerServiceFeeCents: signedFeeCents(this.feeConfirmForm.customerServiceFeeYuan),
        gpsFeeCents: signedFeeCents(this.feeConfirmForm.gpsFeeYuan),
        purchaseTaxCents: signedFeeCents(this.feeConfirmForm.purchaseTaxYuan),
        insuranceCents: signedFeeCents(this.feeConfirmForm.insuranceYuan),
        licenseFeeCents: signedFeeCents(this.feeConfirmForm.licenseFeeYuan),
        employeeDeliveryFeeCents: this.yuanToCents(this.feeConfirmForm.employeeDeliveryFeeYuan),
        employeeDeliveryFeeStatus: this.feeConfirmForm.employeeDeliveryFeeStatus
      }
    },
    applySavedFees(response, message) {
      this.detail = response.data || this.detail
      this.feeConfirmForm.feeRevision = Number(this.detail.feeRevision || this.feeConfirmForm.feeRevision)
      this.feeConfirmForm.finalPaymentPaidTime = this.detail.finalPaymentPaidTime
      this.$modal.msgSuccess(message)
      this.getList()
    },
    saveFeeConfirmation() {
      saveOrderFinalFees(this.feeConfirmForm.orderId, this.finalFeePayload()).then(response => {
        this.applySavedFees(response, '费用已保存，等待后台确认')
      })
    },
    confirmFeeConfirmation() {
      this.$modal.confirm('确认后将把当前五项用户费用提交给购车人确认，是否继续？').then(() => {
        return confirmOrderFinalFees(this.feeConfirmForm.orderId, this.finalFeePayload())
      }).then(response => {
        this.applySavedFees(response, '费用已确认，等待购车人确认最终金额')
      }).catch(() => {})
    },
    handleDepositAmount(row) {
      this.depositForm = {
        id: row.id,
        orderNo: row.orderNo,
        depositAmountYuan: row.depositAmountCents == null ? undefined : this.centsToYuan(row.depositAmountCents),
        originalAmountCents: row.depositAmountCents
      }
      this.depositOpen = true
      this.$nextTick(() => this.$refs.depositForm && this.$refs.depositForm.clearValidate())
    },
    submitDepositAmount() {
      this.$refs.depositForm.validate(valid => {
        if (!valid) {
          return
        }
        const depositAmountCents = this.yuanToCents(this.depositForm.depositAmountYuan)
        const maximumCents = this.detail.upfrontPaymentCents == null
          ? this.detail.downPaymentCents : this.detail.upfrontPaymentCents
        if (!Number.isInteger(depositAmountCents) || depositAmountCents <= 0) {
          this.$modal.msgError('定金金额必须大于0')
          return
        }
        if (maximumCents != null && depositAmountCents > Number(maximumCents)) {
          this.$modal.msgError('定金金额不能超过订单当前应自付总额')
          return
        }
        this.$modal.confirm(`确认将订单定金设置为 ${this.fenToYuan(depositAmountCents)} 元吗？`).then(() => {
          return updateOrderDepositAmount(this.depositForm.id, { depositAmountCents })
        }).then(() => {
          this.$modal.msgSuccess(this.depositForm.originalAmountCents == null ? '定金已确认，车主现在可以支付' : '定金已调整，原待支付流水已关闭')
          this.depositOpen = false
          this.refreshDetailAndList(this.depositForm.id)
        }).catch(() => {})
      })
    },
    handleAllocateVehicle(row) {
      this.$modal.confirm(row.vehicleId
        ? '确认将订单已预占或锁定的实车同步为已分配状态吗？'
        : '确认按订单车型、门店和颜色锁定一辆可用实车吗？').then(() => {
        return allocateCarOrderVehicle(row.id)
      }).then(() => {
        this.$modal.msgSuccess(row.vehicleId ? '车辆分配状态已同步' : '实车分配成功')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    refreshDetailAndList(orderId) {
      this.getList()
      getCarOrder(orderId).then(response => {
        this.detail = response.data || {}
        if (this.isNewPurchaseFlow(this.detail)) {
          this.payment = {}
          this.loadDepartmentTasks(orderId)
        } else {
          this.departmentTasks = []
          this.loadPayment(orderId)
        }
      })
    },
    currentDateTime() {
      const date = new Date()
      const pad = value => String(value).padStart(2, '0')
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
    },
    handleLicense(row) {
      this.$modal.confirm('确认将订单“' + row.orderNo + '”转入牌证办理？').then(() => {
        // 免费车与普通购车统一从订单快照读取已分配实车并创建牌证工单。
        return createCarOrderLicense(row.id)
      }).then(() => {
        this.$modal.msgSuccess('已进入牌证办理')
        const licensePath = this.resolveBusinessMenuPath('carOrderLicense/handling')
        if (!licensePath) {
          this.$modal.msgWarning('当前账号未加载牌证办理菜单，请从牌证部菜单进入')
          return
        }
        this.$router.push({ path: licensePath, query: { orderNo: row.orderNo } })
      }).catch(() => {})
    },
    handleVehicleArchive(row) {
      const archivePath = this.resolveBusinessMenuPath('vehicleArchive')
      if (!archivePath) {
        this.$modal.msgWarning('当前账号未加载车辆档案菜单，请联系管理员分配档案查询权限')
        return
      }
      this.$router.push({ path: archivePath, query: { orderId: row.id, orderNo: row.orderNo } })
    },
  }
}
</script>

<style scoped>
.mb12 {
  margin-bottom: 12px;
}

.flow-guidance {
  margin-top: 14px;
}

.flow-guidance__missing {
  margin-top: 6px;
  color: #606266;
  line-height: 20px;
  overflow-wrap: anywhere;
}

.flow-guidance__owner {
  color: #303133;
  line-height: 20px;
}

.preview-remark {
  color: #909399;
  font-size: 12px;
  line-height: 1.4;
  margin-top: 4px;
}

.payment-time {
  color: #909399;
  font-size: 12px;
  line-height: 1.4;
  margin-top: 4px;
}

.detail-section-title {
  color: #303133;
  font-size: 14px;
  font-weight: 600;
  margin: 18px 0 10px;
}

.form-tip {
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
  margin-top: 4px;
}

.fee-form-section {
  color: #303133;
  font-size: 14px;
  font-weight: 600;
  margin: 18px 0 12px;
}

.delivery-materials {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid #ebeef5;
}

.delivery-materials__title {
  margin-bottom: 10px;
  color: #303133;
  font-size: 14px;
  font-weight: 600;
}

.delivery-material-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-height: 34px;
  margin-bottom: 8px;
}

.delivery-material-row > span:first-child {
  width: 78px;
  color: #606266;
  font-size: 13px;
}

.delivery-material-row--custom .el-input {
  width: 250px;
}

.delivery-material-row--custom-record > span:first-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.delivery-material-file {
  display: inline-flex;
  align-items: center;
  max-width: 230px;
  border: 1px solid #dcdfe6;
  border-radius: 3px;
  padding: 0 4px 0 8px;
}

.delivery-material-file .el-button--text {
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.delivery-material-file__delete {
  margin-left: 2px;
  color: #f56c6c;
}

.delivery-material-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.delivery-material-list__item {
  max-width: 230px;
  overflow: hidden;
  padding: 5px 8px;
  border-radius: 3px;
  color: #409eff;
  background: #ecf5ff;
  cursor: pointer;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.delivery-history {
  margin-top: 16px;
}

.delivery-history__item + .delivery-history__item {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #ebeef5;
}

.delivery-history__reason {
  display: block;
  margin-top: 6px;
  color: #e6a23c;
  font-size: 12px;
}
</style>

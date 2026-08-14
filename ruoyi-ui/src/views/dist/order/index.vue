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
          <el-tag v-if="isNewPurchaseFlow(scope.row)" size="small" effect="plain">{{ formatPurchaseStage(scope.row.purchaseStage) }}</el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="尾款状态" align="center" width="165">
        <template slot-scope="scope">
          <template v-if="isNewPurchaseFlow(scope.row)">
            <el-tag v-if="scope.row.finalPaymentPaidTime" size="small" type="success">已支付</el-tag>
            <el-tag v-else size="small" type="warning">待支付</el-tag>
            <div class="payment-time">{{ parseTime(scope.row.finalPaymentPaidTime) || '-' }}</div>
          </template>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="付款方式" align="center" width="100">
        <template slot-scope="scope">
          <span>{{ formatPaymentType(scope.row.paymentType) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="交付服务费" align="center" width="120">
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
      <el-table-column label="操作" align="center" width="190" class-name="small-padding fixed-width">
        <template slot-scope="scope">
          <el-button size="mini" type="text" icon="el-icon-view" @click="handleView(scope.row)" v-hasPermi="['order:query']">详情</el-button>
          <el-button v-if="!scope.row.handlerSysUserId" size="mini" type="text" icon="el-icon-s-claim" @click="handleClaim(scope.row)" v-hasPermi="['order:edit']">领取</el-button>
          <el-button size="mini" type="text" icon="el-icon-edit" @click="handleEditServiceFee(scope.row)" v-hasPermi="['order:edit']">交付费</el-button>
          <el-button size="mini" type="text" icon="el-icon-document" @click="handleLicense(scope.row)" v-hasPermi="['dist:car-order-license:add']">牌证</el-button>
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
        <el-descriptions-item label="购车阶段">{{ isNewPurchaseFlow(detail) ? formatPurchaseStage(detail.purchaseStage) : '-' }}</el-descriptions-item>
        <el-descriptions-item label="定金金额">{{ fenToYuan(detail.depositAmountCents) }}</el-descriptions-item>
        <el-descriptions-item label="客户姓名">{{ detail.customerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="客户手机号">{{ detail.customerPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="付款方式">{{ formatPaymentType(detail.paymentType) }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付流水号">{{ payment.tradeNo || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付环境">{{ payment.paymentEnvironment || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="支付状态">{{ formatPaymentStatus(payment.status) }}</el-descriptions-item>
        <el-descriptions-item v-if="!isNewPurchaseFlow(detail)" label="实际支付金额">{{ fenToYuan(payment.amountCents) }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="定金支付时间">{{ parseTime(detail.depositPaidTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="合同生效时间">{{ parseTime(detail.contractSignedTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="尾款支付时间">{{ parseTime(detail.finalPaymentPaidTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item v-if="isNewPurchaseFlow(detail)" label="实车 VIN">{{ detail.vin || '-' }}</el-descriptions-item>
        <el-descriptions-item label="交付服务费">{{ fenToYuan(detail.serviceFee) }}</el-descriptions-item>
        <el-descriptions-item label="服务费状态">{{ formatServiceFeeStatus(detail.serviceFeeStatus) }}</el-descriptions-item>
        <el-descriptions-item label="订单总额">{{ fenToYuan(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="首付金额">{{ fenToYuan(detail.downPaymentCents) }}</el-descriptions-item>
        <el-descriptions-item label="贷款金额">{{ fenToYuan(detail.loanAmountCents) }}</el-descriptions-item>
        <el-descriptions-item label="月供">{{ fenToYuan(detail.monthlyPaymentCents) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ parseTime(detail.createTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item label="质保年限">{{ detail.warrantyYears || 0 }} 年</el-descriptions-item>
        <el-descriptions-item label="质保起止">{{ detail.warrantyStartDate || '-' }} 至 {{ detail.warrantyEndDate || '-' }}</el-descriptions-item>
        <el-descriptions-item label="质保范围" :span="2">{{ detail.warrantyScope || '-' }}</el-descriptions-item>
      </el-descriptions>
      <template v-if="isNewPurchaseFlow(detail)">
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
              <el-button v-if="canNavigateDepartmentTask(scope.row)" type="text" size="mini" icon="el-icon-right" @click="navigateDepartmentTask(scope.row)">前往处理</el-button>
              <span v-else>-</span>
            </template>
          </el-table-column>
        </el-table>
      </template>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="isNewPurchaseFlow(detail) && !detail.finalPaymentPaidTime" icon="el-icon-coin" @click="handleActualFees(detail)" v-hasPermi="['order:edit']" v-hasRole="['admin']">登记实际费用</el-button>
        <el-button v-if="canAllocateVehicle" type="primary" icon="el-icon-truck" @click="handleAllocateVehicle(detail)" v-hasPermi="['order:edit']">分配实车</el-button>
        <el-button v-if="!isNewPurchaseFlow(detail) && !payment.id && !detail.orderPaidTime" type="primary" @click="handleCreatePayment(detail)">发起模拟支付</el-button>
        <el-button v-if="!isNewPurchaseFlow(detail) && payment.status === 'PENDING' && payment.paymentEnvironment === 'mock'" type="primary" @click="handleMockPayment(detail)">模拟支付成功</el-button>
        <el-button v-if="!isNewPurchaseFlow(detail) && payment.status === 'PAID' && !detail.deliveredTime" type="danger" @click="handleRefundPayment(detail)">退款</el-button>
        <el-button v-if="!isNewPurchaseFlow(detail) && !detail.orderPaidTime && payment.status !== 'PENDING'" type="primary" @click="handlePayment(detail)">确认收款</el-button>
        <el-button v-if="detail.orderPaidTime && !detail.deliveredTime" type="primary" @click="handleDelivery(detail)">确认交付</el-button>
        <el-button @click="detailOpen = false">关闭</el-button>
      </div>
    </el-dialog>

    <el-dialog title="维护交付服务费" :visible.sync="editOpen" width="420px" append-to-body>
      <el-alert
        v-if="!editForm.finalPaymentPaidTime"
        title="尾款尚未到账：可以维护服务费金额，但不能标记为已结算"
        type="warning"
        :closable="false"
        class="mb12"
      />
      <el-alert
        v-else
        :title="`尾款已于 ${parseTime(editForm.finalPaymentPaidTime)} 到账，可以确认服务费结算状态`"
        type="success"
        :closable="false"
        class="mb12"
      />
      <el-form ref="editForm" :model="editForm" :rules="rules" label-width="110px">
        <el-form-item label="订单编号">
          <el-input :value="editForm.orderNo || '-'" disabled />
        </el-form-item>
        <el-form-item label="交付服务费(分)" prop="serviceFee">
          <el-input-number v-model="editForm.serviceFee" :min="0" :precision="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="服务费状态" prop="serviceFeeStatus">
          <el-select v-model="editForm.serviceFeeStatus" placeholder="请选择状态" style="width: 100%">
            <el-option
              v-for="item in serviceFeeStatusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
              :disabled="item.value === 'SETTLED' && !editForm.finalPaymentPaidTime"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitServiceFee">确 定</el-button>
        <el-button @click="editOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="登记订单实际费用" :visible.sync="actualFeeOpen" width="460px" append-to-body>
      <el-form ref="actualFeeForm" :model="actualFeeForm" label-width="130px">
        <el-form-item label="购置税（元）">
          <el-input-number v-model="actualFeeForm.purchaseTaxYuan" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="保险费（元）">
          <el-input-number v-model="actualFeeForm.insuranceYuan" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="上牌服务费（元）">
          <el-input-number v-model="actualFeeForm.licenseFeeYuan" :min="0" :max="10000000" :step="0.01" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitActualFees">保 存</el-button>
        <el-button @click="actualFeeOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="确认车辆交付" :visible.sync="deliveryOpen" width="460px" append-to-body>
      <el-form ref="deliveryForm" :model="deliveryForm" :rules="deliveryRules" label-width="130px">
        <el-form-item label="实际交付时间" prop="deliveredTime">
          <el-date-picker v-model="deliveryForm.deliveredTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择交付时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="交车员工" prop="deliveryEmployeeUserId">
          <el-select v-model="deliveryForm.deliveryEmployeeUserId" :loading="deliveryEmployeeLoading" filterable clearable placeholder="请选择交车员工" style="width: 100%">
            <el-option v-for="employee in deliveryEmployees" :key="employee.id" :label="employee.name + '（ID：' + employee.id + '）'" :value="employee.id" />
          </el-select>
          <div class="form-tip">仅展示订单所属门店的有效正式员工；订单存在交付服务费时必须选择。</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitDelivery">确 定</el-button>
        <el-button @click="deliveryOpen = false">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { allocateCarOrderVehicle, claimCarOrder, confirmCarOrderPayment, confirmCarOrderDelivery, createCarOrderPayment, confirmMockCarOrderPayment, getCarOrder, getCarOrderDeliveryEmployees, getCarOrderPayment, getOrderDepartmentTasks, listCarOrder, refundCarOrderPayment, updateOrderActualFees, updateOrderServiceFee } from '@/api/dist/order'
import { createCarOrderLicense } from '@/api/dist/carOrderLicense'
// 引入通用整数校验，与后端 OrderServiceFeeUpdateDTO 的 @NotNull @Min(0) 注解对齐
// 说明：serviceFee 单位为"分"（Long），用 integerRangeRule 而非 amountRule（元）
import { integerRangeRule } from '@/utils/dist-form-rules'

export default {
  name: 'CarOrderAdmin',
  data() {
    return {
      loading: false,
      showSearch: true,
      total: 0,
      orderList: [],
      detailOpen: false,
      editOpen: false,
      actualFeeOpen: false,
      deliveryOpen: false,
      detail: {},
      payment: {},
      departmentTasks: [],
      pendingDepartmentRoute: null,
      taskLoading: false,
      deliveryEmployees: [],
      deliveryEmployeeLoading: false,
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        orderStatus: undefined,
        customerName: undefined,
        customerPhone: undefined
      },
      editForm: {
        id: undefined,
        orderNo: undefined,
        serviceFee: 0,
        serviceFeeStatus: 'UNSETTLED',
        finalPaymentPaidTime: undefined
      },
      actualFeeForm: {
        orderId: undefined,
        purchaseTaxYuan: 0,
        insuranceYuan: 0,
        licenseFeeYuan: 0
      },
      deliveryForm: {
        orderId: undefined,
        deliveredTime: undefined,
        deliveryEmployeeUserId: undefined
      },
      // 表单校验：与后端 OrderServiceFeeUpdateDTO 的 @NotNull/@Min(0)/@NotBlank 注解对齐
      rules: {
        // serviceFee 单位为"分"，对应后端 @NotNull @Min(0)
        serviceFee: integerRangeRule('交付服务费', { min: 0 }),
        serviceFeeStatus: [
          { required: true, message: '请选择服务费状态', trigger: 'change' }
        ]
      },
      deliveryRules: {
        deliveredTime: [
          { required: true, message: '请选择实际交付时间', trigger: 'change' }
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
    feeRows() {
      return [
        { label: '购置税', quoted: this.detail.quotedPurchaseTaxCents, confirmed: this.detail.confirmedPurchaseTaxCents },
        { label: '保险费', quoted: this.detail.quotedInsuranceCents, confirmed: this.detail.confirmedInsuranceCents },
        { label: '上牌服务费', quoted: this.detail.quotedLicenseFeeCents, confirmed: this.detail.confirmedLicenseFeeCents }
      ]
    },
    canAllocateVehicle() {
      return this.isNewPurchaseFlow(this.detail) && this.detail.depositPaidTime && this.detail.contractSignedTime && !this.detail.vehicleId && !this.detail.deliveredTime
    }
  },
  created() {
    this.getList()
  },
  methods: {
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
      return Boolean(order && order.orderType === 'new_car' && (order.purchaseStage || order.depositAmountCents !== undefined && order.depositAmountCents !== null))
    },
    formatPurchaseStage(value) {
      const map = {
        wait_deposit: '待支付定金',
        wait_contract: '待签署合同',
        wait_material: '待提交贷款资料',
        wait_final_payment: '待支付尾款',
        wait_vehicle: '待分配实车',
        ready_for_delivery: '待确认交付',
        delivered: '已交付'
      }
      return map[value] || value || '-'
    },
    formatPaymentType(value) {
      if (value === 'full') {
        return '全款'
      }
      if (value === 'loan') {
        return '贷款'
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
        canceled: '已取消',
        skipped: '已跳过'
      }
      return map[value] || value || '-'
    },
    departmentTaskStatusType(value) {
      const map = {
        completed: 'success',
        processing: 'warning',
        blocked: 'danger',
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
      this.pendingDepartmentRoute = {
        path: target.path,
        query: target.query
      }
      this.detailOpen = false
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
    // 页面按元录入以符合财务人员的使用习惯；接口和数据库继续使用整数分，避免小数金额参与后端计算。
    centsToYuan(value) {
      if (value === undefined || value === null || value === '') {
        return 0
      }
      return Number(value) / 100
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
      this.$modal.confirm('确认领取订单“' + row.orderNo + '”吗？').then(() => {
        return claimCarOrder(row.id)
      }).then(() => {
        this.$modal.msgSuccess('领取成功')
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
      this.deliveryForm = {
        orderId: row.id,
        deliveredTime: this.currentDateTime(),
        deliveryEmployeeUserId: row.deliveryBeneficiaryUserId || undefined
      }
      this.deliveryOpen = true
      this.$nextTick(() => this.$refs.deliveryForm && this.$refs.deliveryForm.clearValidate())
      this.loadDeliveryEmployees(row.id)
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
      this.$refs.deliveryForm.validate(valid => {
        if (!valid) {
          return
        }
        // 交付服务费会直接归属到实际交车人，因此有费用时不允许只登记交付时间。
        if (Number(this.detail.serviceFee || 0) > 0 && !this.deliveryForm.deliveryEmployeeUserId) {
          this.$modal.msgError('订单存在交付服务费，请选择实际交车员工')
          return
        }
        confirmCarOrderDelivery(this.deliveryForm.orderId, {
          deliveredTime: this.deliveryForm.deliveredTime,
          deliveryEmployeeUserId: this.deliveryForm.deliveryEmployeeUserId
        }).then(() => {
          this.$modal.msgSuccess('已确认交付，订单质保已启用')
          this.deliveryOpen = false
          this.refreshDetailAndList(this.deliveryForm.orderId)
        })
      })
    },
    handleActualFees(row) {
      this.actualFeeForm = {
        orderId: row.id,
        purchaseTaxYuan: this.centsToYuan(row.confirmedPurchaseTaxCents),
        insuranceYuan: this.centsToYuan(row.confirmedInsuranceCents),
        licenseFeeYuan: this.centsToYuan(row.confirmedLicenseFeeCents)
      }
      this.actualFeeOpen = true
    },
    submitActualFees() {
      updateOrderActualFees({
        orderId: this.actualFeeForm.orderId,
        purchaseTaxCents: this.yuanToCents(this.actualFeeForm.purchaseTaxYuan),
        insuranceCents: this.yuanToCents(this.actualFeeForm.insuranceYuan),
        licenseFeeCents: this.yuanToCents(this.actualFeeForm.licenseFeeYuan)
      }).then(() => {
        this.$modal.msgSuccess('实际费用已保存，等待购车人确认最终落地费用')
        this.actualFeeOpen = false
        this.refreshDetailAndList(this.actualFeeForm.orderId)
      })
    },
    handleAllocateVehicle(row) {
      this.$modal.confirm('确认按订单车型、门店和颜色锁定一辆可用实车吗？').then(() => {
        return allocateCarOrderVehicle(row.id)
      }).then(() => {
        this.$modal.msgSuccess('实车分配成功')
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
        return createCarOrderLicense(row.id)
      }).then(() => {
        this.$modal.msgSuccess('上牌工单已创建')
        const licensePath = this.resolveBusinessMenuPath('carOrderLicense/handling')
        if (!licensePath) {
          this.$modal.msgWarning('当前账号未加载牌证办理菜单，请从牌证部菜单进入')
          return
        }
        this.$router.push({ path: licensePath, query: { orderNo: row.orderNo } })
      }).catch(() => {})
    },
    handleEditServiceFee(row) {
      this.editForm = {
        id: row.id,
        orderNo: row.orderNo,
        serviceFee: row.serviceFee || 0,
        finalPaymentPaidTime: row.finalPaymentPaidTime,
        serviceFeeStatus: row.serviceFeeStatus === 'settled'
          ? 'SETTLED'
          : (row.serviceFeeStatus === 'unsettled' ? 'UNSETTLED' : (row.serviceFeeStatus || 'UNSETTLED'))
      }
      this.editOpen = true
    },
    submitServiceFee() {
      this.$refs.editForm.validate(valid => {
        if (!valid) {
          return
        }
        // 尾款到账时间已由现有订单列表接口返回，前端据此避免提前误结算交付服务费。
        if (this.editForm.serviceFeeStatus === 'SETTLED' && !this.editForm.finalPaymentPaidTime) {
          this.$modal.msgError('尾款尚未到账，不能将交付服务费标记为已结算')
          return
        }
        updateOrderServiceFee({
          id: this.editForm.id,
          serviceFee: this.editForm.serviceFee,
          serviceFeeStatus: this.editForm.serviceFeeStatus
        }).then(() => {
          this.$modal.msgSuccess('更新成功')
          this.editOpen = false
          this.getList()
        })
      })
    }
  }
}
</script>

<style scoped>
.mb12 {
  margin-bottom: 12px;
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
</style>

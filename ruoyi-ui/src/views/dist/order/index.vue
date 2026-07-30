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
      <el-table-column label="操作" align="center" width="160" class-name="small-padding fixed-width">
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

    <el-dialog title="订单详情" :visible.sync="detailOpen" width="680px" append-to-body>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="订单编号">{{ detail.orderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">{{ formatOrderStatus(detail.orderStatus) }}</el-descriptions-item>
        <el-descriptions-item label="客户姓名">{{ detail.customerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="客户手机号">{{ detail.customerPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="付款方式">{{ formatPaymentType(detail.paymentType) }}</el-descriptions-item>
        <el-descriptions-item label="支付流水号">{{ payment.tradeNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="支付环境">{{ payment.paymentEnvironment || '-' }}</el-descriptions-item>
        <el-descriptions-item label="支付状态">{{ formatPaymentStatus(payment.status) }}</el-descriptions-item>
        <el-descriptions-item label="实际支付金额">{{ fenToYuan(payment.amountCents) }}</el-descriptions-item>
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
      <div slot="footer" class="dialog-footer">
        <el-button v-if="!payment.id && !detail.orderPaidTime" type="primary" @click="handleCreatePayment(detail)">发起模拟支付</el-button>
        <el-button v-if="payment.status === 'PENDING' && payment.paymentEnvironment === 'mock'" type="primary" @click="handleMockPayment(detail)">模拟支付成功</el-button>
        <el-button v-if="payment.status === 'PAID' && !detail.deliveredTime" type="danger" @click="handleRefundPayment(detail)">退款</el-button>
        <el-button v-if="!detail.orderPaidTime && payment.status !== 'PENDING'" type="primary" @click="handlePayment(detail)">确认收款</el-button>
        <el-button v-if="detail.orderPaidTime && !detail.deliveredTime" type="primary" @click="handleDelivery(detail)">确认交付</el-button>
        <el-button @click="detailOpen = false">关闭</el-button>
      </div>
    </el-dialog>

    <el-dialog title="维护交付服务费" :visible.sync="editOpen" width="420px" append-to-body>
      <el-form ref="editForm" :model="editForm" :rules="rules" label-width="110px">
        <el-form-item label="订单编号">
          <el-input :value="editForm.orderNo || '-'" disabled />
        </el-form-item>
        <el-form-item label="交付服务费(分)" prop="serviceFee">
          <el-input-number v-model="editForm.serviceFee" :min="0" :precision="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="服务费状态" prop="serviceFeeStatus">
          <el-select v-model="editForm.serviceFeeStatus" placeholder="请选择状态" style="width: 100%">
            <el-option v-for="item in serviceFeeStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitServiceFee">确 定</el-button>
        <el-button @click="editOpen = false">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { claimCarOrder, confirmCarOrderPayment, confirmCarOrderDelivery, createCarOrderPayment, confirmMockCarOrderPayment, getCarOrder, getCarOrderPayment, listCarOrder, refundCarOrderPayment, updateOrderServiceFee } from '@/api/dist/order'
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
      detail: {},
      payment: {},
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
        serviceFeeStatus: 'UNSETTLED'
      },
      // 表单校验：与后端 OrderServiceFeeUpdateDTO 的 @NotNull/@Min(0)/@NotBlank 注解对齐
      rules: {
        // serviceFee 单位为"分"，对应后端 @NotNull @Min(0)
        serviceFee: integerRangeRule('交付服务费', { min: 0 }),
        serviceFeeStatus: [
          { required: true, message: '请选择服务费状态', trigger: 'change' }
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
    fenToYuan(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return (Number(value) / 100).toFixed(2)
    },
    handleView(row) {
      getCarOrder(row.id).then(response => {
        this.detail = response.data || {}
        // 详情弹窗复用同一个对象；先清空上一笔流水，避免异步读取期间短暂展示错误订单的支付信息。
        this.payment = {}
        this.detailOpen = true
        this.loadPayment(row.id)
      })
    },
    loadPayment(orderId) {
      getCarOrderPayment(orderId).then(response => {
        this.payment = response.data || {}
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
      this.$prompt('请输入实际交付时间，格式：yyyy-MM-dd HH:mm:ss。质保将从该时间起算。', '确认交付', {
        inputValue: this.currentDateTime(),
        inputPattern: /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/,
        inputErrorMessage: '时间格式应为 yyyy-MM-dd HH:mm:ss'
      }).then(({ value }) => {
        return confirmCarOrderDelivery(row.id, { deliveredTime: value })
      }).then(() => {
        this.$modal.msgSuccess('已确认交付，订单质保已启用')
        this.refreshDetailAndList(row.id)
      }).catch(() => {})
    },
    refreshDetailAndList(orderId) {
      this.getList()
      getCarOrder(orderId).then(response => {
        this.detail = response.data || {}
      })
      this.loadPayment(orderId)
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
        this.$router.push({ path: '/carOrderLicense/handling' })
      }).catch(() => {})
    },
    handleEditServiceFee(row) {
      this.editForm = {
        id: row.id,
        orderNo: row.orderNo,
        serviceFee: row.serviceFee || 0,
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
</style>

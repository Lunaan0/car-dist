<template>
  <div class="app-container">
    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small" label-width="84px">
      <el-form-item label="订单类型" prop="orderType">
        <el-select v-model="queryParams.orderType" clearable placeholder="全部类型" style="width: 130px">
          <el-option label="上门维保" value="MAINTENANCE" />
          <el-option label="道路救援" value="RESCUE" />
          <el-option label="充电订单" value="CHARGING" />
        </el-select>
      </el-form-item>
      <el-form-item label="后台显示" prop="adminReviewDeleted">
        <el-select v-model="queryParams.adminReviewDeleted" clearable placeholder="全部状态" style="width: 130px">
          <el-option label="正常显示" value="0" />
          <el-option label="已隐藏" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="订单号" prop="orderNo"><el-input v-model="queryParams.orderNo" clearable placeholder="请输入订单号" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="评分" prop="score">
        <el-select v-model="queryParams.score" clearable placeholder="全部评分" style="width: 110px"><el-option v-for="score in 5" :key="score" :label="score + ' 分'" :value="score" /></el-select>
      </el-form-item>
      <el-form-item label="客户/师傅" prop="keyword"><el-input v-model="queryParams.keyword" clearable placeholder="姓名或手机号" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column label="订单号" prop="orderNo" min-width="160" />
      <el-table-column label="服务类型" prop="orderType" width="110"><template slot-scope="scope">{{ orderTypeText(scope.row.orderType) }}</template></el-table-column>
      <el-table-column label="客户" min-width="150"><template slot-scope="scope"><div>{{ scope.row.userName || '-' }}</div><div class="secondary-text">{{ scope.row.userPhone || '-' }}</div></template></el-table-column>
      <el-table-column label="服务师傅" min-width="150"><template slot-scope="scope"><div>{{ scope.row.technicianName || '-' }}</div><div class="secondary-text">{{ scope.row.technicianPhone || '-' }}</div></template></el-table-column>
      <el-table-column label="评分" prop="score" width="100" align="center"><template slot-scope="scope">{{ scope.row.score || 0 }}<span class="score-unit">分</span></template></el-table-column>
      <el-table-column label="评价内容" prop="content" min-width="220" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.content || '-' }}</template></el-table-column>
      <el-table-column label="后台显示" prop="adminReviewDeleted" width="100" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.adminReviewDeleted === '1' ? 'info' : 'success'">{{ scope.row.adminReviewDeleted === '1' ? '已隐藏' : '正常' }}</el-tag></template></el-table-column>
      <el-table-column label="评价时间" prop="reviewTime" width="170"><template slot-scope="scope">{{ parseTime(scope.row.reviewTime) || '-' }}</template></el-table-column>
      <el-table-column label="操作" width="130" align="center" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" @click="handleDetail(scope.row)">详情</el-button><el-button type="text" size="mini" v-hasPermi="['dist:service-order-review:remove']" @click="handleDelete(scope.row)">隐藏</el-button></template></el-table-column>
    </el-table>

    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-drawer title="订单评价详情" :visible.sync="open" size="520px" append-to-body>
      <div class="review-detail">
        <el-form label-position="top" size="small">
          <div class="detail-section">订单信息</div>
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item label="订单号"><span>{{ form.orderNo || '-' }}</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="服务类型"><span>{{ orderTypeText(form.orderType) }}</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="下单时间"><span>{{ parseTime(form.orderCreateTime) || '-' }}</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="预约时间"><span>{{ form.appointmentTime || '-' }}</span></el-form-item></el-col>
          </el-row>
          <el-form-item label="服务项目"><span>{{ form.serviceSummary || '-' }}</span></el-form-item>
          <el-form-item label="服务地址"><span>{{ form.fullAddress || '-' }}</span></el-form-item>
          <div class="detail-section">客户与师傅</div>
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item label="客户"><span>{{ contactText(form.userName, form.userPhone) }}</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="服务师傅"><span>{{ contactText(form.technicianName, form.technicianPhone) }}</span></el-form-item></el-col>
          </el-row>
          <div class="detail-section">评价内容</div>
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item label="评分"><span>{{ form.score || 0 }} 分</span></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="评价时间"><span>{{ parseTime(form.reviewTime) || '-' }}</span></el-form-item></el-col>
          </el-row>
          <el-form-item label="评价内容"><span>{{ form.content || '-' }}</span></el-form-item>
        </el-form>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { deleteServiceOrderReview, getServiceOrderReview, listServiceOrderReview } from '@/api/dist/serviceOrderReview'

export default {
  name: 'ServiceOrderReview',
  data() {
    return {
      loading: false,
      open: false,
      total: 0,
      rows: [],
      form: {},
      queryParams: { pageNum: 1, pageSize: 10, adminReviewDeleted: '0', orderType: this.$route.query.orderType || undefined, orderNo: undefined, score: undefined, keyword: undefined }
    }
  },
  watch: {
    '$route.query.orderType'(orderType) {
      this.queryParams.orderType = orderType || undefined
      this.handleQuery()
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listServiceOrderReview(this.queryParams).then(response => {
        const page = response.data || {}
        this.rows = page.records || []
        this.total = page.total || 0
      }).finally(() => { this.loading = false })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.adminReviewDeleted = '0'
      this.queryParams.orderType = this.$route.query.orderType || undefined
      this.handleQuery()
    },
    handleDetail(row) {
      getServiceOrderReview(row.id).then(response => {
        this.form = response.data || {}
        this.open = true
      })
    },
    handleDelete(row) {
      this.$modal.confirm(`确认仅在后台隐藏订单“${row.orderNo}”的评价吗？App端评价和订单本身均不受影响。`).then(() => {
        return deleteServiceOrderReview(row.orderType, row.orderId)
      }).then(() => {
        this.$modal.msgSuccess('后台隐藏成功')
        this.getList()
      }).catch(() => {})
    },
    orderTypeText(orderType) {
      return orderType === 'MAINTENANCE' ? '上门维保' : orderType === 'RESCUE' ? '道路救援' : orderType === 'CHARGING' ? '充电订单' : '-'
    },
    contactText(name, phone) {
      return [name, phone].filter(Boolean).join(' / ') || '-'
    }
  }
}
</script>

<style scoped>
.secondary-text { color: #909399; font-size: 12px; margin-top: 3px; }
.score-unit { margin-left: 2px; color: #909399; }
.review-detail { padding: 0 20px 24px; word-break: break-word; }
.detail-section { margin: 6px 0 14px; padding-left: 8px; border-left: 3px solid #409eff; font-weight: 600; }
.review-detail .el-form-item { margin-bottom: 14px; }
</style>

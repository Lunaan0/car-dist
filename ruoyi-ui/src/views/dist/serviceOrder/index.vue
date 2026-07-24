<template>
  <div class="app-container">
    <div class="page-head"><div><div class="page-title">服务订单中心</div><div class="page-subtitle">统一查看配件、充电、维保和道路救援订单</div></div></div>
    <el-tabs v-model="queryParams.orderType" @tab-click="handleTypeChange"><el-tab-pane v-for="item in types" :key="item.value" :label="item.label" :name="item.value" /></el-tabs>
    <el-form :model="queryParams" :inline="true" size="small">
      <el-form-item label="订单号"><el-input v-model="queryParams.orderNo" clearable placeholder="请输入订单号" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="用户ID"><el-input-number v-model="queryParams.userId" :min="1" controls-position="right" /></el-form-item>
      <el-form-item label="状态"><el-input v-model="queryParams.orderStatus" clearable placeholder="状态编码" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="list" border>
      <el-table-column prop="orderNo" label="订单号" min-width="180" show-overflow-tooltip />
      <el-table-column prop="userId" label="用户ID" width="100" />
      <el-table-column label="订单状态" width="110"><template slot-scope="scope"><el-tag size="mini" :type="statusType(scope.row.orderStatus)">{{ statusText(scope.row.orderType, scope.row.orderStatus) }}</el-tag></template></el-table-column>
      <el-table-column label="支付状态" width="110"><template slot-scope="scope">{{ payText(scope.row.payStatus) }}</template></el-table-column>
      <el-table-column label="订单金额" width="130"><template slot-scope="scope">¥{{ money(scope.row.totalAmount) }}</template></el-table-column>
      <el-table-column prop="contactName" label="联系人" width="110" /><el-table-column prop="contactPhone" label="联系电话" width="140" />
      <el-table-column prop="summary" label="服务信息" min-width="230" show-overflow-tooltip /><el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="120" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" v-hasPermi="['dist:service-order:query']" @click="showDetail(scope.row)">查看</el-button><el-button type="text" size="mini" v-hasPermi="['dist:service-order:remove']" @click="handleDelete(scope.row)">删除</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    <el-drawer :visible.sync="detailOpen" size="560px" title="订单详情" append-to-body><div class="detail"><el-descriptions :column="1" border size="small"><el-descriptions-item label="订单类型">{{ typeLabel(detail.orderType) }}</el-descriptions-item><el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item><el-descriptions-item label="用户ID">{{ detail.userId }}</el-descriptions-item><el-descriptions-item label="订单状态">{{ statusText(detail.orderType, detail.orderStatus) }}</el-descriptions-item><el-descriptions-item label="支付状态">{{ payText(detail.payStatus) }}</el-descriptions-item><el-descriptions-item label="订单金额">¥{{ money(detail.totalAmount) }}</el-descriptions-item><el-descriptions-item label="联系人">{{ detail.contactName || '-' }} {{ detail.contactPhone || '' }}</el-descriptions-item><el-descriptions-item label="服务信息">{{ detail.summary || '-' }}</el-descriptions-item><el-descriptions-item label="创建时间">{{ detail.createTime }}</el-descriptions-item></el-descriptions></div></el-drawer>
  </div>
</template>
<script>
import { deleteServiceOrder, getServiceOrder, listServiceOrders } from '@/api/dist/serviceOrder'
const TYPES=[['accessory','配件订单'],['charging','充电订单'],['maintenance','维保订单'],['rescue','救援订单']]
export default { name:'DistServiceOrder', data(){return{loading:false,total:0,list:[],detail:{},detailOpen:false,types:TYPES.map(x=>({value:x[0],label:x[1]})),queryParams:{pageNum:1,pageSize:10,orderType:'accessory',orderNo:undefined,userId:undefined,orderStatus:undefined}}},created(){this.getList()},methods:{getList(){this.loading=true;listServiceOrders(this.queryParams).then(res=>{const page=res.data||{};this.list=page.records||[];this.total=page.total||0}).finally(()=>{this.loading=false})},handleTypeChange(){this.handleQuery()},handleQuery(){this.queryParams.pageNum=1;this.getList()},resetQuery(){this.queryParams={pageNum:1,pageSize:10,orderType:this.queryParams.orderType,orderNo:undefined,userId:undefined,orderStatus:undefined};this.getList()},showDetail(row){getServiceOrder(row.orderType,row.id).then(res=>{this.detail=res.data||{};this.detailOpen=true})},handleDelete(row){this.$modal.confirm(`确认删除订单“${row.orderNo}”吗？删除后不可在订单中心查看。`).then(()=>deleteServiceOrder(row.orderType,row.id)).then(()=>{this.$modal.msgSuccess('删除成功');this.getList()}).catch(()=>{})},typeLabel(v){const x=TYPES.find(x=>x[0]===v);return x?x[1]:v},money(v){return Number(v||0).toFixed(2)},payText(v){return v==='1'||v==='PAID'?'已支付':v==='0'||v==='UNPAID'?'未支付':v||'-'},statusText(type,v){const map={accessory:{'0':'待付款','1':'处理中','2':'已完成','3':'已取消'},charging:{'0':'待支付','1':'充电中','2':'已完成','3':'已取消'},maintenance:{'0':'待接单','1':'已接单','2':'服务中','3':'已完成','4':'已取消'},rescue:{'0':'已确认','1':'赶来中','2':'救援中','3':'已完成','4':'已取消'}};return (map[type]||{})[v]||v||'-'},statusType(v){return ['2','3'].includes(String(v))?'success':['3','4'].includes(String(v))?'danger':'warning'}} }
</script>
<style scoped>.page-head{margin-bottom:18px}.page-title{font-size:20px;font-weight:600;color:#303133}.page-subtitle{margin-top:7px;color:#909399;font-size:13px}.detail{padding:20px}</style>

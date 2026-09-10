<template>
  <el-dialog :visible="visible" append-to-body title="实车库存管理" width="1180px" @close="$emit('update:visible', false)">
    <el-form :model="query" inline size="small" class="inventory-filter">
      <el-form-item label="车型"><span>{{ model.name || '-' }}</span></el-form-item>
      <el-form-item label="版本">
        <el-select v-model="query.variantId" clearable placeholder="全部版本" @change="search">
          <el-option v-for="item in variants" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="VIN"><el-input v-model.trim="query.vin" clearable placeholder="VIN码" @keyup.enter.native="search" /></el-form-item>
      <el-form-item label="库存状态">
        <el-select v-model="query.inventoryStatus" clearable placeholder="全部">
          <el-option v-for="item in inventoryStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="search">查询</el-button></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-plus" @click="openAdd" v-hasPermi="['dist:car:add']">录入实车</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="vehicles" border class="inventory-table">
      <el-table-column label="版本" prop="variantName" min-width="150" />
      <el-table-column label="VIN" prop="vin" min-width="180" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.vin || '-' }}</template></el-table-column>
      <el-table-column label="颜色" prop="vehicleColor" width="110" />
      <el-table-column label="当前仓位/来源门店" prop="storeName" min-width="180"><template slot-scope="scope">{{ scope.row.storeName || '未分配' }}</template></el-table-column>
      <el-table-column label="库存状态" width="110"><template slot-scope="scope"><el-tag size="small" :type="statusType(scope.row.inventoryStatus)">{{ statusLabel(scope.row.inventoryStatus) }}</el-tag></template></el-table-column>
      <el-table-column label="到店时间" prop="arrivalTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.arrivalTime) || '-' }}</template></el-table-column>
      <el-table-column label="预占订单" width="110"><template slot-scope="scope">{{ scope.row.reservedOrderId || '-' }}</template></el-table-column>
      <el-table-column label="预占时间" prop="reservedTime" width="165"><template slot-scope="scope">{{ parseTime(scope.row.reservedTime) || '-' }}</template></el-table-column>
      <el-table-column label="锁定订单" width="110"><template slot-scope="scope">{{ scope.row.lockedOrderId || '-' }}</template></el-table-column>
      <el-table-column label="订单编号" min-width="180" show-overflow-tooltip><template slot-scope="scope">{{ orderNo(scope.row) }}</template></el-table-column>
      <el-table-column label="释放记录" min-width="190"><template slot-scope="scope">
        <div>{{ parseTime(scope.row.reservationReleaseTime) || '-' }}</div>
        <div class="release-reason">{{ scope.row.reservationReleaseReason || '' }}</div>
      </template></el-table-column>
      <el-table-column label="操作" fixed="right" width="130"><template slot-scope="scope">
        <el-button size="mini" type="text" :disabled="isSystemStatus(scope.row.inventoryStatus)" @click="openEdit(scope.row)" v-hasPermi="['dist:car:edit']">编辑</el-button>
        <el-button size="mini" type="text" :disabled="isSystemStatus(scope.row.inventoryStatus)" @click="remove(scope.row)" v-hasPermi="['dist:car:remove']">删除</el-button>
      </template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="query.pageNum" :limit.sync="query.pageSize" @pagination="load" />

    <el-dialog :visible.sync="formOpen" append-to-body custom-class="inventory-form-dialog" :title="form.id ? '编辑实车库存' : '录入实车库存'" width="620px">
      <el-form ref="form" :model="form" :rules="rules" label-width="100px">
        <el-row class="inventory-form-grid" :gutter="16">
          <el-col :span="12"><el-form-item label="车型版本" prop="variantId"><el-select v-model="form.variantId" style="width:100%" placeholder="请选择"><el-option v-for="item in variants" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="库存状态" prop="inventoryStatus"><el-select v-model="form.inventoryStatus" style="width:100%"><el-option v-for="item in manualStatusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="VIN码" prop="vin"><el-input v-model.trim="form.vin" maxlength="17" placeholder="请输入 17 位 VIN 码" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="车辆颜色" prop="vehicleColor"><el-input v-model.trim="form.vehicleColor" maxlength="32" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="当前仓位"><el-select v-model="form.storeId" clearable style="width:100%" placeholder="可选，未分配也可售"><el-option v-for="item in stores" :key="item.id" :label="item.storeName" :value="item.id" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="生产日期"><el-date-picker v-model="form.productionDate" type="date" value-format="yyyy-MM-dd" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="到店时间"><el-date-picker v-model="form.arrivalTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="备注"><el-input v-model.trim="form.remark" type="textarea" maxlength="255" show-word-limit /></el-form-item></el-col>
        </el-row>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="save">确定</el-button><el-button @click="formOpen = false">取消</el-button></div>
    </el-dialog>
  </el-dialog>
</template>

<script>
import { addCarVehicle, getCarVehicle, listCarVariants, listCarVehicles, removeCarVehicle, updateCarVehicle } from '@/api/dist/car'
import { listDistStoreAll } from '@/api/dist/store'
import { vinRule, lengthRule } from '@/utils/dist-form-rules'

export default {
  name: 'CarInventoryDialog',
  props: { visible: Boolean, model: { type: Object, default: () => ({}) } },
  data() {
    return {
      loading: false, total: 0, vehicles: [], variants: [], stores: [], formOpen: false,
      query: { pageNum: 1, pageSize: 10, modelId: undefined, variantId: undefined, vin: undefined, inventoryStatus: undefined },
      form: this.emptyForm(),
      inventoryStatusOptions: [{ label: '可售', value: 'available' }, { label: '预占中', value: 'reserved' }, { label: '已锁定', value: 'locked' }, { label: '已售', value: 'sold' }, { label: '已交付', value: 'delivered' }, { label: '不可售', value: 'unavailable' }],
      manualStatusOptions: [{ label: '可售', value: 'available' }, { label: '不可售', value: 'unavailable' }],
      // 实车库存表单校验：
      // - variantId/inventoryStatus：必选
      // - vehicleColor：必填 + 长度 32
      // - vin：必填，且必须为 17 位 VIN 格式
      rules: {
        variantId: [{ required: true, message: '请选择车型版本', trigger: 'change' }],
        vehicleColor: [
          { required: true, message: '请输入车辆颜色', trigger: 'blur' },
          ...lengthRule('车辆颜色', 32)
        ],
        inventoryStatus: [{ required: true, message: '请选择库存状态', trigger: 'change' }],
        vin: vinRule({ required: true })
      }
    }
  },
  watch: { visible(open) { if (open) this.initialize() } },
  methods: {
    emptyForm() { return { id: undefined, variantId: undefined, vin: '', vehicleColor: '', storeId: undefined, inventoryStatus: 'available', productionDate: undefined, arrivalTime: undefined, remark: '' } },
    initialize() {
      this.query.modelId = this.model.id
      this.query.variantId = undefined
      Promise.all([listCarVariants(this.model.id), listDistStoreAll()]).then(([variantResponse, storeResponse]) => {
        this.variants = variantResponse.data || []
        this.stores = storeResponse.data || []
        this.load()
      })
    },
    load() {
      this.loading = true
      listCarVehicles(this.query).then(response => { const page = response.data || {}; this.vehicles = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false })
    },
    search() { this.query.pageNum = 1; this.load() },
    openAdd() { this.form = this.emptyForm(); this.formOpen = true },
    openEdit(row) { getCarVehicle(row.id).then(response => { const vehicle = response.data || {}; this.form = Object.assign(this.emptyForm(), vehicle, { arrivalTime: this.normalizeDateTimeValue(vehicle.arrivalTime) }); this.formOpen = true }) },
    save() {
      this.$refs.form.validate(valid => { if (!valid) return; const request = this.form.id ? updateCarVehicle(this.form) : addCarVehicle(this.form); request.then(() => { this.$modal.msgSuccess('保存成功'); this.formOpen = false; this.load() }) })
    },
    // 兼容旧接口返回的 ISO 时间，确保日期控件回显后未修改时间也能按管理端格式提交。
    normalizeDateTimeValue(value) { return typeof value === 'string' ? value.replace('T', ' ') : (value || '') },
    remove(row) { this.$modal.confirm(`确认删除实车库存${row.vin ? ' VIN：' + row.vin : ''}吗？`).then(() => removeCarVehicle(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.load() }).catch(() => {}) },
    // 正常状态只会关联一个订单；同时保留双编号兜底，便于异常历史数据排查时不丢失信息。
    orderNo(row) {
      const orderNos = [row.lockedOrderNo, row.reservedOrderNo].filter(Boolean)
      return [...new Set(orderNos)].join(' / ') || '-'
    },
    statusLabel(status) { const item = this.inventoryStatusOptions.find(item => item.value === status); return item ? item.label : status },
    statusType(status) { return status === 'available' ? 'success' : status === 'unavailable' ? 'info' : ['reserved', 'locked'].includes(status) ? 'warning' : 'danger' },
    isSystemStatus(status) { return ['reserved', 'locked', 'sold', 'delivered'].includes(status) }
  }
}
</script>

<style scoped>
.inventory-filter { margin-bottom: 10px; }
.release-reason { color: #909399; font-size: 12px; white-space: normal; }
.inventory-table ::v-deep .el-table__body-wrapper {
  scrollbar-color: #aeb8c6 #eef2f7;
  scrollbar-width: auto;
}
.inventory-table ::v-deep .el-table__body-wrapper::-webkit-scrollbar {
  width: 12px;
  height: 12px;
}
.inventory-table ::v-deep .el-table__body-wrapper::-webkit-scrollbar-track {
  background: #eef2f7;
  border-radius: 6px;
}
.inventory-table ::v-deep .el-table__body-wrapper::-webkit-scrollbar-thumb {
  background: #aeb8c6;
  border: 3px solid #eef2f7;
  border-radius: 6px;
  cursor: grab;
}
.inventory-table ::v-deep .el-table__body-wrapper::-webkit-scrollbar-thumb:hover {
  background: #8794a5;
}
</style>

<style>
/* append-to-body 后弹窗脱离当前组件根节点，使用全局规则固定库存表单的双列布局，避免 el-col 浮动换列。 */
.inventory-form-dialog .inventory-form-grid {
  display: grid;
  direction: ltr !important;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  grid-auto-flow: row;
  column-gap: 16px;
  margin-left: 0;
  margin-right: 0;
}

/* el-row 默认通过伪元素清除浮动；Grid 布局下它们会被误识别为首个网格项，导致字段整体错列。 */
.inventory-form-dialog .inventory-form-grid::before,
.inventory-form-dialog .inventory-form-grid::after {
  display: none !important;
  content: none !important;
}

.inventory-form-dialog .inventory-form-grid > .el-col {
  float: none !important;
  display: block !important;
  width: auto !important;
  min-width: 0;
  padding-left: 0 !important;
  padding-right: 0 !important;
  vertical-align: initial;
}

.inventory-form-dialog .inventory-form-grid > .el-col.el-col-24 {
  grid-column: 1 / -1;
}

.inventory-form-dialog .inventory-form-grid .el-form-item {
  position: relative;
  min-height: 40px;
  margin-bottom: 28px;
}

.inventory-form-dialog .inventory-form-grid .el-form-item__error {
  position: absolute;
  top: 100%;
  left: 0;
  padding-top: 2px;
  line-height: 18px;
}

.inventory-form-dialog .inventory-form-grid .el-form-item__label {
  white-space: nowrap;
}

@media (max-width: 680px) {
  .inventory-form-dialog .inventory-form-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .inventory-form-dialog .inventory-form-grid > .el-col.el-col-12,
  .inventory-form-dialog .inventory-form-grid > .el-col.el-col-24 {
    grid-column: 1;
  }
}
</style>

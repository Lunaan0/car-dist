<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">维保服务管理</div>
        <div class="page-subtitle">统一维护上门维保服务项目，明确服务类型、价格与预约时长。</div>
      </div>
      <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:maintenance-service:add']">新增服务</el-button>
    </div>

    <div class="summary-grid">
      <div class="summary-card">
        <div class="summary-label">当前列表项目数</div>
        <div class="summary-value">{{ serviceList.length }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">启用中服务</div>
        <div class="summary-value">{{ enabledCount }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">平均预计时长</div>
        <div class="summary-value">{{ averageDuration }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">平均服务价格</div>
        <div class="summary-value">{{ averagePrice }}</div>
      </div>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="88px" class="filter-form">
      <el-form-item label="服务名称">
        <el-input v-model="queryParams.serviceName" :placeholder="'\u8bf7\u8f93\u5165\u670d\u52a1\u540d\u79f0'" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item :label="'\u72b6\u6001'">
        <el-select v-model="queryParams.status" placeholder="全部" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="serviceList" border>
      <el-table-column label="服务名称" prop="serviceName" min-width="180" show-overflow-tooltip />
      <el-table-column label="服务描述" prop="serviceDesc" min-width="260" show-overflow-tooltip />
      <el-table-column label="服务价格" width="120" align="center">
        <template slot-scope="scope">{{ money(scope.row.price) }}</template>
      </el-table-column>
      <el-table-column label="直接成本" width="120" align="center">
        <template slot-scope="scope">{{ money(scope.row.cost) }}</template>
      </el-table-column>
      <el-table-column label="预计时长" width="120" align="center">
        <template slot-scope="scope">{{ durationText(scope.row.estimatedDuration) }}</template>
      </el-table-column>
      <el-table-column :label="'\u670d\u52a1\u7c7b\u578b'" min-width="140" align="center">
        <template slot-scope="scope">{{ serviceTypeText(scope.row.serviceType) }}</template>
      </el-table-column>
      <el-table-column label="排序" prop="sortOrder" width="90" align="center" />
      <el-table-column :label="'\u72b6\u6001'" width="100" align="center">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180" align="center">
        <template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right" align="center">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:maintenance-service:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:maintenance-service:remove']">删除</el-button>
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
      :title="form.id ? '编辑维保服务' : '新增维保服务'"
      :visible.sync="open"
      width="760px"
      top="5vh"
      custom-class="maintenance-service-dialog"
      append-to-body
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="126px" class="maintenance-service-form">
        <el-row :gutter="16" class="maintenance-service-form-row">
          <el-col :xs="24" :sm="12">
            <el-form-item label="服务名称" prop="serviceName">
              <el-input v-model="form.serviceName" :placeholder="'\u8bf7\u8f93\u5165\u670d\u52a1\u540d\u79f0'" maxlength="50" show-word-limit />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="服务价格(元)" prop="price">
              <el-input-number v-model="form.price" :min="0.01" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12"><el-form-item label="直接成本(元)"><el-input-number v-model="form.cost" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16" class="maintenance-service-form-row">
          <el-col :xs="24" :sm="12">
            <el-form-item label="预计时长(分钟)" prop="estimatedDuration">
              <el-input-number v-model="form.estimatedDuration" :min="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="显示排序">
              <el-input-number v-model="form.sortOrder" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16" class="maintenance-service-form-row">
          <el-col :xs="24" :sm="12">
            <el-form-item :label="'\u72b6\u6001'" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio label="0">启用</el-radio>
                <el-radio label="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item :label="'\u670d\u52a1\u7c7b\u578b'" prop="serviceType">
              <el-select v-model="form.serviceType" :placeholder="'\u8bf7\u9009\u62e9\u670d\u52a1\u7c7b\u578b'" style="width: 100%">
                <el-option v-for="item in serviceTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-alert
          title="请选择与 App 技师端一致的服务类型，系统将按所选类型配置派单所需技能。"
          type="info"
          :closable="false"
          show-icon
          class="skill-auto-tip"
        />
        <el-row :gutter="16" class="maintenance-service-form-row">
          <el-col :span="24">
            <el-form-item label="服务描述" prop="serviceDesc">
              <el-input
                v-model="form.serviceDesc"
                type="textarea"
                :rows="4"
                maxlength="500"
                show-word-limit
                placeholder="请输入服务内容描述、适用场景、注意事项等"
                class="desc-textarea"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16" class="maintenance-service-form-row">
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="记录内部运营备注、补充口径等" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addMaintenanceService,
  getMaintenanceService,
  listMaintenanceService,
  removeMaintenanceService,
  updateMaintenanceService
} from '@/api/dist/maintenanceService'
import { amountRule, integerRangeRule, lengthRule, requiredSelect, requiredString } from '@/utils/dist-form-rules'

export default {
  name: 'DistMaintenanceServiceAdmin',
  data() {
    return {
      loading: false,
      total: 0,
      open: false,
      serviceList: [],
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        serviceName: undefined,
        status: undefined
      },
      form: this.getForm(),
      statusOptions: [
        { label: '启用', value: '0' },
        { label: '停用', value: '1' }
      ],
      serviceTypeOptions: [
        { label: '\u5e38\u89c4\u4fdd\u517b', value: 'MAINTENANCE_BASIC' },
        { label: '\u8f6e\u80ce\u670d\u52a1', value: 'MAINTENANCE_TIRE' },
        { label: '\u7535\u6c14\u670d\u52a1', value: 'MAINTENANCE_BATTERY' },
        { label: '\u8bca\u65ad\u68c0\u4fee', value: 'MAINTENANCE_DIAGNOSIS' },
        { label: '\u65b0\u80fd\u6e90\u9ad8\u538b', value: 'NEW_ENERGY_HIGH_VOLTAGE' }
      ],
      // 维保服务表单校验规则：
      // - serviceName：必填 + 长度上限 50
      // - price：金额校验，必填、非负
      // - estimatedDuration：整数校验，必填、≥1 分钟（el-input-number 已设 min=0，这里补 1 分钟下限）
      // - status：启用/停用必选（默认 '0' 启用，仍走表单校验保证不丢值）
      // - serviceType：固定五类维保服务之一，后端依据该值确定技师必需技能
      rules: {
        serviceName: [
          { required: true, message: '请输入服务名称', trigger: 'blur' },
          ...lengthRule('服务名称', 50)
        ],
        price: amountRule('服务价格', { min: 0.01, allowZero: false }),
        estimatedDuration: integerRangeRule('预计时长', { min: 1 }),
        status: requiredSelect('状态'),
        serviceType: requiredSelect('服务类型'),
        // 服务描述：必填，前端客户展示依赖此字段
        serviceDesc: [...requiredString('服务描述', 500)]
      }
    }
  },
  computed: {
    enabledCount() {
      return this.serviceList.filter(item => item.status === '0').length
    },
    averageDuration() {
      if (!this.serviceList.length) {
        return `0 \u5206\u949f`
      }
      const totalDuration = this.serviceList.reduce((sum, item) => sum + Number(item.estimatedDuration || 0), 0)
      return `${Math.round(totalDuration / this.serviceList.length)} \u5206\u949f`
    },
    averagePrice() {
      if (!this.serviceList.length) {
        return `0.00 \u5143`
      }
      const totalPrice = this.serviceList.reduce((sum, item) => sum + Number(item.price || 0), 0)
      return `${(totalPrice / this.serviceList.length).toFixed(2)} \u5143`
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getForm() {
      return {
        id: undefined,
        serviceName: '',
        serviceDesc: '',
        serviceType: '',
        price: 0.01,
        cost: undefined,
        estimatedDuration: 30,
        sortOrder: 0,
        status: '0',
        remark: ''
      }
    },
    getList() {
      this.loading = true
      listMaintenanceService(this.queryParams).then(response => {
        const page = response.data || {}
        this.serviceList = page.records || []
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
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        serviceName: undefined,
        status: undefined
      }
      this.getList()
    },
    handleAdd() {
      this.form = this.getForm()
      this.open = true
    },
    handleEdit(row) {
      getMaintenanceService(row.id).then(response => {
        this.form = Object.assign(this.getForm(), response.data || {})
        this.open = true
      })
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) {
          return
        }
        const request = this.form.id ? updateMaintenanceService(this.form) : addMaintenanceService(this.form)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm('\u786e\u8ba4\u5220\u9664\u7ef4\u4fdd\u670d\u52a1\u201c' + row.serviceName + '\u201d\u5417\uff1f').then(() => {
        return removeMaintenanceService(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    money(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return `${Number(value).toFixed(2)} \u5143`
    },
    durationText(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return `${value} \u5206\u949f`
    },
    serviceTypeText(value) {
      const option = this.serviceTypeOptions.find(item => item.value === value)
      return option ? option.label : '-'
    }
  }
}
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
  padding: 18px 20px;
  border-radius: 14px;
  background: linear-gradient(135deg, #edf8ff 0%, #f7fcff 58%, #ffffff 100%);
  border: 1px solid #d8e9f5;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}

.page-subtitle {
  margin-top: 6px;
  color: #6a7b88;
  line-height: 1.6;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.summary-card {
  padding: 16px 18px;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 10px 26px rgba(28, 55, 43, 0.06);
}

.summary-label {
  color: #7a8a97;
  font-size: 13px;
}

.summary-value {
  margin-top: 10px;
  font-size: 28px;
  font-weight: 600;
  color: #1f2d3d;
}

.filter-form {
  padding: 14px 16px 2px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 8px 24px rgba(31, 45, 61, 0.05);
}

.maintenance-service-form-row {
  display: flex;
  flex-wrap: wrap;
}

.skill-auto-tip {
  margin: 0 0 18px;
}

/* Keep the dialog footer reachable when the browser viewport is short. */
.maintenance-service-dialog {
  display: flex;
  flex-direction: column;
  width: calc(100vw - 32px) !important;
  max-width: 760px;
  max-height: 90vh;
}

.maintenance-service-dialog ::v-deep .el-dialog__body {
  overflow-y: auto;
  max-height: calc(90vh - 116px);
}

.maintenance-service-form ::v-deep .el-form-item__label {
  white-space: nowrap;
}

/* 服务描述 textarea 美化 */
.desc-textarea ::v-deep .el-textarea__inner {
  border-radius: 8px;
  border-color: #dcdfe6;
  font-size: 14px;
  line-height: 1.6;
  padding: 10px 12px;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.desc-textarea ::v-deep .el-textarea__inner:hover {
  border-color: #c0c4cc;
}

.desc-textarea ::v-deep .el-textarea__inner:focus {
  border-color: #409eff;
  box-shadow: 0 0 0 2px rgba(64, 158, 255, 0.15);
}

@media (max-width: 1200px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }
}
</style>

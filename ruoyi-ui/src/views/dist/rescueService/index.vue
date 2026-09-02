<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">救援服务管理</div>
        <div class="page-subtitle">维护 App 道路救援项目的固定售价、直接成本与派单技能；已创建订单始终使用下单时冻结的快照。</div>
      </div>
      <el-button v-hasPermi="['rescue:service:add']" type="primary" icon="el-icon-plus" size="small" @click="handleAdd">新增服务</el-button>
    </div>

    <el-alert
      title="当前救援服务按单项固定收费。直接成本用于财务利润核算：留空表示待补录，填写 0 表示成本确认为零；修改仅影响之后新建的订单。"
      type="info"
      :closable="false"
      show-icon
      class="cost-hint"
    />

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="76px" class="filter-form">
      <el-form-item label="服务名称">
        <el-input v-model="queryParams.serviceName" placeholder="请输入服务名称" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" placeholder="全部" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="serviceList" border>
      <el-table-column label="图标" width="88" align="center">
        <template slot-scope="scope">
          <el-image v-if="scope.row.icon" :src="scope.row.icon" fit="cover" :preview-src-list="[scope.row.icon]" class="service-icon" alt="救援服务图标"><div slot="error" class="service-icon service-icon-placeholder"><i class="el-icon-picture-outline" aria-hidden="true" /></div></el-image>
          <div v-else class="service-icon service-icon-placeholder"><i class="el-icon-warning-outline" aria-hidden="true" /></div>
        </template>
      </el-table-column>
      <el-table-column label="服务名称" prop="serviceName" min-width="150" show-overflow-tooltip />
      <el-table-column label="服务说明" prop="serviceDesc" min-width="220" show-overflow-tooltip />
      <el-table-column label="服务售价" width="110" align="right">
        <template slot-scope="scope">{{ money(scope.row.startPrice) }}</template>
      </el-table-column>
      <el-table-column label="直接成本" width="118" align="right">
        <template slot-scope="scope">
          <div v-if="costConfigured(scope.row)" class="cost-cell">
            <span>{{ money(scope.row.startCost) }}</span>
          </div>
          <el-tag v-else size="mini" type="warning">待配置</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="派单技能" min-width="220" show-overflow-tooltip>
        <template slot-scope="scope">
          <span>{{ skillText(scope.row.requiredSkillCodes) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="排序" prop="sortOrder" width="72" align="center" />
      <el-table-column label="状态" width="90" align="center">
        <template slot-scope="scope">
          <el-tag size="mini" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="168" align="center">
        <template slot-scope="scope">{{ parseTime(scope.row.createTime) || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right" align="center">
        <template slot-scope="scope">
          <el-button v-hasPermi="['rescue:service:edit']" type="text" size="mini" @click="handleEdit(scope.row)">编辑</el-button>
          <el-button v-hasPermi="['rescue:service:remove']" type="text" size="mini" class="danger-text" @click="handleDelete(scope.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="form.id ? '编辑救援服务' : '新增救援服务'" :visible.sync="open" width="800px" top="5vh" custom-class="rescue-service-dialog" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="126px" class="rescue-service-form">
        <el-row :gutter="16" class="form-grid-row">
          <el-col :xs="24" :sm="12"><el-form-item label="服务名称" prop="serviceName"><el-input v-model="form.serviceName" maxlength="50" show-word-limit placeholder="如：拖车救援" /></el-form-item></el-col>
          <el-col :xs="24" :sm="12"><el-form-item label="显示排序" prop="sortOrder"><el-input-number v-model="form.sortOrder" :min="0" :precision="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16" class="form-grid-row">
          <el-col :xs="24" :sm="12"><el-form-item label="服务售价(元)" prop="startPrice"><el-input-number v-model="form.startPrice" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :xs="24" :sm="12"><el-form-item label="直接成本(元)" prop="startCost"><el-input-number v-model="form.startCost" :min="0" :precision="2" controls-position="right" style="width: 100%" placeholder="留空则待补录" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16" class="form-grid-row form-grid-row--icon">
          <el-col :span="24">
            <el-form-item label="服务图标">
              <ImageUpload v-model="form.icon" class="service-icon-upload" :limit="1" :file-size="5" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16" class="form-grid-row">
          <el-col :span="24">
            <el-form-item label="派单技能" prop="requiredSkillCodeList">
              <el-select v-model="form.requiredSkillCodeList" multiple filterable collapse-tags placeholder="请选择至少一项道路救援基础技能" style="width: 100%">
                <el-option-group v-for="group in skillGroups" :key="group.domain" :label="group.label">
                  <el-option v-for="item in group.options" :key="item.skillCode" :label="item.skillName" :value="item.skillCode" />
                </el-option-group>
              </el-select>
              <div class="field-help">启用服务至少选择一项“道路救援”技能；专项能力可叠加，不能单独使用。</div>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12"><el-form-item label="状态" prop="status"><el-radio-group v-model="form.status"><el-radio label="0">启用</el-radio><el-radio label="1">停用</el-radio></el-radio-group></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16" class="form-grid-row">
          <el-col :span="24"><el-form-item label="服务说明" prop="serviceDesc"><el-input v-model="form.serviceDesc" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请输入服务内容、适用场景和注意事项" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="运营备注"><el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="内部备注，不在 App 展示" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button :loading="submitting" type="primary" @click="submitForm">确定</el-button>
        <el-button :disabled="submitting" @click="open = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addRescueService,
  getRescueService,
  listRescueService,
  listRescueSkillOptions,
  removeRescueService,
  updateRescueService
} from '@/api/dist/rescueService'
import { amountRule, integerRangeRule, requiredMultiple, requiredSelect, requiredString } from '@/utils/dist-form-rules'

export default {
  name: 'DistRescueServiceAdmin',
  data() {
  return {
      loading: false,
      submitting: false,
      total: 0,
      open: false,
      serviceList: [],
      skillOptions: [],
      queryParams: { pageNum: 1, pageSize: 10, serviceName: undefined, status: undefined },
      statusOptions: [{ label: '启用', value: '0' }, { label: '停用', value: '1' }],
      form: this.getForm(),
      rules: {
        serviceName: [...requiredString('服务名称', 50)],
        serviceDesc: [...requiredString('服务说明', 500)],
        startPrice: amountRule('起步价', { min: 0, allowZero: true }),
        startCost: amountRule('直接成本', { min: 0, allowZero: true, required: false }),
        sortOrder: integerRangeRule('显示排序', { min: 0 }),
        status: requiredSelect('状态'),
        requiredSkillCodeList: requiredMultiple('派单技能')
      }
    }
  },
  computed: {
    skillGroups() {
      return [
        { domain: 'RESCUE', label: '道路救援基础技能', options: this.skillOptions.filter(item => item.serviceDomain === 'RESCUE') },
        { domain: 'SPECIAL', label: '专项附加技能', options: this.skillOptions.filter(item => item.serviceDomain === 'SPECIAL') }
      ]
    }
  },
  created() {
    this.getList()
    this.getSkillOptions()
  },
  methods: {
    getForm() {
      return { id: undefined, serviceName: '', icon: '', startPrice: 0, startCost: undefined, serviceDesc: '', requiredSkillCodeList: [], sortOrder: 0, status: '0', remark: '' }
    },
    getList() {
      this.loading = true
      listRescueService(this.queryParams).then(response => {
        const page = response.data || {}
        this.serviceList = page.records || []
        this.total = page.total || 0
      }).finally(() => { this.loading = false })
    },
    getSkillOptions() {
      listRescueSkillOptions().then(response => { this.skillOptions = response.data || [] })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams = { pageNum: 1, pageSize: 10, serviceName: undefined, status: undefined }
      this.getList()
    },
    handleAdd() {
      this.form = this.getForm()
      this.open = true
      this.$nextTick(() => this.$refs.formRef && this.$refs.formRef.clearValidate())
    },
    handleEdit(row) {
      getRescueService(row.id).then(response => {
        const data = response.data || {}
        this.form = Object.assign(this.getForm(), data, {
          requiredSkillCodeList: data.requiredSkillCodes ? data.requiredSkillCodes.split(',').filter(Boolean) : []
        })
        this.open = true
        this.$nextTick(() => this.$refs.formRef && this.$refs.formRef.clearValidate())
      })
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) return
        const codes = this.form.requiredSkillCodeList || []
        if (this.form.status === '0' && !codes.some(code => code.indexOf('RESCUE_') === 0)) {
          this.$modal.msgError('启用服务必须至少选择一项道路救援基础技能')
          return
        }
        const data = Object.assign({}, this.form, { requiredSkillCodes: codes.join(','), unitPrice: 0, unitCost: 0 })
        delete data.requiredSkillCodeList
        this.submitting = true
        const request = data.id ? updateRescueService(data) : addRescueService(data)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        }).finally(() => { this.submitting = false })
      })
    },
    handleDelete(row) {
      this.$modal.confirm('确认删除救援服务“' + row.serviceName + '”吗？删除后 App 不再展示，历史订单不受影响。').then(() => {
        return removeRescueService(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    money(value) {
      return value === undefined || value === null || value === '' ? '-' : Number(value).toFixed(2) + ' 元'
    },
    costConfigured(row) {
      return row.startCost !== undefined && row.startCost !== null && row.startCost !== ''
    },
    skillText(codes) {
      if (!codes) return '-'
      return codes.split(',').map(code => {
        const option = this.skillOptions.find(item => item.skillCode === code)
        return option ? option.skillName : code
      }).join('、')
    }
  }
}
</script>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; padding: 18px 20px; border: 1px solid #d8e9f5; border-radius: 14px; background: linear-gradient(135deg, #edf8ff 0%, #f7fcff 58%, #fff 100%); }
.page-title { font-size: 20px; font-weight: 600; color: #1f2d3d; }
.page-subtitle { margin-top: 6px; color: #52616e; line-height: 1.6; }
.cost-hint { margin-bottom: 14px; }
.filter-form { padding: 14px 16px 2px; margin-bottom: 14px; border-radius: 12px; background: #fff; box-shadow: 0 8px 24px rgba(31, 45, 61, .05); }
.form-grid-row { margin-bottom: 2px; }
.form-grid-row .el-form-item { margin-bottom: 16px; }
.form-grid-row--icon .el-form-item { margin-bottom: 10px; }
.service-icon { width: 46px; height: 46px; border-radius: 8px; vertical-align: middle; }
.service-icon-placeholder { display: inline-flex; align-items: center; justify-content: center; color: #7f9db3; background: #eef6fb; font-size: 20px; }
.service-icon-upload { min-height: 112px; }
.service-icon-upload ::v-deep .el-upload-list--picture-card .el-upload-list__item,
.service-icon-upload ::v-deep .el-upload--picture-card { width: 112px; height: 112px; line-height: 110px; }
.service-icon-upload ::v-deep .el-upload__tip { margin-top: 6px; line-height: 1.5; }
.cost-cell { display: flex; flex-direction: column; gap: 2px; color: #425466; font-variant-numeric: tabular-nums; }
.field-help { margin-top: 6px; color: #6a7b88; font-size: 12px; line-height: 1.5; }
.danger-text { color: #f56c6c; }
.rescue-service-dialog { display: flex; flex-direction: column; width: calc(100vw - 32px) !important; max-width: 800px; max-height: 90vh; }
.rescue-service-dialog ::v-deep .el-dialog__header { flex: 0 0 auto; padding: 20px 24px 12px; border-bottom: 1px solid #edf1f5; }
.rescue-service-dialog ::v-deep .el-dialog__title { color: #1f2d3d; font-size: 18px; font-weight: 600; }
.rescue-service-dialog ::v-deep .el-dialog__body { flex: 1 1 auto; max-height: calc(90vh - 132px); overflow-y: auto; padding: 18px 24px 4px !important; }
.rescue-service-dialog ::v-deep .el-dialog__footer { flex: 0 0 auto; padding: 12px 24px 18px; border-top: 1px solid #edf1f5; }
.rescue-service-dialog ::v-deep .el-dialog__body::-webkit-scrollbar { width: 6px; }
.rescue-service-dialog ::v-deep .el-dialog__body::-webkit-scrollbar-thumb { border-radius: 3px; background: #c9d4df; }
@media (max-width: 768px) { .page-head { flex-direction: column; } .page-head .el-button { align-self: stretch; } }
@media (max-width: 768px) { .rescue-service-dialog ::v-deep .el-dialog__body { padding: 16px 16px 2px !important; } .rescue-service-dialog ::v-deep .el-dialog__header { padding: 18px 16px 10px; } .rescue-service-dialog ::v-deep .el-dialog__footer { padding: 10px 16px 14px; } }
</style>

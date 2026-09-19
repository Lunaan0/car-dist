<template>
  <div class="mapping-page">
    <el-alert
      title="企宗后台负责模板角色、签署顺序、签署控件和字段控件；本页只维护业务合同与企宗资源的映射。"
      type="info"
      :closable="false"
      show-icon
      class="mapping-notice"
    />

    <div class="mapping-toolbar">
      <el-button type="primary" size="small" icon="el-icon-plus" v-hasPermi="['dist:qizongMapping:add']" @click="openCreate">新增映射</el-button>
      <el-radio-group v-model="enabledFilter" size="small" @change="loadMappings">
        <el-radio-button label="">全部</el-radio-button>
        <el-radio-button label="1">已启用</el-radio-button>
        <el-radio-button label="0">已停用</el-radio-button>
      </el-radio-group>
    </div>

    <el-table v-loading="loading" :data="mappings" border>
      <el-table-column label="合同类型" min-width="190">
        <template slot-scope="scope">
          <div class="mapping-name">{{ scope.row.templateName }}</div>
          <div class="mapping-code">{{ scope.row.templateKey }}</div>
        </template>
      </el-table-column>
      <el-table-column label="适用代理级别" width="130">
        <template slot-scope="scope">{{ companyTypeLabel(scope.row.applicableCompanyType) }}</template>
      </el-table-column>
      <el-table-column label="TemplateId" prop="templateCode" min-width="220" show-overflow-tooltip />
      <el-table-column label="模板版本" prop="templateVersion" min-width="130" />
      <el-table-column label="企业角色键" prop="organizationRoleKey" min-width="210" show-overflow-tooltip />
      <el-table-column label="个人角色键" prop="personRoleKey" min-width="210" show-overflow-tooltip />
      <el-table-column label="乙方企业角色键" prop="counterpartyOrganizationRoleKey" min-width="220" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.counterpartyOrganizationRoleKey || '-' }}</template>
      </el-table-column>
      <el-table-column label="启用状态" width="110" fixed="right">
        <template slot-scope="scope">
          <el-switch
            :value="scope.row.enabled"
            active-value="1"
            inactive-value="0"
            :loading="togglingId === scope.row.id"
            v-hasPermi="['dist:qizongMapping:toggle']"
            @change="value => toggleMapping(scope.row, value)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
        <template slot-scope="scope"><el-button type="text" size="mini" icon="el-icon-edit" v-hasPermi="['dist:qizongMapping:edit']" @click="openEdit(scope.row)">编辑</el-button></template>
      </el-table-column>
      <template slot="empty"><div class="empty-state">暂无企宗电子签映射</div></template>
    </el-table>

    <el-dialog :title="dialogTitle" :visible.sync="dialogOpen" width="680px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="150px" size="small">
        <el-form-item label="合同类型" prop="templateKey">
          <el-select v-model="form.templateKey" filterable placeholder="请选择合同类型" @change="handleContractTypeChange">
            <el-option v-for="item in contractTypes" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="映射名称" prop="templateName"><el-input v-model="form.templateName" maxlength="128" /></el-form-item>
        <el-form-item label="适用代理级别"><el-select v-model="form.applicableCompanyType" clearable placeholder="通用"><el-option label="省级代理" value="province" /><el-option label="市级代理" value="city" /><el-option label="区县级代理" value="district" /></el-select></el-form-item>
        <el-form-item label="企宗 TemplateId" prop="templateCode"><el-input v-model="form.templateCode" maxlength="128" /></el-form-item>
        <el-form-item label="模板版本" prop="templateVersion"><el-input v-model="form.templateVersion" maxlength="64" /></el-form-item>
        <el-form-item label="企业角色键" prop="organizationRoleKey"><el-input v-model="form.organizationRoleKey" maxlength="128" /></el-form-item>
        <el-form-item label="个人角色键"><el-input v-model="form.personRoleKey" maxlength="128" /></el-form-item>
        <el-form-item label="乙方企业角色键"><el-input v-model="form.counterpartyOrganizationRoleKey" maxlength="128" /></el-form-item>
        <el-form-item label="启用状态"><el-switch v-model="form.enabled" active-value="1" inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="dialogOpen = false">取消</el-button><el-button type="primary" :loading="saving" @click="submit">保存</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { addQizongMapping, listQizongMappings, setQizongMappingEnabled, updateQizongMapping } from '@/api/dist/qizongMapping'

const emptyForm = () => ({ id: undefined, templateKey: '', templateName: '', templateCode: '', templateVersion: '', organizationRoleKey: '', personRoleKey: '', counterpartyOrganizationRoleKey: '', applicableCompanyType: '', providerCode: 'qizong', enabled: '1', remark: '' })

export default {
  name: 'DistQizongMapping',
  data() {
    return {
      loading: false,
      saving: false,
      togglingId: undefined,
      enabledFilter: '',
      dialogOpen: false,
      dialogTitle: '',
      mappings: [],
      form: emptyForm(),
      contractTypes: [
        { value: 'province_operation', label: '省级经营协议', companyType: 'province' },
        { value: 'city_operation', label: '市级经营协议', companyType: 'city' },
        { value: 'district_operation', label: '区县级经营协议', companyType: 'district' },
        { value: 'car_purchase', label: '购车及经销综合协议' },
        { value: 'marketing_manager', label: '营销主管劳务合作协议' },
        { value: 'store_cooperation', label: '门店合作协议' },
        { value: 'area_authorization', label: '省级区域授权协议' }
      ],
      rules: {
        templateKey: [{ required: true, message: '请选择合同类型', trigger: 'change' }],
        templateName: [{ required: true, message: '请输入映射名称', trigger: 'blur' }],
        templateCode: [{ required: true, message: '请输入企宗 TemplateId', trigger: 'blur' }],
        templateVersion: [{ required: true, message: '请输入模板版本', trigger: 'blur' }],
        organizationRoleKey: [{ required: true, message: '请输入企业角色键', trigger: 'blur' }]
      }
    }
  },
  created() { this.loadMappings() },
  methods: {
    loadMappings() {
      this.loading = true
      listQizongMappings({ enabled: this.enabledFilter || undefined }).then(res => { this.mappings = res.data || [] }).finally(() => { this.loading = false })
    },
    companyTypeLabel(value) { return { province: '省级代理', city: '市级代理', district: '区县级代理' }[value] || '通用' },
    openCreate() { this.form = emptyForm(); this.dialogTitle = '新增企宗电子签映射'; this.dialogOpen = true; this.clearValidation() },
    openEdit(row) { this.form = { ...emptyForm(), ...row }; this.dialogTitle = '编辑企宗电子签映射'; this.dialogOpen = true; this.clearValidation() },
    handleContractTypeChange(value) {
      const selected = this.contractTypes.find(item => item.value === value)
      if (!selected) return
      this.form.templateName = this.form.templateName || selected.label
      this.form.applicableCompanyType = selected.companyType || ''
    },
    clearValidation() { this.$nextTick(() => { if (this.$refs.form) this.$refs.form.clearValidate() }) },
    submit() {
      this.$refs.form.validate(valid => {
        if (!valid) return
        if (!this.form.personRoleKey && !this.form.counterpartyOrganizationRoleKey) return this.$modal.msgError('个人角色键和乙方企业角色键至少填写一项')
        this.saving = true
        const request = this.form.id ? updateQizongMapping(this.form) : addQizongMapping(this.form)
        request.then(() => { this.$modal.msgSuccess('企宗电子签映射已保存'); this.dialogOpen = false; this.loadMappings() }).finally(() => { this.saving = false })
      })
    },
    toggleMapping(row, value) {
      this.togglingId = row.id
      setQizongMappingEnabled(row.id, value === '1').then(() => { row.enabled = value; this.$modal.msgSuccess(value === '1' ? '映射已启用' : '映射已停用') }).finally(() => { this.togglingId = undefined })
    }
  }
}
</script>

<style lang="scss" scoped>
.mapping-page { min-height: calc(100vh - 84px); padding: 16px; background: #f5f7fa; }
.mapping-notice { margin-bottom: 14px; }
.mapping-toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.mapping-name { color: #303133; font-weight: 600; line-height: 20px; }
.mapping-code { margin-top: 3px; color: #909399; font-size: 12px; line-height: 18px; }
.empty-state { padding: 28px 0; color: #909399; }
.el-select, .el-input { width: 100%; }
</style>

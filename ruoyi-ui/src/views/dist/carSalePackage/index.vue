<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">车辆套餐管理</div>
        <div class="page-subtitle">维护车型版本可选的加价服务包、优惠套餐和随单赠品；金额为 0 的套餐按下单即送处理，不改变订单车价。</div>
      </div>
      <el-button v-hasPermi="['dist:car:add']" type="primary" size="small" icon="el-icon-plus" @click="handleAdd">新增套餐</el-button>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="68px" class="filter-form">
      <el-form-item label="车型版本">
        <el-select v-model="queryParams.variantId" filterable clearable placeholder="全部版本" style="width: 290px">
          <el-option v-for="item in variantOptions" :key="item.variantId" :label="variantLabel(item)" :value="item.variantId" />
        </el-select>
      </el-form-item>
      <el-form-item label="套餐名称"><el-input v-model.trim="queryParams.packageName" clearable placeholder="请输入套餐名称" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.isActive" clearable placeholder="全部" style="width: 100px"><el-option label="上架" :value="true" /><el-option label="下架" :value="false" /></el-select>
      </el-form-item>
      <el-form-item><el-button type="primary" size="mini" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button size="mini" icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="packageList" border>
      <el-table-column label="车型" min-width="160" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.modelCode }} {{ scope.row.modelName }}</template></el-table-column>
      <el-table-column label="版本" prop="variantName" min-width="150" show-overflow-tooltip />
      <el-table-column label="套餐名称" prop="packageName" min-width="150" show-overflow-tooltip />
      <el-table-column label="套餐内容" min-width="220" show-overflow-tooltip><template slot-scope="scope">{{ (scope.row.packageContent || []).join(' / ') || '-' }}</template></el-table-column>
      <el-table-column label="金额" width="125" align="right"><template slot-scope="scope">{{ adjustmentText(scope.row.priceAdjustmentCents) }}</template></el-table-column>
      <el-table-column label="套餐类型" width="120" align="center"><template slot-scope="scope"><el-tag size="small" :type="adjustmentType(scope.row.priceAdjustmentCents).type">{{ adjustmentType(scope.row.priceAdjustmentCents).label }}</el-tag></template></el-table-column>
      <el-table-column label="状态" width="90" align="center"><template slot-scope="scope"><el-tag size="small" :type="scope.row.isActive ? 'success' : 'info'">{{ scope.row.isActive ? '上架' : '下架' }}</el-tag></template></el-table-column>
      <el-table-column label="排序" prop="sortOrder" width="70" align="center" />
      <el-table-column label="操作" width="140" fixed="right" align="center"><template slot-scope="scope"><el-button v-hasPermi="['dist:car:edit']" type="text" size="mini" @click="handleEdit(scope.row)">编辑</el-button><el-button v-hasPermi="['dist:car:remove']" type="text" size="mini" @click="handleDelete(scope.row)">删除</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="form.id ? '编辑车辆套餐' : '新增车辆套餐'" :visible.sync="open" width="720px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="所属车型版本" prop="variantId"><el-select v-model="form.variantId" filterable placeholder="请选择车型版本" style="width: 100%"><el-option v-for="item in variantOptions" :key="item.variantId" :label="variantLabel(item)" :value="item.variantId" /></el-select></el-form-item>
        <el-form-item label="套餐名称" prop="packageName"><el-input v-model.trim="form.packageName" maxlength="64" show-word-limit /></el-form-item>
        <el-form-item label="金额调整(元)" prop="priceYuan"><el-input-number v-model="form.priceYuan" :precision="2" controls-position="right" style="width: 100%" /><div class="form-tip">正数为加价服务包，负数为优惠套餐，0 为随单赠品或下单即送礼品。</div></el-form-item>
        <el-form-item label="套餐内容">
          <div class="package-content-editor">
            <div class="package-content-list">
              <el-tag v-for="item in form.contentTags" :key="item" closable size="small" @close="removeContentTag(item)">{{ item }}</el-tag>
              <el-input v-model.trim="form.contentInput" class="package-content-input" size="small" placeholder="输入内容后按回车" @keyup.enter.native.prevent="addContentTag" />
              <el-button type="text" size="mini" @click="addContentTag">添加</el-button>
            </div>
            <div class="form-tip">选填；每项单独录入，重复内容会自动忽略。</div>
          </div>
        </el-form-item>
        <el-form-item label="套餐说明"><el-input v-model.trim="form.description" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="上架状态" prop="isActive"><el-switch v-model="form.isActive" /></el-form-item></el-col><el-col :span="12"><el-form-item label="展示排序" prop="sortOrder"><el-input-number v-model="form.sortOrder" :min="0" :max="32767" :precision="0" controls-position="right" style="width: 100%" /></el-form-item></el-col></el-row>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="submitForm">确定</el-button><el-button @click="open = false">取消</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { addCarSalePackage, listCarSalePackageVariantOptions, listCarSalePackages, removeCarSalePackage, updateCarSalePackage } from '@/api/dist/carSalePackage'
import { requiredString, amountRule, integerRangeRule } from '@/utils/dist-form-rules'

export default {
  name: 'DistCarSalePackageAdmin',
  data() {
    return {
      loading: false, open: false, total: 0, packageList: [], variantOptions: [],
      queryParams: { pageNum: 1, pageSize: 10, variantId: undefined, packageName: undefined, isActive: undefined },
      form: this.emptyForm(),
      // 销售套餐表单校验：
      // - variantId：必选
      // - packageName：必填 + 长度 64
      // - priceYuan：金额校验，允许负数（优惠套餐）、允许 0（赠品）
      // - sortOrder：整数 0-32767
      // - isActive：上架状态 Boolean 必选（el-switch，默认 true 仍走表单校验保证不丢值）
      rules: {
        variantId: [{ required: true, message: '请选择所属车型版本', trigger: 'change' }],
        packageName: [...requiredString('套餐名称', 64)],
        priceYuan: amountRule('金额调整', { allowNegative: true, allowZero: true }),
        sortOrder: integerRangeRule('展示排序', { min: 0, max: 32767 }),
        isActive: [
          {
            required: true,
            validator: (rule, value, callback) => {
              if (value === undefined || value === null) {
                return callback(new Error('请选择上架状态'))
              }
              callback()
            },
            trigger: 'change'
          }
        ]
      }
    }
  },
  created() { this.loadVariantOptions(); this.getList() },
  methods: {
    emptyForm() { return { id: undefined, variantId: undefined, packageName: '', priceYuan: 0, contentTags: [], contentInput: '', description: '', isActive: true, sortOrder: 0, remark: '' } },
    loadVariantOptions() { listCarSalePackageVariantOptions().then(response => { this.variantOptions = response.data || [] }) },
    getList() { this.loading = true; listCarSalePackages(this.queryParams).then(response => { const page = response.data || {}; this.packageList = page.records || []; this.total = page.total || 0 }).finally(() => { this.loading = false }) },
    variantLabel(item) { return `${item.modelCode || ''} ${item.modelName || ''} - ${item.variantName || ''}` },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.resetForm('queryForm'); this.queryParams = { pageNum: 1, pageSize: 10, variantId: undefined, packageName: undefined, isActive: undefined }; this.getList() },
    handleAdd() { this.form = this.emptyForm(); this.open = true; this.$nextTick(() => this.resetForm('formRef')) },
    handleEdit(row) { this.form = { id: row.id, variantId: row.variantId, packageName: row.packageName, priceYuan: Number((Number(row.priceAdjustmentCents || 0) / 100).toFixed(2)), contentTags: [...(row.packageContent || [])], contentInput: '', description: row.description || '', isActive: row.isActive, sortOrder: row.sortOrder || 0, remark: row.remark || '' }; this.open = true },
    addContentTag() { const value = (this.form.contentInput || '').trim(); if (value && !this.form.contentTags.includes(value)) this.form.contentTags.push(value); this.form.contentInput = '' },
    removeContentTag(value) { this.form.contentTags = this.form.contentTags.filter(item => item !== value) },
    submitForm() { this.$refs.formRef.validate(valid => { if (!valid) return; this.addContentTag(); const data = Object.assign({}, this.form, { priceAdjustmentCents: Math.round(Number(this.form.priceYuan) * 100), packageContent: JSON.stringify(this.form.contentTags) }); delete data.priceYuan; delete data.contentTags; delete data.contentInput; const request = data.id ? updateCarSalePackage(data) : addCarSalePackage(data); request.then(() => { this.$modal.msgSuccess('保存成功'); this.open = false; this.getList() }) }) },
    handleDelete(row) { this.$modal.confirm('确认删除套餐“' + row.packageName + '”吗？').then(() => removeCarSalePackage(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.getList() }).catch(() => {}) },
    adjustmentText(cents) { const value = Number(cents || 0) / 100; return `${value > 0 ? '+' : ''}${value.toFixed(2)} 元` },
    adjustmentType(cents) { const value = Number(cents || 0); return value === 0 ? { label: '随单赠品', type: 'success' } : value > 0 ? { label: '加价服务包', type: 'warning' } : { label: '优惠套餐', type: 'danger' } }
  }
}
</script>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 20px; }
.page-title { color: #303133; font-size: 20px; font-weight: 600; }
.page-subtitle { margin-top: 8px; color: #909399; font-size: 13px; line-height: 20px; }
.filter-form { padding: 16px 16px 4px; margin-bottom: 16px; background: #f8fafc; }
.form-tip { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; }
.package-content-list { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; min-height: 32px; padding: 5px 8px; border: 1px solid #dcdfe6; border-radius: 4px; background: #fff; }
.package-content-list:focus-within { border-color: #409eff; }
.package-content-input { flex: 1 1 160px; min-width: 160px; }
.package-content-input ::v-deep .el-input__inner { padding: 0; border: 0; }
@media (max-width: 768px) { .page-head { display: block; } .page-head .el-button { margin-top: 12px; } }
</style>

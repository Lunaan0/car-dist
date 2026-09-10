<template>
  <el-dialog :visible="visible" append-to-body :title="'销售套餐 - ' + (variant.name || '-')" width="900px" @close="$emit('update:visible', false)">
    <div class="toolbar"><el-button type="primary" size="small" icon="el-icon-plus" @click="openAdd" v-hasPermi="['dist:car:edit']">新增套餐</el-button></div>
    <el-table v-loading="loading" :data="packages" border>
      <el-table-column label="套餐名称" prop="packageName" min-width="150" />
      <el-table-column label="价格调整" width="130"><template slot-scope="scope">{{ formatAdjustment(scope.row.priceAdjustmentCents) }}</template></el-table-column>
      <el-table-column label="套餐内容" min-width="230"><template slot-scope="scope">{{ (scope.row.packageContent || []).join(' / ') || '-' }}</template></el-table-column>
      <el-table-column label="上架状态" width="100"><template slot-scope="scope"><el-tag :type="scope.row.isActive ? 'success' : 'info'" size="small">{{ scope.row.isActive ? '上架中' : '已下架' }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="130"><template slot-scope="scope"><el-button type="text" size="mini" @click="openEdit(scope.row)" v-hasPermi="['dist:car:edit']">编辑</el-button><el-button type="text" size="mini" @click="remove(scope.row)" v-hasPermi="['dist:car:remove']">删除</el-button></template></el-table-column>
    </el-table>
    <el-dialog :visible.sync="formOpen" append-to-body :title="form.id ? '编辑销售套餐' : '新增销售套餐'" width="620px">
      <el-form ref="form" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="套餐名称" prop="packageName"><el-input v-model.trim="form.packageName" maxlength="64" /></el-form-item>
        <el-form-item label="价格调整" prop="priceYuan"><el-input-number v-model="form.priceYuan" :precision="2" style="width:100%" /><div class="tip">正数为服务包加价，负数为套餐优惠</div></el-form-item>
        <el-form-item label="套餐内容">
          <div class="package-content-editor">
            <div class="package-content-list">
              <el-tag v-for="item in form.contentTags" :key="item" closable size="small" @close="removeContentTag(item)">{{ item }}</el-tag>
              <el-input v-model.trim="form.contentInput" class="package-content-input" size="small" placeholder="输入内容后按回车" @keyup.enter.native.prevent="addContentTag" />
              <el-button type="text" size="mini" @click="addContentTag">添加</el-button>
            </div>
            <div class="tip">选填；每项单独录入，重复内容会自动忽略。</div>
          </div>
        </el-form-item>
        <el-form-item label="套餐说明"><el-input v-model.trim="form.description" type="textarea" maxlength="500" /></el-form-item>
        <el-form-item label="上架状态" prop="isActive"><el-switch v-model="form.isActive" /></el-form-item>
        <el-form-item label="排序" prop="sortOrder"><el-input-number v-model="form.sortOrder" :min="0" :max="32767" /></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="save">确定</el-button><el-button @click="formOpen = false">取消</el-button></div>
    </el-dialog>
  </el-dialog>
</template>

<script>
import { addCarSalePackage, listCarSalePackages, removeCarSalePackage, updateCarSalePackage } from '@/api/dist/car'
import { requiredString, amountRule, integerRangeRule, lengthRule, switchRequired } from '@/utils/dist-form-rules'
export default {
  name: 'CarSalePackageDialog', props: { visible: Boolean, variant: { type: Object, default: () => ({}) } },
  data() {
    return {
      loading: false,
      packages: [],
      formOpen: false,
      form: this.empty(),
      // 销售套餐表单校验：
      // - packageName：必填 + 长度 64
      // - priceYuan：金额校验，允许负数（优惠套餐）、允许 0（赠品）
      // - sortOrder：整数 0-32767
      rules: {
        packageName: [...requiredString('套餐名称', 64)],
        priceYuan: amountRule('价格调整', { allowNegative: true, allowZero: true }),
        // 上架状态：boolean 开关，业务上必须明确（true=上架 / false=下架）
        isActive: switchRequired('上架状态'),
        sortOrder: integerRangeRule('排序', { min: 0, max: 32767 })
      }
    }
  },
  watch: { visible(open) { if (open) this.load() } },
  methods: {
    empty() { return { id: undefined, variantId: undefined, packageName: '', priceYuan: 0, contentTags: [], contentInput: '', description: '', isActive: true, sortOrder: 0, remark: '' } },
    load() { if (!this.variant.id) return; this.loading = true; listCarSalePackages(this.variant.id).then(response => { this.packages = response.data || [] }).finally(() => { this.loading = false }) },
    openAdd() { this.form = this.empty(); this.form.variantId = this.variant.id; this.formOpen = true },
    openEdit(row) { this.form = { id: row.id, variantId: row.variantId, packageName: row.packageName, priceYuan: Number((Number(row.priceAdjustmentCents) / 100).toFixed(2)), contentTags: [...(row.packageContent || [])], contentInput: '', description: row.description || '', isActive: row.isActive, sortOrder: row.sortOrder || 0, remark: row.remark || '' }; this.formOpen = true },
    addContentTag() { const value = (this.form.contentInput || '').trim(); if (value && !this.form.contentTags.includes(value)) this.form.contentTags.push(value); this.form.contentInput = '' },
    removeContentTag(value) { this.form.contentTags = this.form.contentTags.filter(item => item !== value) },
    save() { this.$refs.form.validate(valid => { if (!valid) return; this.addContentTag(); const data = Object.assign({}, this.form, { priceAdjustmentCents: Math.round(Number(this.form.priceYuan || 0) * 100), packageContent: JSON.stringify(this.form.contentTags) }); delete data.priceYuan; delete data.contentTags; delete data.contentInput; const request = data.id ? updateCarSalePackage(data) : addCarSalePackage(data); request.then(() => { this.$modal.msgSuccess('保存成功'); this.formOpen = false; this.load() }) }) },
    remove(row) { this.$modal.confirm('确认删除套餐“' + row.packageName + '”吗？').then(() => removeCarSalePackage(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.load() }).catch(() => {}) },
    formatAdjustment(cents) { const value = Number(cents || 0) / 100; return (value > 0 ? '+' : '') + value.toFixed(2) + ' 元' }
  }
}
</script>

<style scoped>.toolbar { margin-bottom: 12px; }.tip { margin-top: 6px; color: #909399; font-size: 12px; line-height: 18px; }.package-content-list { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; min-height: 32px; padding: 5px 8px; border: 1px solid #dcdfe6; border-radius: 4px; background: #fff; }.package-content-list:focus-within { border-color: #409eff; }.package-content-input { flex: 1 1 160px; min-width: 160px; }.package-content-input ::v-deep .el-input__inner { padding: 0; border: 0; }</style>

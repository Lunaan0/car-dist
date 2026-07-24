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
        <el-form-item label="套餐内容"><el-input v-model="form.contentText" type="textarea" :rows="3" placeholder="每行一项" /></el-form-item>
        <el-form-item label="套餐说明"><el-input v-model.trim="form.description" type="textarea" maxlength="500" /></el-form-item>
        <el-form-item label="上架状态"><el-switch v-model="form.isActive" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortOrder" :min="0" :max="32767" /></el-form-item>
        <el-form-item label="备注"><el-input v-model.trim="form.remark" maxlength="255" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" @click="save">确定</el-button><el-button @click="formOpen = false">取消</el-button></div>
    </el-dialog>
  </el-dialog>
</template>

<script>
import { addCarSalePackage, listCarSalePackages, removeCarSalePackage, updateCarSalePackage } from '@/api/dist/car'
export default {
  name: 'CarSalePackageDialog', props: { visible: Boolean, variant: { type: Object, default: () => ({}) } },
  data() { return { loading: false, packages: [], formOpen: false, form: this.empty(), rules: { packageName: [{ required: true, message: '请输入套餐名称', trigger: 'blur' }], priceYuan: [{ required: true, message: '请输入价格调整', trigger: 'change' }] } } },
  watch: { visible(open) { if (open) this.load() } },
  methods: {
    empty() { return { id: undefined, variantId: undefined, packageName: '', priceYuan: 0, contentText: '', description: '', isActive: true, sortOrder: 0, remark: '' } },
    load() { if (!this.variant.id) return; this.loading = true; listCarSalePackages(this.variant.id).then(response => { this.packages = response.data || [] }).finally(() => { this.loading = false }) },
    openAdd() { this.form = this.empty(); this.form.variantId = this.variant.id; this.formOpen = true },
    openEdit(row) { this.form = { id: row.id, variantId: row.variantId, packageName: row.packageName, priceYuan: Number((Number(row.priceAdjustmentCents) / 100).toFixed(2)), contentText: (row.packageContent || []).join('\n'), description: row.description || '', isActive: row.isActive, sortOrder: row.sortOrder || 0, remark: row.remark || '' }; this.formOpen = true },
    save() { this.$refs.form.validate(valid => { if (!valid) return; const data = Object.assign({}, this.form, { priceAdjustmentCents: Math.round(Number(this.form.priceYuan || 0) * 100), packageContent: JSON.stringify(this.form.contentText.split('\n').map(item => item.trim()).filter(Boolean)) }); delete data.priceYuan; delete data.contentText; const request = data.id ? updateCarSalePackage(data) : addCarSalePackage(data); request.then(() => { this.$modal.msgSuccess('保存成功'); this.formOpen = false; this.load() }) }) },
    remove(row) { this.$modal.confirm('确认删除套餐“' + row.packageName + '”吗？').then(() => removeCarSalePackage(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.load() }).catch(() => {}) },
    formatAdjustment(cents) { const value = Number(cents || 0) / 100; return (value > 0 ? '+' : '') + value.toFixed(2) + ' 元' }
  }
}
</script>

<style scoped>.toolbar { margin-bottom: 12px; }.tip { color: #909399; font-size: 12px; }</style>

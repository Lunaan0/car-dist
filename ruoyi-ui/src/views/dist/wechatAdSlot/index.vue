<template>
  <div class="app-container">
    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true">
      <el-form-item label="广告位代码"><el-input v-model="queryParams.slotCode" clearable placeholder="例如 HOME_BANNER" @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item label="状态"><el-select v-model="queryParams.status" clearable placeholder="全部"><el-option label="启用" value="0" /><el-option label="停用" value="1" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>
    <el-row :gutter="10" class="mb8"><el-col :span="1.5"><el-button v-hasPermi="['dist:wechatAdSlot:add']" type="primary" icon="el-icon-plus" size="mini" @click="handleAdd">新增广告位</el-button></el-col></el-row>
    <el-table v-loading="loading" :data="slotList" border>
      <el-table-column label="代码" prop="slotCode" min-width="150" />
      <el-table-column label="名称" prop="slotName" min-width="150" show-overflow-tooltip />
      <el-table-column label="页面" prop="pageCode" min-width="120" />
      <el-table-column label="组件" prop="componentType" width="110" />
      <el-table-column label="样式" prop="adType" width="100"><template slot-scope="scope">{{ scope.row.adType || '-' }}</template></el-table-column>
      <el-table-column label="刷新间隔" width="110"><template slot-scope="scope">{{ scope.row.adIntervals ? `${scope.row.adIntervals}s` : '不刷新' }}</template></el-table-column>
      <el-table-column label="广告单元 ID" prop="unitId" min-width="190" show-overflow-tooltip />
      <el-table-column label="状态" width="90"><template slot-scope="scope"><el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag></template></el-table-column>
      <el-table-column label="最近运行" min-width="180"><template slot-scope="scope"><span v-if="scope.row.lastRuntimeStatus === 'LOAD'" class="runtime-success">加载成功</span><el-tooltip v-else-if="scope.row.lastRuntimeStatus === 'ERROR'" :content="scope.row.lastErrorMessage || '微信广告组件返回错误'" placement="top"><span class="runtime-error">加载失败{{ scope.row.lastErrorCode ? ` (${scope.row.lastErrorCode})` : '' }}</span></el-tooltip><span v-else>-</span><div v-if="scope.row.lastRuntimeTime" class="runtime-time">{{ scope.row.lastRuntimeTime }}</div></template></el-table-column>
      <el-table-column label="操作" width="150" fixed="right"><template slot-scope="scope"><el-button v-hasPermi="['dist:wechatAdSlot:edit']" type="text" size="mini" @click="handleUpdate(scope.row)">编辑</el-button><el-button v-if="scope.row.slotCode !== 'HOME_BANNER'" v-hasPermi="['dist:wechatAdSlot:remove']" type="text" size="mini" @click="handleDelete(scope.row)">删除</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    <el-dialog :title="form.id ? '编辑微信广告位' : '新增微信广告位'" :visible.sync="open" width="680px" append-to-body>
      <el-alert title="仅填写当前微信小程序 AppID 在公众平台创建的广告单元 ID；自营运营内容请在“车主首页内容”中维护。" type="warning" :closable="false" class="mb16" />
      <el-form ref="slotForm" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="广告位代码" prop="slotCode"><el-input v-model="form.slotCode" :disabled="Boolean(form.id)" placeholder="例如 HOME_BANNER" /></el-form-item>
        <el-form-item label="广告位名称" prop="slotName"><el-input v-model="form.slotName" /></el-form-item>
        <el-form-item label="页面代码" prop="pageCode"><el-input v-model="form.pageCode" placeholder="例如 owner_home" /></el-form-item>
        <el-form-item label="组件类型" prop="componentType"><el-select v-model="form.componentType" style="width:100%" @change="handleComponentTypeChange"><el-option label="ad（Banner / 视频 / 格子）" value="ad" /><el-option label="ad-custom（原生模板，基础库 2.10.4）" value="ad-custom" /></el-select></el-form-item>
        <el-form-item v-if="form.componentType === 'ad'" label="广告样式" prop="adType"><el-select v-model="form.adType" style="width:100%"><el-option label="Banner" value="banner" /><el-option label="视频" value="video" /><el-option label="格子" value="grid" /></el-select></el-form-item>
        <el-form-item label="广告单元 ID" prop="unitId"><el-input v-model="form.unitId" placeholder="adunit-xxxxxxxxxxxxxxxx" /></el-form-item>
        <el-form-item label="自动刷新" prop="adIntervals"><el-input-number v-model="form.adIntervals" :min="30" :max="86400" controls-position="right" placeholder="不填则不自动刷新" /><span class="field-tip">留空表示不自动刷新，填写时不得小于 30 秒。</span></el-form-item>
        <el-form-item label="状态" prop="status"><el-radio-group v-model="form.status"><el-radio label="0">启用</el-radio><el-radio label="1">停用</el-radio></el-radio-group></el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="open = false">取消</el-button><el-button type="primary" @click="submitForm">确定</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { addWechatAdSlot, getWechatAdSlot, listWechatAdSlot, removeWechatAdSlot, updateWechatAdSlot } from '@/api/dist/wechatAdSlot'

export default {
  name: 'DistWechatAdSlot',
  data() {
    return {
      loading: false,
      open: false,
      total: 0,
      slotList: [],
      queryParams: { pageNum: 1, pageSize: 10, slotCode: undefined, status: undefined },
      form: {},
      rules: {
        slotCode: [{ required: true, pattern: /^[A-Z][A-Z0-9_]{0,63}$/, message: '请输入大写字母开头的广告位代码', trigger: 'blur' }],
        slotName: [{ required: true, message: '请输入广告位名称', trigger: 'blur' }],
        pageCode: [{ required: true, message: '请输入页面代码', trigger: 'blur' }],
        componentType: [{ required: true, message: '请选择组件类型', trigger: 'change' }],
        unitId: [{ required: true, message: '请输入微信广告单元 ID', trigger: 'blur' }],
        adType: [{ validator: (rule, value, callback) => this.form.componentType !== 'ad' || value ? callback() : callback(new Error('请选择广告样式')), trigger: 'change' }],
        status: [{ required: true, message: '请选择状态', trigger: 'change' }]
      }
    }
  },
  created() { this.getList() },
  methods: {
    getList() {
      this.loading = true
      listWechatAdSlot(this.queryParams).then(res => {
        const page = res.data || {}
        this.slotList = page.records || []
        this.total = page.total || 0
      }).finally(() => { this.loading = false })
    },
    reset() {
      this.form = { id: undefined, slotCode: '', slotName: '', pageCode: '', componentType: 'ad', unitId: '', adType: 'banner', adIntervals: undefined, status: '1', remark: '' }
      this.resetForm('slotForm')
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.resetForm('queryForm'); this.handleQuery() },
    handleAdd() { this.reset(); this.open = true },
    handleUpdate(row) { this.reset(); getWechatAdSlot(row.id).then(res => { this.form = res.data; this.open = true }) },
    handleComponentTypeChange(value) { if (value === 'ad-custom') this.form.adType = '' },
    submitForm() {
      this.$refs.slotForm.validate(valid => {
        if (valid) (this.form.id ? updateWechatAdSlot : addWechatAdSlot)(this.form).then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
    },
    handleDelete(row) { this.$modal.confirm(`确认删除广告位“${row.slotName}”吗？`).then(() => removeWechatAdSlot(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.getList() }).catch(() => {}) }
  }
}
</script>

<style scoped>
.field-tip { margin-left: 10px; color: #909399; font-size: 12px; }
.runtime-success { color: #67c23a; }
.runtime-error { color: #f56c6c; cursor: help; }
.runtime-time { margin-top: 3px; color: #909399; font-size: 12px; }
</style>

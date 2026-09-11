<template>
  <div class="owner-user-page">
    <el-card shadow="never">
      <el-form :model="queryParams" size="small" :inline="true" label-width="78px">
        <el-form-item label="关键词"><el-input v-model="queryParams.keyword" clearable placeholder="账号或姓名" @keyup.enter.native="handleQuery" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="queryParams.phone" clearable placeholder="请输入手机号" @keyup.enter.native="handleQuery" /></el-form-item>
        <el-form-item label="账号状态">
          <el-select v-model="queryParams.status" clearable placeholder="全部状态"><el-option label="启用" :value="false" /><el-option label="停用" :value="true" /></el-select>
        </el-form-item>
        <el-form-item label="地区"><el-input v-model="queryParams.provinceName" clearable placeholder="省份" /></el-form-item>
        <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="owner-table-card">
      <div slot="header" class="table-header"><span>车主用户</span><span class="table-header__hint">共 {{ total }} 个账号</span></div>
      <el-table v-loading="loading" :data="list">
        <el-table-column label="账号" prop="username" min-width="140" />
        <el-table-column label="姓名" prop="realName" min-width="110" />
        <el-table-column label="手机号" prop="phone" min-width="130" />
        <el-table-column label="地区" min-width="180"><template slot-scope="scope">{{ formatRegion(scope.row) }}</template></el-table-column>
        <el-table-column label="微信绑定" width="100" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.wechatBound ? 'success' : 'info'">{{ scope.row.wechatBound ? '已绑定' : '未绑定' }}</el-tag></template></el-table-column>
        <el-table-column label="账号状态" width="100" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.status ? 'danger' : 'success'">{{ scope.row.status ? '停用' : '启用' }}</el-tag></template></el-table-column>
        <el-table-column label="创建时间" prop="createTime" width="170" />
        <el-table-column label="更新时间" prop="updateTime" width="170" />
        <el-table-column label="操作" width="150" fixed="right" align="center">
          <template slot-scope="scope">
            <el-button v-hasPermi="['owner:user:edit']" type="text" size="mini" @click="handleEdit(scope.row)">编辑</el-button>
            <el-button v-hasPermi="['owner:user:status']" type="text" size="mini" :class="scope.row.status ? 'enable-action' : 'disable-action'" @click="handleStatus(scope.row)">{{ scope.row.status ? '启用' : '停用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    </el-card>

    <el-dialog title="编辑车主资料" :visible.sync="dialogVisible" width="720px" top="6vh" append-to-body custom-class="owner-edit-dialog">
      <el-form ref="form" :model="form" :rules="rules" label-width="88px" class="owner-edit-form">
        <section class="owner-form-section">
          <div class="owner-form-section__title">基础信息</div>
          <el-row :gutter="24">
            <el-col :span="12"><el-form-item label="账号" prop="username"><el-input v-model="form.username" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="姓名" prop="realName"><el-input v-model="form.realName" /></el-form-item></el-col>
          </el-row>
        </section>

        <section class="owner-form-section">
          <div class="owner-form-section__title">联系方式</div>
          <el-row :gutter="24">
            <el-col :span="12"><el-form-item label="手机号" prop="phone"><el-input v-model="form.phone" type="tel" maxlength="11" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="邮箱"><el-input v-model="form.email" type="email" /></el-form-item></el-col>
          </el-row>
        </section>

        <section class="owner-form-section">
          <div class="owner-form-section__title">身份与状态</div>
          <el-row :gutter="24">
            <el-col :span="12"><el-form-item label="身份证号"><el-input v-model="form.idCardNo" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="账号状态"><el-radio-group v-model="form.status"><el-radio-button :label="false">启用</el-radio-button><el-radio-button :label="true">停用</el-radio-button></el-radio-group></el-form-item></el-col>
          </el-row>
        </section>

        <section class="owner-form-section">
          <div class="owner-form-section__title">归属地区</div>
          <el-row :gutter="24">
            <el-col :span="8"><el-form-item label="省份"><el-input v-model="form.provinceName" /></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="城市"><el-input v-model="form.cityName" /></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="区县"><el-input v-model="form.districtName" /></el-form-item></el-col>
          </el-row>
        </section>

        <section class="owner-form-section owner-form-section--last">
          <div class="owner-form-section__title">补充说明</div>
          <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="可填写车主服务或跟进备注" /></el-form-item>
        </section>
      </el-form>
      <div slot="footer"><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" :loading="saving" @click="submitForm">保存</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { listOwnerUser, getOwnerUser, updateOwnerUser, updateOwnerUserStatus } from '@/api/dist/owner'

export default {
  name: 'OwnerUser',
  data() {
    return {
      loading: false, saving: false, dialogVisible: false, list: [], total: 0,
      queryParams: { pageNum: 1, pageSize: 10, keyword: undefined, phone: undefined, status: undefined, provinceName: undefined },
      form: {},
      rules: {
        username: [{ required: true, message: '账号名称不能为空', trigger: 'blur' }],
        realName: [{ required: true, message: '真实姓名不能为空', trigger: 'blur' }],
        phone: [{ required: true, message: '手机号不能为空', trigger: 'blur' }, { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
      }
    }
  },
  created() { this.getList() },
  methods: {
    getList() {
      this.loading = true
      listOwnerUser(this.queryParams).then(response => {
        this.list = response.data.records || []
        this.total = response.data.total || 0
      }).finally(() => { this.loading = false })
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() { this.queryParams = { pageNum: 1, pageSize: 10, keyword: undefined, phone: undefined, status: undefined, provinceName: undefined }; this.getList() },
    formatRegion(row) { return [row.provinceName, row.cityName, row.districtName].filter(Boolean).join(' / ') || '-' },
    handleEdit(row) {
      getOwnerUser(row.id).then(response => { this.form = response.data; this.dialogVisible = true })
    },
    submitForm() {
      this.$refs.form.validate(valid => {
        if (!valid) return
        this.saving = true
        updateOwnerUser(this.form).then(() => { this.$modal.msgSuccess('保存成功'); this.dialogVisible = false; this.getList() }).finally(() => { this.saving = false })
      })
    },
    handleStatus(row) {
      const nextStatus = !row.status
      const action = nextStatus ? '停用' : '启用'
      this.$modal.confirm(`确认${action}车主账号“${row.username}”吗？`).then(() => updateOwnerUserStatus({ id: row.id, status: nextStatus })).then(() => { this.$modal.msgSuccess(`${action}成功`); this.getList() })
    }
  }
}
</script>

<style scoped>
.owner-user-page { padding: 16px; }
.owner-table-card { margin-top: 16px; }
.table-header { display: flex; align-items: center; justify-content: space-between; font-weight: 600; }
.table-header__hint { color: #909399; font-size: 12px; font-weight: 400; }
.enable-action { color: #67c23a; }
.disable-action { color: #f56c6c; }

.owner-edit-form { padding: 0 4px; }
.owner-edit-form >>> .el-row { display: flex; flex-wrap: wrap; }
.owner-edit-form >>> .el-col { float: none; }
.owner-form-section { padding-bottom: 4px; margin-bottom: 20px; border-bottom: 1px solid #ebeef5; }
.owner-form-section--last { padding-bottom: 0; margin-bottom: 0; border-bottom: 0; }
.owner-form-section__title { position: relative; margin-bottom: 18px; padding-left: 12px; color: #303133; font-size: 14px; font-weight: 600; line-height: 20px; }
.owner-form-section__title::before { position: absolute; top: 3px; left: 0; width: 3px; height: 14px; border-radius: 2px; background: #409eff; content: ''; }
.owner-edit-form >>> .el-form-item { margin-bottom: 18px; }
.owner-edit-form >>> .el-form-item__label { color: #606266; font-weight: 500; }
.owner-edit-form >>> .el-radio-group { display: flex; }
.owner-edit-form >>> .el-radio-button { flex: 1; }
.owner-edit-form >>> .el-radio-button__inner { width: 100%; }
.owner-edit-form >>> .el-textarea__inner { min-height: 88px !important; padding-bottom: 24px; }
.owner-edit-dialog >>> .el-dialog__body { padding: 20px 28px 8px; }
.owner-edit-dialog >>> .el-dialog__footer { padding: 14px 28px 20px; border-top: 1px solid #ebeef5; }

@media screen and (max-width: 768px) {
  .owner-edit-dialog { width: calc(100% - 24px) !important; margin: 0 auto; }
  .owner-edit-dialog >>> .el-dialog__body { padding: 18px 18px 4px; }
  .owner-edit-dialog >>> .el-dialog__footer { padding: 12px 18px 16px; }
  .owner-edit-form >>> .el-col-8 { width: 100%; }
}
</style>

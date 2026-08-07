<template>
  <div class="app-container">
    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch" label-width="92px">
      <el-form-item label="门店名称" prop="storeName">
        <el-input v-model="queryParams.storeName" placeholder="请输入门店名称" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="合同状态" prop="contractStatus">
        <el-select v-model="queryParams.contractStatus" placeholder="请选择合同状态" clearable>
          <el-option v-for="item in contractStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="门店状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="请选择门店状态" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:user:add']">新增门店</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" v-hasPermi="['dist:store:export']">导出</el-button>
      </el-col>
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="storeList">
      <el-table-column label="门店ID" align="center" prop="id" width="90" />
      <el-table-column label="门店名称" align="center" prop="storeName" :show-overflow-tooltip="true" />
      <el-table-column label="门店管理员" align="center" prop="managerName" :show-overflow-tooltip="true" />
      <el-table-column label="管理员手机号" align="center" prop="managerPhone" width="130" />
      <el-table-column label="门店地址" align="center" prop="location" :show-overflow-tooltip="true" />
      <el-table-column label="合同状态" align="center" width="120">
        <template slot-scope="scope">
          <el-tag size="small" :type="contractStatusType(scope.row.contractStatus)">{{ formatContractStatus(scope.row.contractStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="签约证明" align="center" width="130">
        <template slot-scope="scope">
          <el-link v-if="scope.row.contractUrl" type="primary" :href="resolveFileUrl(scope.row.contractUrl)" target="_blank">查看文件</el-link>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="签约时间" align="center" prop="signedTime" width="160">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.signedTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="门店状态" align="center" width="100">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.status === '1' ? 'danger' : 'success'">{{ scope.row.status === '1' ? '停用' : '正常' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="180" class-name="small-padding fixed-width">
        <template slot-scope="scope">
          <el-button size="mini" type="text" icon="el-icon-view" @click="handleView(scope.row)" v-hasPermi="['dist:store:query']">详情</el-button>
          <el-button size="mini" type="text" icon="el-icon-upload2" @click="handleProof(scope.row)" v-hasPermi="['dist:store:edit']">{{ scope.row.contractUrl ? '替换证明' : '补传证明' }}</el-button>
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

    <el-dialog title="门店详情" :visible.sync="open" width="520px" append-to-body>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="门店名称">{{ detail.storeName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="门店管理员ID">{{ detail.userId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="门店地址" :span="2">{{ detail.location || '-' }}</el-descriptions-item>
        <el-descriptions-item label="合同状态">{{ formatContractStatus(detail.contractStatus) }}</el-descriptions-item>
        <el-descriptions-item label="合同编号">{{ detail.contractNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="签约证明" :span="2"><el-link v-if="detail.contractUrl" type="primary" :href="resolveFileUrl(detail.contractUrl)" target="_blank">查看签约证明</el-link><span v-else>未上传</span></el-descriptions-item>
        <el-descriptions-item label="签约时间">{{ parseTime(detail.signedTime) || '-' }}</el-descriptions-item>
        <el-descriptions-item label="门店状态">{{ detail.status === '1' ? '停用' : '正常' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog title="补充签约证明" :visible.sync="proofOpen" width="520px" append-to-body>
      <el-alert title="上传证明后门店会进入待审核状态；该操作不会直接变更为已签约。" type="info" :closable="false" show-icon class="mb12" />
      <el-form label-width="100px">
        <el-form-item label="门店名称">{{ proofForm.storeName }}</el-form-item>
        <el-form-item label="签约证明"><file-upload v-model="proofForm.contractUrl" :limit="1" :file-size="10" :file-type="['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png']" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="proofOpen = false">取消</el-button><el-button type="primary" @click="submitProof">保存</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { exportDistStore, getDistStore, listDistStore, updateDistStore } from '@/api/dist/store'
import { isExternal } from '@/utils/validate'

export default {
  name: 'DistStoreAdmin',
  data() {
    return {
      loading: false,
      showSearch: true,
      total: 0,
      storeList: [],
      open: false,
      detail: {},
      proofOpen: false,
      proofForm: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        storeName: undefined,
        contractStatus: undefined,
        status: undefined
      },
      contractStatusOptions: [
        { label: '未签约', value: 'unsigned' },
        { label: '待签约', value: 'pending' },
        { label: '已签约', value: 'signed' },
        { label: '已取消', value: 'cancelled' }
      ],
      statusOptions: [
        { label: '正常', value: '0' },
        { label: '停用', value: '1' }
      ]
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listDistStore(this.queryParams).then(response => {
        const page = response.data || {}
        this.storeList = page.records || []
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
      this.queryParams.pageNum = 1
      this.queryParams.pageSize = 10
      this.getList()
    },
    formatContractStatus(value) {
      const item = this.contractStatusOptions.find(option => option.value === value)
      return item ? item.label : value || '-'
    },
    contractStatusType(value) {
      if (value === 'signed') {
        return 'success'
      }
      if (value === 'pending') {
        return 'warning'
      }
      if (value === 'cancelled') {
        return 'danger'
      }
      return 'info'
    },
    handleView(row) {
      getDistStore(row.id).then(response => {
        this.detail = response.data || {}
        this.open = true
      })
    },
    handleAdd() {
      this.$router.push({ name: 'DistUserAdmin', query: { action: 'add-store' } })
    },
    handleProof(row) {
      getDistStore(row.id).then(response => {
        this.proofForm = response.data || {}
        this.proofOpen = true
      })
    },
    submitProof() {
      if (!this.proofForm.contractUrl) {
        this.$modal.msgError('请先上传签约证明')
        return
      }
      updateDistStore(this.proofForm).then(() => {
        this.$modal.msgSuccess('签约证明已保存，门店进入待审核状态')
        this.proofOpen = false
        this.getList()
      })
    },
    resolveFileUrl(url) {
      return isExternal(url) ? url : process.env.VUE_APP_BASE_API + url
    },
    handleExport() {
      exportDistStore(this.queryParams)
    }
  }
}
</script>

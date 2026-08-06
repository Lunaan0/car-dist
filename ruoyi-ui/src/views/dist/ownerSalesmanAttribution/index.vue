<template>
  <div class="app-container attribution-page">
    <header class="page-header">
      <div>
        <h2>车主分佣业务员</h2>
        <p>管理配件、售后和充电业务使用的车主业务员归属。</p>
      </div>
      <div class="page-count"><strong>{{ total }}</strong><span>位车主</span></div>
    </header>

    <el-form :model="query" inline size="small" class="query-form">
      <el-form-item label="车主">
        <el-input v-model="query.ownerKeyword" clearable placeholder="姓名、账号或手机号" @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item label="业务员">
        <el-input v-model="query.salesmanKeyword" clearable placeholder="姓名、账号或手机号" @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item label="门店">
        <el-select v-model="query.storeId" clearable filterable placeholder="全部门店">
          <el-option v-for="store in storeOptions" :key="store.storeId" :label="store.storeName" :value="store.storeId" />
        </el-select>
      </el-form-item>
      <el-form-item label="归属状态">
        <el-select v-model="query.attributed" clearable placeholder="全部">
          <el-option label="已有归属" :value="true" />
          <el-option label="尚无归属" :value="false" />
        </el-select>
      </el-form-item>
      <el-form-item label="归属来源">
        <el-select v-model="query.sourceType" clearable placeholder="全部来源">
          <el-option label="业务员推荐" value="salesman_referral" />
          <el-option label="最新购车订单" value="latest_car_order" />
          <el-option label="后台人工修正" value="manual_assignment" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="search">查询</el-button>
        <el-button icon="el-icon-refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="records" border>
      <el-table-column label="车主" min-width="175">
        <template slot-scope="{ row }">
          <div class="identity-name">{{ row.ownerRealName || row.ownerUsername || '-' }}</div>
          <div class="secondary-text">{{ row.ownerPhone || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="购车依据" min-width="185">
        <template slot-scope="{ row }">
          <template v-if="row.latestCarOrderId">
            <div>{{ row.latestCarOrderNo || row.latestCarOrderId }}</div>
            <div class="secondary-text">{{ parseTime(row.latestCarOrderTime) }}</div>
          </template>
          <el-tag v-else type="info" size="mini">暂无购车订单</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="分佣业务员" min-width="180">
        <template slot-scope="{ row }">
          <template v-if="row.salesmanUserId">
            <div class="identity-name">{{ row.salesmanRealName || row.salesmanUsername || '-' }}</div>
            <div class="secondary-text">{{ row.salesmanPhone || '-' }}</div>
          </template>
          <el-tag v-else type="warning" size="mini">未分配</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="分佣门店" prop="storeName" min-width="155" show-overflow-tooltip>
        <template slot-scope="{ row }">{{ row.storeName || '-' }}</template>
      </el-table-column>
      <el-table-column label="来源" width="130" align="center">
        <template slot-scope="{ row }">
          <el-tag v-if="row.sourceType" :type="sourceTag(row.sourceType)" size="mini">{{ sourceText(row.sourceType) }}</el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="保护状态" width="115" align="center">
        <template slot-scope="{ row }">
          <el-tooltip v-if="row.permanent" content="业务员推荐形成的永久归属不可调整" placement="top">
            <el-tag type="danger" size="mini"><i class="el-icon-lock" /> 永久</el-tag>
          </el-tooltip>
          <el-tag v-else-if="row.attributionId" type="success" size="mini">可更新</el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="归属时间" width="170" align="center">
        <template slot-scope="{ row }">{{ parseTime(row.boundTime) || '-' }}</template>
      </el-table-column>
      <el-table-column label="调整记录" min-width="170" show-overflow-tooltip>
        <template slot-scope="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right" align="center">
        <template slot-scope="{ row }">
          <el-button
            v-if="!row.permanent && row.latestCarOrderId"
            v-hasPermi="['dist:owner-attribution:edit']"
            type="text"
            size="mini"
            icon="el-icon-edit"
            @click="openAdjust(row)"
          >调整</el-button>
          <el-tooltip v-else :content="row.permanent ? '永久推荐归属不可调整' : '车主购车后才可调整'" placement="top">
            <span class="disabled-action">不可调整</span>
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="query.pageNum"
      :limit.sync="query.pageSize"
      @pagination="getList"
    />

    <el-dialog title="调整分佣业务员" :visible.sync="adjustOpen" width="520px" append-to-body @closed="resetAdjust">
      <el-form ref="adjustForm" :model="adjustForm" :rules="adjustRules" label-width="96px">
        <el-form-item label="车主">
          <span>{{ adjustOwnerName }}</span>
        </el-form-item>
        <el-form-item label="业务员" prop="salesmanUserId">
          <el-select v-model="adjustForm.salesmanUserId" filterable placeholder="请选择有效业务员" class="full-width">
            <el-option
              v-for="item in salesmanOptions"
              :key="item.salesmanUserId"
              :label="salesmanLabel(item)"
              :value="item.salesmanUserId"
            >
              <span>{{ item.realName || item.username }}</span>
              <span class="option-store">{{ item.storeName }}</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="调整原因" prop="reason">
          <el-input v-model="adjustForm.reason" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请填写人工修正依据" />
        </el-form-item>
      </el-form>
      <div class="dialog-note">保存后立即用于后续业务订单；车主再次购买汽车时，将按最新购车订单重新归属。</div>
      <div slot="footer">
        <el-button type="primary" :loading="submitting" @click="submitAdjust">保存</el-button>
        <el-button @click="adjustOpen = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { adjustOwnerSalesmanAttribution, listOwnerSalesmanAttribution, listOwnerSalesmanOptions } from '@/api/dist/ownerSalesmanAttribution'

const defaultQuery = () => ({
  pageNum: 1,
  pageSize: 10,
  ownerKeyword: undefined,
  salesmanKeyword: undefined,
  storeId: undefined,
  attributed: undefined,
  sourceType: undefined
})

export default {
  name: 'OwnerSalesmanAttribution',
  data() {
    return {
      loading: false,
      submitting: false,
      total: 0,
      records: [],
      query: defaultQuery(),
      salesmanOptions: [],
      adjustOpen: false,
      adjustOwnerName: '',
      adjustForm: { ownerUserId: undefined, salesmanUserId: undefined, reason: '' },
      adjustRules: {
        salesmanUserId: [{ required: true, message: '请选择业务员', trigger: 'change' }],
        reason: [
          { required: true, message: '请填写调整原因', trigger: 'blur' },
          { max: 500, message: '调整原因不能超过500个字符', trigger: 'blur' }
        ]
      }
    }
  },
  computed: {
    storeOptions() {
      const storeMap = new Map()
      this.salesmanOptions.forEach(item => {
        if (item.storeId && !storeMap.has(item.storeId)) {
          storeMap.set(item.storeId, { storeId: item.storeId, storeName: item.storeName || `门店 ${item.storeId}` })
        }
      })
      return Array.from(storeMap.values()).sort((a, b) => a.storeName.localeCompare(b.storeName, 'zh-CN'))
    }
  },
  created() {
    this.loadSalesmanOptions()
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listOwnerSalesmanAttribution(this.query).then(res => {
        const page = res.data || {}
        this.records = page.records || []
        this.total = Number(page.total || 0)
      }).finally(() => { this.loading = false })
    },
    loadSalesmanOptions() {
      listOwnerSalesmanOptions().then(res => { this.salesmanOptions = res.data || [] })
    },
    search() {
      this.query.pageNum = 1
      this.getList()
    },
    reset() {
      this.query = defaultQuery()
      this.getList()
    },
    openAdjust(row) {
      this.adjustOwnerName = row.ownerRealName || row.ownerUsername || `车主 ${row.ownerUserId}`
      this.adjustForm = {
        ownerUserId: row.ownerUserId,
        salesmanUserId: row.salesmanUserId || undefined,
        reason: ''
      }
      this.adjustOpen = true
      this.$nextTick(() => this.$refs.adjustForm && this.$refs.adjustForm.clearValidate())
    },
    resetAdjust() {
      this.adjustOwnerName = ''
      this.adjustForm = { ownerUserId: undefined, salesmanUserId: undefined, reason: '' }
      if (this.$refs.adjustForm) this.$refs.adjustForm.resetFields()
    },
    submitAdjust() {
      this.$refs.adjustForm.validate(valid => {
        if (!valid) return
        this.submitting = true
        adjustOwnerSalesmanAttribution(this.adjustForm).then(() => {
          this.$modal.msgSuccess('分佣业务员归属已调整')
          this.adjustOpen = false
          this.getList()
        }).finally(() => { this.submitting = false })
      })
    },
    salesmanLabel(item) {
      const name = item.realName || item.username || `业务员 ${item.salesmanUserId}`
      return `${name} · ${item.storeName || '未命名门店'}`
    },
    sourceText(sourceType) {
      return { salesman_referral: '业务员推荐', latest_car_order: '购车订单', manual_assignment: '人工修正' }[sourceType] || sourceType
    },
    sourceTag(sourceType) {
      return { salesman_referral: 'danger', latest_car_order: 'success', manual_assignment: 'warning' }[sourceType] || 'info'
    }
  }
}
</script>

<style scoped>
.attribution-page { min-width: 920px; }
.page-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 18px; border-bottom: 1px solid #e5e7eb; padding-bottom: 14px; }
.page-header h2 { margin: 0 0 6px; font-size: 22px; font-weight: 600; letter-spacing: 0; color: #1f2937; }
.page-header p { margin: 0; color: #6b7280; }
.page-count { display: flex; align-items: baseline; gap: 8px; color: #6b7280; }
.page-count strong { font-size: 24px; color: #1f2937; }
.query-form { margin-bottom: 4px; }
.identity-name { font-weight: 600; color: #303133; }
.secondary-text { margin-top: 3px; font-size: 12px; color: #909399; }
.disabled-action { color: #b8bec8; font-size: 12px; cursor: not-allowed; }
.full-width { width: 100%; }
.option-store { float: right; padding-left: 16px; color: #8492a6; }
.dialog-note { margin: 2px 0 0 96px; color: #909399; font-size: 12px; line-height: 1.6; }
@media (max-width: 1100px) {
  .attribution-page { min-width: 0; overflow-x: auto; }
  .page-header { min-width: 760px; }
}
</style>

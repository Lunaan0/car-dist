<template>
  <div class="app-container equity-page">
    <div class="hero-panel">
      <div class="hero-panel__content">
        <div class="hero-panel__eyebrow">总部统一权益台账</div>
        <h2 class="hero-panel__title">股权、期权、份额统一录入，批量发放后自动沉淀全平台权益台账</h2>
        <p class="hero-panel__desc">
          面向省代、市代、区县代、门店进行单独或批量权益发放，支持生效日期、锁定期、兑付条件、备注留痕，并可一键导出备案报表。
        </p>
      </div>
      <div class="hero-panel__stats">
        <div class="hero-stat">
          <span>台账记录</span>
          <strong>{{ summary.totalGrantCount || 0 }}</strong>
        </div>
        <div class="hero-stat">
          <span>合作主体</span>
          <strong>{{ summary.totalRecipientCount || 0 }}</strong>
        </div>
        <div class="hero-stat">
          <span>已生效</span>
          <strong>{{ summary.activeCount || 0 }}</strong>
        </div>
      </div>
    </div>

    <div class="summary-grid">
      <el-card shadow="hover" class="summary-card accent-blue">
        <div class="summary-label">累计股权额度</div>
        <div class="summary-value">{{ formatAmount(summary.totalEquityAmount) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-green">
        <div class="summary-label">累计期权额度</div>
        <div class="summary-value">{{ formatAmount(summary.totalOptionAmount) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-orange">
        <div class="summary-label">累计赠送份额</div>
        <div class="summary-value">{{ formatShare(summary.totalShareQuantity) }}</div>
      </el-card>
      <el-card shadow="hover" class="summary-card accent-purple">
        <div class="summary-label">待生效 / 锁定中</div>
        <div class="summary-value">{{ summary.pendingCount || 0 }} / {{ summary.lockedCount || 0 }}</div>
      </el-card>
    </div>

    <el-alert
      class="official-alert"
      type="info"
      :closable="false"
      show-icon
      :title="summary.officialNotice || officialNoticeFallback"
    />

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" class="filter-form">
      <el-form-item label="关键字">
        <el-input
          v-model="queryParams.keyword"
          placeholder="发放单号 / 合作主体 / 手机号 / 门店"
          clearable
          style="width: 260px"
          @keyup.enter.native="handleQuery"
        />
      </el-form-item>
      <el-form-item label="层级">
        <el-select v-model="queryParams.targetLevel" placeholder="全部层级" clearable style="width: 160px">
          <el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.grantStatus" placeholder="全部状态" clearable style="width: 160px">
          <el-option v-for="item in grantStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="批次号">
        <el-input
          v-model="queryParams.batchNo"
          placeholder="请输入批次号"
          clearable
          style="width: 220px"
          @keyup.enter.native="handleQuery"
        />
      </el-form-item>
      <el-form-item label="生效日期">
        <el-date-picker
          v-model="effectiveDateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="yyyy-MM-dd"
          style="width: 280px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb12">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:equity:add']">新增发放</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="danger" plain icon="el-icon-delete" size="mini" :disabled="multiple" @click="handleDelete()" v-hasPermi="['dist:equity:remove']">批量删除</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" v-hasPermi="['dist:equity:export']">导出台账</el-button>
      </el-col>
      <right-toolbar @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="grantList" @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="发放信息" min-width="220">
        <template slot-scope="scope">
          <div class="info-cell">
            <strong>{{ scope.row.grantNo }}</strong>
            <span>批次：{{ scope.row.batchNo || '-' }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="合作主体" min-width="180">
        <template slot-scope="scope">
          <div class="info-cell">
            <strong>{{ scope.row.targetName }}</strong>
            <span>{{ scope.row.targetUsername || '-' }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="手机号" width="140">
        <template slot-scope="scope">
          <span class="phone-cell">{{ scope.row.targetPhone || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="层级" width="110" align="center">
        <template slot-scope="scope">
          <el-tag size="small" effect="plain">{{ formatLevel(scope.row.targetLevel) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="所属区域/门店" min-width="220" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ buildRegion(scope.row) }}</div>
          <div class="sub-cell">{{ scope.row.storeName || '未绑定门店' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="权益额度" min-width="220">
        <template slot-scope="scope">
          <div class="amount-stack">
            <span>股权：{{ formatAmount(scope.row.equityAmount) }}</span>
            <span>期权：{{ formatAmount(scope.row.optionAmount) }}</span>
            <span>份额：{{ formatShare(scope.row.shareQuantity) }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="生效 / 锁定" min-width="160">
        <template slot-scope="scope">
          <div>{{ scope.row.effectiveDate || '-' }}</div>
          <div class="sub-cell">{{ scope.row.lockMonths || 0 }}个月 / {{ scope.row.unlockDate || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110" align="center">
        <template slot-scope="scope">
          <el-tag size="small" :type="grantStatusTagType(scope.row.grantStatus)">{{ formatGrantStatus(scope.row.grantStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="兑付条件 / 备注" min-width="240" show-overflow-tooltip>
        <template slot-scope="scope">
          <div>{{ scope.row.payoutCondition || '-' }}</div>
          <div class="sub-cell">{{ scope.row.supplementaryRemark || scope.row.remark || '暂无补充说明' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="发放时间" width="180" align="center">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.createTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" align="center" fixed="right">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:equity:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:equity:remove']">删除</el-button>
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

    <el-dialog :title="dialogTitle" :visible.sync="open" width="920px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rulesWithAtLeastOne" label-width="110px">
        <div class="dialog-section">
          <div class="dialog-section__head">
            <span>发放对象</span>
            <el-button
              v-if="!form.id"
              type="text"
              size="mini"
              @click="openTargetDialog"
            >选择合作主体</el-button>
          </div>
          <div class="selected-targets" v-if="selectedTargets.length">
            <div v-for="(item, index) in selectedTargets" :key="item.id" class="selected-target">
              <div>
                <strong>{{ item.realName || item.username }}</strong>
                <span>{{ formatLevel(item.level) }} / {{ item.phone || '-' }}</span>
              </div>
              <i v-if="!form.id" class="el-icon-close" @click="removeSelectedTarget(index)"></i>
            </div>
          </div>
          <el-empty v-else :image-size="70" description="请先选择需要发放的合作主体"></el-empty>
        </div>

        <el-row :gutter="18">
          <el-col :span="8">
            <el-form-item label="股权额度" prop="equityAmount">
              <el-input-number v-model="form.equityAmount" :min="0" :precision="2" :step="1000" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="期权额度" prop="optionAmount">
              <el-input-number v-model="form.optionAmount" :min="0" :precision="2" :step="1000" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="赠送份额" prop="shareQuantity">
              <el-input-number v-model="form.shareQuantity" :min="0" :precision="4" :step="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="生效日期" prop="effectiveDate">
              <el-date-picker v-model="form.effectiveDate" type="date" value-format="yyyy-MM-dd" placeholder="请选择生效日期" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="锁定期(月)" prop="lockMonths">
              <el-input-number v-model="form.lockMonths" :min="0" :precision="0" :step="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="兑付条件">
              <el-input v-model="form.payoutCondition" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="请输入股权期权兑付条件、合作条件或考核说明" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="补充说明">
              <el-input v-model="form.supplementaryRemark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="支持录入锁定补充说明、合作权益说明等" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="内部备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="用于财务归档、资本备案或特殊跟进备注" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="选择合作主体" :visible.sync="targetDialogOpen" width="1080px" append-to-body>
      <el-form :model="targetQueryParams" size="small" :inline="true" class="filter-form filter-form--compact">
        <el-form-item label="关键字">
          <el-input
            v-model="targetQueryParams.keyword"
            placeholder="姓名 / 账号 / 手机号"
            clearable
            style="width: 240px"
            @keyup.enter.native="handleTargetQuery"
          />
        </el-form-item>
        <el-form-item label="层级">
          <el-select v-model="targetQueryParams.level" placeholder="全部层级" clearable style="width: 160px">
            <el-option v-for="item in levelOptions" :key="'target-' + item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="mini" icon="el-icon-search" @click="handleTargetQuery">搜索</el-button>
          <el-button size="mini" icon="el-icon-refresh" @click="resetTargetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table
        v-loading="targetLoading"
        :data="targetList"
        @selection-change="handleTargetSelectionChange"
        @row-click="toggleTargetRow"
        ref="targetTable"
      >
        <el-table-column type="selection" width="55" align="center" />
        <el-table-column label="合作主体" min-width="190">
          <template slot-scope="scope">
            <div class="info-cell">
              <strong>{{ scope.row.realName || scope.row.username }}</strong>
              <span>{{ scope.row.username }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="手机号" width="140">
          <template slot-scope="scope">
            <span class="phone-cell">{{ scope.row.phone || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="层级" width="90" align="center">
          <template slot-scope="scope">
            <el-tag size="mini" effect="plain">{{ formatLevel(scope.row.level) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="所属区域" min-width="160" show-overflow-tooltip>
          <template slot-scope="scope">
            <span>{{ buildRegion(scope.row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="所属门店" min-width="140" prop="storeName" show-overflow-tooltip />
        <el-table-column label="上级" min-width="140" prop="parentName" show-overflow-tooltip />
        <el-table-column label="账号状态" width="90" align="center">
          <template slot-scope="scope">
            <el-tag size="mini" :type="scope.row.status ? 'danger' : 'success'">{{ scope.row.status ? '停用' : '启用' }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <pagination
        v-show="targetTotal > 0"
        :total="targetTotal"
        :page.sync="targetQueryParams.pageNum"
        :limit.sync="targetQueryParams.pageSize"
        @pagination="getTargetList"
      />

      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="confirmTargetSelection">确认选择</el-button>
        <el-button @click="targetDialogOpen = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addDistEquity,
  deleteDistEquity,
  exportDistEquity,
  getDistEquity,
  getDistEquitySummary,
  listDistEquity,
  listDistEquityTargets,
  updateDistEquity
} from '@/api/dist/equity'
// 引入通用长度校验，保持与后端实体字段语义一致
// 说明：DistEquityGrantSaveDTO 中 equityAmount/optionAmount/shareQuantity 仅 @PositiveOrZero，
//       业务规则要求"三选一必填且>0"，通过下方 computed 中的 atLeastOneValidator 实现
import { lengthRule } from '@/utils/dist-form-rules'

const buildDefaultQuery = () => ({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  targetLevel: undefined,
  grantStatus: '',
  batchNo: ''
})

const buildDefaultTargetQuery = () => ({
  pageNum: 1,
  pageSize: 8,
  keyword: '',
  level: undefined
})

const buildDefaultForm = () => ({
  id: null,
  targetUserIds: [],
  equityAmount: 0,
  optionAmount: 0,
  shareQuantity: 0,
  effectiveDate: '',
  lockMonths: 0,
  payoutCondition: '',
  supplementaryRemark: '',
  remark: ''
})

export default {
  name: 'DistEquityAdmin',
  data() {
    return {
      loading: false,
      targetLoading: false,
      total: 0,
      targetTotal: 0,
      grantList: [],
      targetList: [],
      summary: {},
      effectiveDateRange: [],
      queryParams: buildDefaultQuery(),
      targetQueryParams: buildDefaultTargetQuery(),
      form: buildDefaultForm(),
      open: false,
      targetDialogOpen: false,
      dialogTitle: '',
      ids: [],
      single: true,
      multiple: true,
      selectedTargets: [],
      targetSelectedRows: [],
      targetSelectionMap: {},
      officialNoticeFallback: '平台无偿向门店、区县代理、市级代理、省级代理赠送对应额度期权股权，赠送额度由总部后台统一录入核定；所赠股权绑定合作主体，享有公司上市后资本增值分红权益，依据企业上市估值核算股权收益，股权相关权益规则最终以平台官方公示为准；股权不可私下交易转让，权益仅限合作存续期间有效。',
      levelOptions: [
        { label: '门店', value: 2 },
        { label: '区县代', value: 3 },
        { label: '市代', value: 4 },
        { label: '省代', value: 5 }
      ],
      grantStatusOptions: [
        { label: '待生效', value: 'pending_effective' },
        { label: '锁定中', value: 'locked' },
        { label: '已生效', value: 'active' }
      ],
      // 基础 rules：effectiveDate 必填、lockMonths 必填
      // 三选一校验（equityAmount/optionAmount/shareQuantity 至少一项>0）通过 computed 注入
      rules: {
        effectiveDate: [
          { required: true, message: '请选择生效日期', trigger: 'change' }
        ],
        lockMonths: [
          { required: true, message: '请输入锁定期', trigger: 'blur' }
        ]
      }
    }
  },
  computed: {
    // 注入"三选一必填且>0"校验后的 rules
    // 触发任一额度字段 blur 时都会校验，提示信息一致
    rulesWithAtLeastOne() {
      const atLeastOneValidator = (rule, value, callback) => {
        const eq = Number(this.form.equityAmount || 0)
        const op = Number(this.form.optionAmount || 0)
        const sq = Number(this.form.shareQuantity || 0)
        if (eq <= 0 && op <= 0 && sq <= 0) {
          return callback(new Error('股权额度、期权额度、赠送份额至少填写一项且必须大于0'))
        }
        callback()
      }
      return Object.assign({}, this.rules, {
        equityAmount: [{ validator: atLeastOneValidator, trigger: 'blur' }],
        optionAmount: [{ validator: atLeastOneValidator, trigger: 'blur' }],
        shareQuantity: [{ validator: atLeastOneValidator, trigger: 'blur' }]
      })
    }
  },
  created() {
    this.getSummary()
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listDistEquity(this.buildGrantQuery()).then(response => {
        this.grantList = (response.data && response.data.records) || []
        this.total = (response.data && response.data.total) || 0
      }).finally(() => {
        this.loading = false
      })
    },
    getSummary() {
      getDistEquitySummary().then(response => {
        this.summary = response.data || {}
      })
    },
    getTargetList() {
      this.targetLoading = true
      listDistEquityTargets(this.targetQueryParams).then(response => {
        this.targetList = (response.data && response.data.records) || []
        this.targetTotal = (response.data && response.data.total) || 0
        this.$nextTick(() => {
          this.syncTargetSelection()
        })
      }).finally(() => {
        this.targetLoading = false
      })
    },
    buildGrantQuery() {
      return Object.assign({}, this.queryParams, {
        effectiveDateStart: this.effectiveDateRange && this.effectiveDateRange.length ? this.effectiveDateRange[0] : undefined,
        effectiveDateEnd: this.effectiveDateRange && this.effectiveDateRange.length ? this.effectiveDateRange[1] : undefined
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.queryParams = buildDefaultQuery()
      this.effectiveDateRange = []
      this.getList()
    },
    handleTargetQuery() {
      this.targetQueryParams.pageNum = 1
      this.getTargetList()
    },
    resetTargetQuery() {
      this.targetQueryParams = buildDefaultTargetQuery()
      this.getTargetList()
    },
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.id)
      this.single = selection.length !== 1
      this.multiple = !selection.length
    },
    handleTargetSelectionChange(selection) {
      this.targetSelectedRows = selection
      const currentPageIds = (this.targetList || []).map(item => String(item.id))
      currentPageIds.forEach(id => {
        delete this.targetSelectionMap[id]
      })
      ;(selection || []).forEach(item => {
        this.targetSelectionMap[String(item.id)] = Object.assign({}, item)
      })
    },
    toggleTargetRow(row) {
      this.$refs.targetTable.toggleRowSelection(row)
    },
    syncTargetSelection() {
      const selectedIdMap = Object.keys(this.targetSelectionMap || {}).reduce((map, key) => {
        map[key] = true
        return map
      }, {})
      ;(this.targetList || []).forEach(row => {
        this.$refs.targetTable.toggleRowSelection(row, !!selectedIdMap[String(row.id)])
      })
    },
    handleAdd() {
      this.resetFormState()
      this.dialogTitle = '新增股权期权发放'
      this.open = true
    },
    handleEdit(row) {
      this.resetFormState()
      getDistEquity(row.id).then(response => {
        const data = response.data || {}
        this.form = {
          id: data.id,
          targetUserIds: [],
          equityAmount: Number(data.equityAmount || 0),
          optionAmount: Number(data.optionAmount || 0),
          shareQuantity: Number(data.shareQuantity || 0),
          effectiveDate: data.effectiveDate,
          lockMonths: data.lockMonths || 0,
          payoutCondition: data.payoutCondition || '',
          supplementaryRemark: data.supplementaryRemark || '',
          remark: data.remark || ''
        }
        this.selectedTargets = [{
          id: data.targetUserId,
          username: data.targetUsername,
          realName: data.targetName,
          phone: data.targetPhone,
          level: data.targetLevel,
          storeName: data.storeName,
          provinceName: data.provinceName,
          cityName: data.cityName,
          districtName: data.districtName
        }]
        this.dialogTitle = '编辑股权期权发放'
        this.open = true
      })
    },
    openTargetDialog() {
      this.targetSelectionMap = this.selectedTargets.reduce((map, item) => {
        map[String(item.id)] = Object.assign({}, item)
        return map
      }, {})
      this.targetDialogOpen = true
      this.getTargetList()
    },
    confirmTargetSelection() {
      this.selectedTargets = Object.values(this.targetSelectionMap || {})
      this.form.targetUserIds = this.selectedTargets.map(item => item.id)
      this.targetDialogOpen = false
    },
    removeSelectedTarget(index) {
      const item = this.selectedTargets[index]
      if (item && item.id !== undefined) {
        delete this.targetSelectionMap[String(item.id)]
      }
      this.selectedTargets.splice(index, 1)
      this.form.targetUserIds = this.selectedTargets.map(item => item.id)
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) {
          return
        }
        const payload = Object.assign({}, this.form, {
          targetUserIds: this.form.id ? undefined : this.selectedTargets.map(item => item.id)
        })
        if (!this.form.id && !payload.targetUserIds.length) {
          this.$message.error('请先选择需要发放的合作主体')
          return
        }
        if (Number(payload.equityAmount || 0) <= 0 && Number(payload.optionAmount || 0) <= 0 && Number(payload.shareQuantity || 0) <= 0) {
          this.$message.error('股权额度、期权额度、赠送份额至少填写一项且必须大于0')
          return
        }
        const request = this.form.id ? updateDistEquity(payload) : addDistEquity(payload)
        request.then(() => {
          this.$message.success(this.form.id ? '修改成功' : '新增成功')
          this.open = false
          this.getList()
          this.getSummary()
        })
      })
    },
    handleDelete(row) {
      const ids = row ? [row.id] : this.ids
      if (!ids.length) {
        return
      }
      this.$confirm('确认删除选中的股权期权台账记录吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return deleteDistEquity(ids.join(','))
      }).then(() => {
        this.$message.success('删除成功')
        this.getList()
        this.getSummary()
      }).catch(() => {})
    },
    handleExport() {
      exportDistEquity(this.buildGrantQuery())
    },
    cancel() {
      this.open = false
      this.resetFormState()
    },
    resetFormState() {
      this.form = buildDefaultForm()
      this.selectedTargets = []
      this.targetSelectedRows = []
      this.targetSelectionMap = {}
      if (this.$refs.formRef) {
        this.$refs.formRef.resetFields()
      }
    },
    formatLevel(level) {
      const item = this.levelOptions.find(option => option.value === Number(level))
      return item ? item.label : '-'
    },
    formatGrantStatus(status) {
      const item = this.grantStatusOptions.find(option => option.value === status)
      return item ? item.label : '-'
    },
    grantStatusTagType(status) {
      if (status === 'active') {
        return 'success'
      }
      if (status === 'locked') {
        return 'warning'
      }
      return 'info'
    },
    buildRegion(row) {
      return [row.provinceName, row.cityName, row.districtName].filter(Boolean).join('/') || '-'
    },
    formatAmount(value) {
      const amount = Number(value || 0)
      return amount.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    formatShare(value) {
      const amount = Number(value || 0)
      return amount.toLocaleString('zh-CN', { minimumFractionDigits: 4, maximumFractionDigits: 4 })
    }
  }
}
</script>

<style lang="scss" scoped>
.equity-page {
  .hero-panel {
    display: flex;
    justify-content: space-between;
    gap: 24px;
    padding: 24px 28px;
    margin-bottom: 18px;
    border-radius: 20px;
    background: linear-gradient(135deg, #173b7a 0%, #2458b8 45%, #68a2ff 100%);
    color: #fff;

    &__content {
      max-width: 760px;
    }

    &__eyebrow {
      margin-bottom: 10px;
      font-size: 13px;
      letter-spacing: 1px;
      color: rgba(255, 255, 255, 0.78);
    }

    &__title {
      margin: 0;
      font-size: 28px;
      line-height: 1.4;
      font-weight: 600;
    }

    &__desc {
      margin: 12px 0 0;
      font-size: 14px;
      line-height: 1.8;
      color: rgba(255, 255, 255, 0.88);
    }

    &__stats {
      display: grid;
      grid-template-columns: repeat(3, minmax(110px, 1fr));
      gap: 14px;
      min-width: 360px;
    }
  }

  .hero-stat {
    padding: 18px 16px;
    border-radius: 16px;
    background: rgba(255, 255, 255, 0.14);
    backdrop-filter: blur(8px);

    span {
      display: block;
      font-size: 13px;
      color: rgba(255, 255, 255, 0.8);
    }

    strong {
      display: block;
      margin-top: 8px;
      font-size: 30px;
      line-height: 1;
      font-weight: 700;
    }
  }

  .summary-grid {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 16px;
    margin-bottom: 18px;
  }

  .summary-card {
    border-radius: 18px;

    .summary-label {
      font-size: 13px;
      color: #6b7280;
    }

    .summary-value {
      margin-top: 10px;
      font-size: 28px;
      line-height: 1.2;
      font-weight: 700;
      color: #111827;
    }

    &.accent-blue {
      box-shadow: inset 0 0 0 1px rgba(47, 109, 246, 0.08);
    }

    &.accent-green {
      box-shadow: inset 0 0 0 1px rgba(75, 191, 138, 0.08);
    }

    &.accent-orange {
      box-shadow: inset 0 0 0 1px rgba(255, 182, 72, 0.12);
    }

    &.accent-purple {
      box-shadow: inset 0 0 0 1px rgba(100, 92, 255, 0.12);
    }
  }

  .official-alert {
    margin-bottom: 18px;
    ::v-deep .el-alert__title {
      white-space: normal;
      line-height: 1.8;
    }
  }

  .filter-form {
    padding: 18px 20px 4px;
    margin-bottom: 16px;
    border-radius: 16px;
    background: #fff;

    &--compact {
      padding: 0 0 4px;
      margin-bottom: 12px;
      border-radius: 0;
      background: transparent;
    }
  }

  .info-cell {
    display: flex;
    flex-direction: column;
    gap: 4px;

    strong {
      color: #111827;
      font-weight: 600;
    }

    span {
      color: #6b7280;
      font-size: 12px;
    }
  }

  .phone-cell {
    display: inline-block;
    white-space: nowrap;
    color: #4b5563;
    font-variant-numeric: tabular-nums;
  }

  .sub-cell {
    margin-top: 4px;
    font-size: 12px;
    color: #8b95a7;
  }

  .amount-stack {
    display: flex;
    flex-direction: column;
    gap: 6px;
    color: #374151;
  }

  .dialog-section {
    margin-bottom: 18px;
    padding: 16px 18px;
    border-radius: 14px;
    background: #f7f9fc;

    &__head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 12px;
      font-size: 15px;
      font-weight: 600;
      color: #1f2937;
    }
  }

  .selected-targets {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }

  .selected-target {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 14px 16px;
    border: 1px solid #d9e3f0;
    border-radius: 12px;
    background: #fff;

    strong {
      display: block;
      margin-bottom: 4px;
      color: #111827;
    }

    span {
      font-size: 12px;
      color: #6b7280;
    }

    i {
      cursor: pointer;
      color: #9ca3af;
      transition: color 0.2s;

      &:hover {
        color: #ef4444;
      }
    }
  }

  @media (max-width: 1200px) {
    .hero-panel {
      flex-direction: column;

      &__stats {
        min-width: 0;
      }
    }

    .summary-grid {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .selected-targets {
      grid-template-columns: 1fr;
    }
  }
}
</style>

<template>
  <div class="app-container business-notification-page">
    <el-form :inline="true" :model="queryParams" size="small" class="filter-form">
      <el-form-item label="场景">
        <el-select v-model="queryParams.sceneCode" clearable placeholder="全部" class="filter-select">
          <el-option v-for="item in sceneOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="业务类型">
        <el-select v-model="queryParams.businessType" clearable placeholder="全部" class="filter-select">
          <el-option v-for="item in businessTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="部门">
        <el-select v-model="queryParams.deptId" clearable filterable :loading="filterOptionsLoading" placeholder="全部" class="filter-select">
          <el-option label="未归属部门" :value="unassignedDeptValue" />
          <el-option v-for="item in departmentOptions" :key="item.deptId" :label="item.deptName" :value="item.deptId" />
        </el-select>
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="queryParams.roleKey" clearable filterable :loading="filterOptionsLoading" placeholder="全部" class="filter-select">
          <el-option v-for="item in roleOptions" :key="item.roleKey" :label="item.roleName" :value="item.roleKey" />
        </el-select>
      </el-form-item>
      <el-form-item label="优先级">
        <el-select v-model="queryParams.priority" clearable placeholder="全部" class="filter-select">
          <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="阅读状态">
        <el-select v-model="queryParams.readStatus" clearable placeholder="全部" class="filter-select">
          <el-option v-for="item in readStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="处理状态">
        <el-select v-model="queryParams.processStatus" clearable placeholder="全部" class="filter-select">
          <el-option v-for="item in processStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-checkbox v-model="queryParams.overdue">仅看超时</el-checkbox>
        <el-checkbox v-model="queryParams.requiresAction">仅看待办</el-checkbox>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button>
        <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="summary-row">
      <el-tag type="danger">未读 {{ summary.unreadCount }}</el-tag>
      <el-tag type="warning">待处理 {{ summary.pendingCount }}</el-tag>
      <el-tag type="danger">已超时 {{ summary.overdueCount }}</el-tag>
      <el-button
        type="text"
        icon="el-icon-circle-check"
        :disabled="summary.unreadCount === 0"
        :loading="markAllReadLoading"
        @click="markAllRead"
      >全部标记已读</el-button>
    </div>

    <el-table v-loading="loading" :data="list">
      <el-table-column label="时间" prop="createTime" width="170" />
      <el-table-column label="部门" width="130">
        <template slot-scope="scope">{{ scope.row.deptName || '未归属部门' }}</template>
      </el-table-column>
      <el-table-column label="岗位" width="150">
        <template slot-scope="scope">{{ roleLabel(scope.row.roleKey) }}</template>
      </el-table-column>
      <el-table-column label="业务" width="130">
        <template slot-scope="scope">{{ businessTypeLabel(scope.row.businessType) }}</template>
      </el-table-column>
      <el-table-column label="优先级" width="90">
        <template slot-scope="scope">{{ priorityLabel(scope.row.priority) }}</template>
      </el-table-column>
      <el-table-column label="标题" prop="displayNoticeTitle" min-width="180" show-overflow-tooltip />
      <el-table-column label="内容" prop="displayNoticeContent" min-width="260" show-overflow-tooltip />
      <el-table-column label="状态" width="190">
        <template slot-scope="scope">
          <el-tag v-if="scope.row.overdue" type="danger" size="mini">已超时</el-tag>
          <el-tag v-if="scope.row.readStatus === 'unread'" type="warning" size="mini">未读</el-tag>
          <el-tag v-else type="info" size="mini">已读</el-tag>
          <el-tag v-if="scope.row.processStatus === 'pending'" type="warning" size="mini">待处理</el-tag>
          <el-tag v-else-if="scope.row.processStatus === 'processing'" type="primary" size="mini">处理中</el-tag>
          <el-tag v-else type="success" size="mini">{{ processStatusLabel(scope.row.processStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="330" fixed="right">
        <template slot-scope="scope">
          <el-button type="text" size="mini" @click="viewDetail(scope.row)">查看</el-button>
          <el-button type="text" size="mini" :disabled="scope.row.readStatus === 'read'" @click="read(scope.row)">标记已读</el-button>
          <el-button v-if="scope.row.processStatus === 'pending'" type="text" size="mini" @click="process(scope.row, 'processing')">开始处理</el-button>
          <el-button v-if="scope.row.processStatus === 'processing'" type="text" size="mini" @click="process(scope.row, 'completed')">已完成</el-button>
          <el-button v-if="scope.row.processStatus === 'pending' || scope.row.processStatus === 'processing'" type="text" size="mini" @click="process(scope.row, 'closed')">关闭</el-button>
          <el-button v-if="canAssign(scope.row)" v-hasPermi="['system:businessNotice:assign']" type="text" size="mini" @click="openAssign(scope.row)">转派</el-button>
        </template>
      </el-table-column>
      <template slot="empty">
        <div class="notification-empty">
          <span>当前筛选条件下暂无通知</span>
          <el-button type="text" icon="el-icon-refresh" @click="resetQuery">清空筛选</el-button>
        </div>
      </template>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog
      :title="detailDialogTitle"
      :visible.sync="detailDialogVisible"
      width="560px"
      top="10vh"
      custom-class="business-notification-detail"
      @closed="resetDetailDialog"
    >
      <div v-loading="detailLoading" class="business-notification-detail-content">
        <div class="business-notification-detail-message">
          {{ detailData && detailData.displayNoticeContent ? detailData.displayNoticeContent : '暂无通知内容' }}
        </div>
        <el-collapse
          v-if="technicalDetailItems.length > 0"
          v-model="detailTechnicalPanels"
          class="business-notification-technical"
        >
          <el-collapse-item title="技术详情" name="technical">
            <dl class="business-notification-technical-list">
              <div v-for="item in technicalDetailItems" :key="item.label" class="business-notification-technical-row">
                <dt>{{ item.label }}</dt>
                <dd>{{ item.value }}</dd>
              </div>
            </dl>
          </el-collapse-item>
        </el-collapse>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible = false">关闭</el-button>
        <el-button v-if="detailLocation" type="primary" icon="el-icon-position" @click="navigateFromDetail">
          进入业务详情
        </el-button>
      </span>
    </el-dialog>

    <el-dialog title="转派业务待办" :visible.sync="assignDialogVisible" width="460px">
      <el-form :model="assignForm" label-width="90px">
        <el-form-item label="转派给" required>
          <el-select v-model="assignForm.assigneeUserId" filterable placeholder="请选择同岗位用户" style="width: 100%">
            <el-option v-for="item in assignees" :key="item.userId" :label="item.userName" :value="item.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="assignForm.remark" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="assignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="assigning" @click="submitAssign">确认转派</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import {
  listBusinessNotifications,
  getBusinessNotificationFilterOptions,
  markBusinessNotificationRead,
  markBusinessNotificationsReadAll,
  processBusinessNotification,
  getBusinessNotificationDetail,
  listBusinessNotificationAssignees,
  assignBusinessNotification
} from '@/api/system/businessNotification'
import {
  navigateToAuthorizedRoute,
  resolveBusinessNotificationNavigation
} from '@/utils/businessNotificationNavigation'
import {
  BUSINESS_NOTIFICATION_SCENE_OPTIONS,
  BUSINESS_NOTIFICATION_TYPE_OPTIONS,
  BUSINESS_NOTIFICATION_PRIORITY_OPTIONS,
  BUSINESS_NOTIFICATION_READ_STATUS_OPTIONS,
  BUSINESS_NOTIFICATION_PROCESS_STATUS_OPTIONS,
  buildBusinessNotificationTechnicalDetails,
  toBusinessNotificationDisplayRow,
  resolveBusinessNotificationLabel,
  resolveBusinessNotificationTypeLabel
} from '@/utils/businessNotificationDisplay'

const UNASSIGNED_DEPT_VALUE = '__unassigned__'

function defaultQueryParams() {
  return {
    pageNum: 1,
    pageSize: 20,
    sceneCode: '',
    businessType: '',
    deptId: null,
    roleKey: '',
    storeId: null,
    priority: '',
    requiresAction: null,
    readStatus: '',
    processStatus: '',
    overdue: false
  }
}

export default {
  name: 'BusinessNotificationCenter',
  data() {
    return {
      loading: false,
      filterOptionsLoading: false,
      markAllReadLoading: false,
      list: [],
      total: 0,
      summary: { unreadCount: 0, pendingCount: 0, overdueCount: 0 },
      detailDialogVisible: false,
      detailLoading: false,
      detailData: null,
      detailLocation: null,
      detailTechnicalPanels: [],
      assignDialogVisible: false,
      assigning: false,
      assignees: [],
      sceneOptions: BUSINESS_NOTIFICATION_SCENE_OPTIONS,
      businessTypeOptions: BUSINESS_NOTIFICATION_TYPE_OPTIONS,
      priorityOptions: BUSINESS_NOTIFICATION_PRIORITY_OPTIONS,
      readStatusOptions: BUSINESS_NOTIFICATION_READ_STATUS_OPTIONS,
      processStatusOptions: BUSINESS_NOTIFICATION_PROCESS_STATUS_OPTIONS,
      roleOptions: [],
      departmentOptions: [],
      unassignedDeptValue: UNASSIGNED_DEPT_VALUE,
      assignForm: { recipientId: null, assigneeUserId: null, remark: '' },
      queryParams: defaultQueryParams()
    }
  },
  computed: {
    detailDialogTitle() {
      return this.detailData && this.detailData.displayNoticeTitle
        ? this.detailData.displayNoticeTitle
        : '业务通知'
    },
    technicalDetailItems() {
      return buildBusinessNotificationTechnicalDetails(this.detailData)
    }
  },
  created() {
    this.loadFilterOptions()
    this.getList()
  },
  methods: {
    loadFilterOptions() {
      this.filterOptionsLoading = true
      getBusinessNotificationFilterOptions().then(response => {
        const data = response.data || {}
        this.roleOptions = data.roles || []
        this.departmentOptions = data.departments || []
      }).finally(() => { this.filterOptionsLoading = false })
    },
    buildQueryParams() {
      const query = { ...this.queryParams }
      // 未归属部门使用独立布尔参数，不能把展示层哨兵值发送给后端 Long 字段。
      if (query.deptId === UNASSIGNED_DEPT_VALUE) {
        query.deptId = null
        query.unassignedDept = true
      } else {
        query.unassignedDept = false
      }
      // “仅看待办”未勾选表示不限制，不能发送 false 后错误地只查询非待办通知。
      query.requiresAction = query.requiresAction ? true : null
      return query
    },
    getList() {
      this.loading = true
      listBusinessNotifications(this.buildQueryParams()).then(response => {
        const data = response.data || {}
        this.list = (data.records || []).map(toBusinessNotificationDisplayRow)
        this.total = Number(data.total) || 0
        this.summary.unreadCount = Number(data.unreadCount) || 0
        this.summary.pendingCount = Number(data.pendingCount) || 0
        this.summary.overdueCount = Number(data.overdueCount) || 0
      }).finally(() => { this.loading = false })
    },
    handleQuery() { this.queryParams.pageNum = 1; this.getList() },
    resetQuery() {
      this.queryParams = defaultQueryParams()
      this.getList()
    },
    roleLabel(roleKey) {
      const matched = this.roleOptions.find(item => item.roleKey === roleKey)
      return matched ? matched.roleName : resolveBusinessNotificationLabel([], roleKey)
    },
    businessTypeLabel(businessType) {
      return resolveBusinessNotificationTypeLabel(businessType)
    },
    priorityLabel(priority) {
      return resolveBusinessNotificationLabel(this.priorityOptions, priority)
    },
    processStatusLabel(processStatus) {
      return resolveBusinessNotificationLabel(this.processStatusOptions, processStatus)
    },
    read(row) {
      markBusinessNotificationRead(row.recipientId).then(() => this.getList())
    },
    viewDetail(row) {
      this.detailData = toBusinessNotificationDisplayRow(row)
      this.detailLocation = null
      this.detailTechnicalPanels = []
      this.detailDialogVisible = true
      this.detailLoading = true
      getBusinessNotificationDetail(row.recipientId).then(response => {
        const data = response.data || {}
        const location = resolveBusinessNotificationNavigation(this.$store.state.permission.routes, data.navigationTarget)
        this.detailData = toBusinessNotificationDisplayRow(data)
        this.detailLocation = location
        if (data.navigationTarget && !location) {
          this.$modal.msgWarning('当前岗位暂无该业务页面权限，请联系管理员配置')
        } else if (!data.navigationTarget && data.requiresAction) {
          this.$modal.msgWarning('关联业务已不存在或暂不可查看')
        }
      }).catch(() => {
        this.detailDialogVisible = false
      }).finally(() => {
        this.detailLoading = false
        this.getList()
      })
    },
    resetDetailDialog() {
      this.detailData = null
      this.detailLocation = null
      this.detailTechnicalPanels = []
      this.detailLoading = false
    },
    navigateFromDetail() {
      if (!this.detailLocation) return
      if (!navigateToAuthorizedRoute(this.$router, this.$store.state.permission.routes, this.detailLocation)) {
        this.$modal.msgWarning('当前岗位暂无该业务页面权限，请联系管理员配置')
        return
      }
      this.detailDialogVisible = false
    },
    markAllRead() {
      if (this.summary.unreadCount === 0 || this.markAllReadLoading) return
      this.$modal.confirm('将当前账号的全部未读通知标记为已读，是否继续？').then(() => {
        this.markAllReadLoading = true
        return markBusinessNotificationsReadAll().then(response => {
          const affectedCount = Number(response.data && response.data.affectedCount) || 0
          if (affectedCount > 0) {
            this.$modal.msgSuccess(`已标记 ${affectedCount} 条通知为已读`)
          } else {
            this.$modal.msgInfo('当前没有未读通知')
          }
          this.getList()
        }).finally(() => { this.markAllReadLoading = false })
      }).catch(() => {})
    },
    process(row, status) {
      processBusinessNotification(row.recipientId, status).then(() => {
        this.$modal.msgSuccess('\u5904\u7406\u72B6\u6001\u5DF2\u66F4\u65B0')
        // “开始处理”同时承担进入业务页面的入口职责；完成和关闭只更新待办状态，避免操作后意外离开列表。
        if (status === 'processing') {
          this.navigateToBusiness(row.recipientId)
        }
        this.getList()
      })
    },
    navigateToBusiness(recipientId) {
      getBusinessNotificationDetail(recipientId).then(response => {
        const data = response.data || {}
        const location = resolveBusinessNotificationNavigation(this.$store.state.permission.routes, data.navigationTarget)
        if (location && navigateToAuthorizedRoute(this.$router, this.$store.state.permission.routes, location)) return
        const message = data.navigationTarget
          ? '当前岗位暂无该业务页面权限，请联系管理员配置'
          : '关联业务已不存在或暂不可查看'
        this.$modal.msgWarning(message)
      })
    },
    canAssign(row) {
      return (row.processStatus === 'pending' || row.processStatus === 'processing')
        && String(row.roleKey || '').endsWith('_manager')
    },
    openAssign(row) {
      this.assignForm = { recipientId: row.recipientId, assigneeUserId: null, remark: '' }
      this.assignees = []
      this.assignDialogVisible = true
      listBusinessNotificationAssignees(row.recipientId).then(response => {
        this.assignees = response.data || []
      })
    },
    submitAssign() {
      if (!this.assignForm.assigneeUserId) {
        this.$modal.msgWarning('\u8BF7\u9009\u62E9\u8F6C\u6D3E\u76EE\u6807')
        return
      }
      this.assigning = true
      assignBusinessNotification(this.assignForm.recipientId, {
        assigneeUserId: this.assignForm.assigneeUserId,
        remark: this.assignForm.remark
      }).then(() => {
        this.$modal.msgSuccess('\u5F85\u529E\u5DF2\u8F6C\u6D3E')
        this.assignDialogVisible = false
        this.getList()
      }).finally(() => { this.assigning = false })
    }
  }
}
</script>

<style scoped>
.business-notification-page { min-height: calc(100vh - 84px); background: #f7f9fb; }
.filter-form { padding: 16px; background: #fff; border-bottom: 1px solid #ebeef5; }
.filter-select { width: 190px; }
.summary-row { display: flex; align-items: center; gap: 12px; padding: 14px 0; }
.notification-empty { display: flex; align-items: center; justify-content: center; gap: 8px; }
.business-notification-detail-content { min-height: 96px; }
.business-notification-detail-message {
  color: #303133;
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.business-notification-technical { margin-top: 20px; }
.business-notification-technical-list { margin: 0; }
.business-notification-technical-row {
  display: grid;
  grid-template-columns: 104px minmax(0, 1fr);
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px solid #ebeef5;
}
.business-notification-technical-row:last-child { border-bottom: 0; }
.business-notification-technical-row dt { color: #606266; font-weight: 500; }
.business-notification-technical-row dd {
  min-width: 0;
  margin: 0;
  color: #303133;
  font-family: Consolas, Monaco, monospace;
  overflow-wrap: anywhere;
}
@media (max-width: 640px) {
  .business-notification-page >>> .business-notification-detail {
    width: calc(100% - 24px) !important;
    margin-top: 6vh !important;
  }
  .business-notification-technical-row { grid-template-columns: 1fr; gap: 4px; }
}
</style>

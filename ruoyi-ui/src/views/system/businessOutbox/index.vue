<template>
  <div class="app-container">
    <div class="toolbar">
      <el-button type="primary" icon="el-icon-refresh" size="small" @click="getList">刷新</el-button>
    </div>

    <el-tabs v-model="activeTab" @tab-click="getList">
      <el-tab-pane label="发布死信" name="outbox" />
      <el-tab-pane label="消费者死信" name="consume" />
      <el-tab-pane label="坏消息" name="malformed" />
    </el-tabs>
    <el-table v-loading="loading" :data="list">
      <el-table-column v-if="activeTab !== 'malformed'" label="事件编号" prop="eventId" min-width="240" show-overflow-tooltip>
        <template slot-scope="scope">
          <el-button type="text" size="mini" @click="showConsumerStatuses(scope.row.eventId)">{{ scope.row.eventId }}</el-button>
        </template>
      </el-table-column>
      <el-table-column v-if="activeTab === 'malformed'" label="诊断编号" prop="diagnosticId" min-width="240" show-overflow-tooltip />
      <el-table-column v-if="activeTab === 'consume'" label="消费者" prop="consumerName" min-width="160" />
      <el-table-column v-if="activeTab === 'consume'" label="消费状态" prop="consumeStatus" min-width="110" />
      <el-table-column label="聚合" min-width="180">
        <template slot-scope="scope">{{ scope.row.aggregateType || '-' }} / {{ scope.row.aggregateId || '-' }}</template>
      </el-table-column>
      <el-table-column v-if="activeTab !== 'malformed'" label="事件类型" prop="eventType" min-width="190" show-overflow-tooltip />
      <el-table-column v-if="activeTab === 'consume'" label="路由 / 队列" min-width="250" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.routingKey || '-' }} / {{ scope.row.queueName || '-' }}</template>
      </el-table-column>
      <el-table-column v-if="activeTab === 'malformed'" label="路由 / 队列" min-width="220" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.routingKey }} / {{ scope.row.queueName }}</template>
      </el-table-column>
      <el-table-column label="重试次数" prop="retryCount" width="100" align="center" />
      <el-table-column v-if="activeTab === 'consume'" label="人工重试" min-width="150" show-overflow-tooltip>
        <template slot-scope="scope">{{ formatRetryRequest(scope.row) }}</template>
      </el-table-column>
      <el-table-column label="最后错误" :prop="activeTab === 'malformed' ? 'errorMessage' : 'lastError'" min-width="260" show-overflow-tooltip />
      <el-table-column label="时间" :prop="activeTab === 'malformed' ? 'lastFailedTime' : activeTab === 'consume' ? 'deadLetterTime' : 'createTime'" width="170" />
      <el-table-column v-if="activeTab !== 'malformed'" label="操作" width="150" fixed="right">
        <template slot-scope="scope">
          <el-button v-if="activeTab === 'outbox'" v-hasPermi="['system:businessOutbox:retry']" type="text" size="mini" @click="retry(scope.row)">重试</el-button>
          <template v-else>
            <el-button v-hasPermi="['system:businessOutbox:consumeRetry']" type="text" size="mini" @click="retryConsume(scope.row)">重试</el-button>
            <el-button v-if="scope.row.aggregateType && scope.row.aggregateId" v-hasPermi="['system:businessOutbox:consumeRetry']" type="text" size="mini" @click="retryAggregate(scope.row)">聚合重试</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>

    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />

    <el-dialog title="事件消费者状态" :visible.sync="statusDialogVisible" width="900px" append-to-body>
      <el-table v-loading="statusLoading" :data="eventConsumerList">
        <el-table-column label="消费者" prop="consumerName" min-width="150" />
        <el-table-column label="消费状态" prop="consumeStatus" min-width="110" />
        <el-table-column label="路由 / 队列" min-width="260" show-overflow-tooltip>
          <template slot-scope="scope">{{ scope.row.routingKey || '-' }} / {{ scope.row.queueName || '-' }}</template>
        </el-table-column>
        <el-table-column label="重试次数" prop="retryCount" width="95" align="center" />
        <el-table-column label="人工重试" min-width="150" show-overflow-tooltip>
          <template slot-scope="scope">{{ formatRetryRequest(scope.row) }}</template>
        </el-table-column>
        <el-table-column label="最后错误" prop="lastError" min-width="220" show-overflow-tooltip />
        <el-table-column label="更新时间" prop="updatedTime" width="170" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script>
import { listBusinessOutboxDeadLetters, retryBusinessOutboxDeadLetter, listBusinessConsumeDeadLetters, retryBusinessConsumeDeadLetter, getBusinessEventConsumerStatuses, retryBusinessAggregateConsumerDeadLetters, listBusinessMalformedMessages } from '@/api/system/businessOutbox'

export default {
  name: 'BusinessOutboxDeadLetter',
  data() {
    return {
      loading: false,
      activeTab: 'outbox',
      list: [],
      total: 0,
      queryParams: { pageNum: 1, pageSize: 20 },
      statusDialogVisible: false,
      statusLoading: false,
      eventConsumerList: []
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      const request = this.activeTab === 'outbox'
        ? listBusinessOutboxDeadLetters(this.queryParams)
        : this.activeTab === 'consume'
          ? listBusinessConsumeDeadLetters(this.queryParams)
          : listBusinessMalformedMessages(this.queryParams)
      request.then(response => {
        const data = response.data || {}
        this.list = data.records || []
        this.total = Number(data.total) || 0
      }).finally(() => {
        this.loading = false
      })
    },
    retry(row) {
      this.$modal.confirm('确认已核对业务事实，并将该死信事件重新放入投递队列？').then(() => {
        return retryBusinessOutboxDeadLetter(row.id)
      }).then(() => {
        this.$modal.msgSuccess('已重新加入投递队列')
        this.getList()
      }).catch(() => {})
    },
    retryConsume(row) {
      this.$modal.confirm('确认已核对业务事实，并创建该消费者的可靠重试请求？').then(() => {
        return retryBusinessConsumeDeadLetter(row.id)
      }).then(() => {
        this.$modal.msgSuccess('已创建可靠重试请求')
        this.getList()
      }).catch(() => {})
    },
    retryAggregate(row) {
      this.$modal.confirm('确认已核对该聚合的业务事实，并按原始事件顺序创建全部消费者死信的可靠重试请求？').then(() => {
        return retryBusinessAggregateConsumerDeadLetters(row.aggregateType, row.aggregateId)
      }).then(() => {
        this.$modal.msgSuccess('已按聚合顺序创建可靠重试请求')
        this.getList()
      }).catch(() => {})
    },
    showConsumerStatuses(eventId) {
      this.statusDialogVisible = true
      this.statusLoading = true
      getBusinessEventConsumerStatuses(eventId, { pageNum: 1, pageSize: 100 }).then(response => {
        const data = response.data || {}
        this.eventConsumerList = data.records || []
      }).finally(() => {
        this.statusLoading = false
      })
    },
    formatRetryRequest(row) {
      if (!row.retryRequestStatus) return '-'
      const requestedBy = row.retryRequestedBy ? ` / ${row.retryRequestedBy}` : ''
      const requestedTime = row.retryRequestedTime ? ` / ${row.retryRequestedTime}` : ''
      const publishedTime = row.retryPublishedTime ? ` / 已投递 ${row.retryPublishedTime}` : ''
      return `${row.retryRequestStatus}${requestedBy}${requestedTime}${publishedTime}`
    }
  }
}
</script>

<style scoped>
.toolbar { margin-bottom: 12px; }
</style>

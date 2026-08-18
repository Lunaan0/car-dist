<template>
  <div class="app-container">
    <div class="toolbar">
      <el-button type="primary" icon="el-icon-refresh" size="small" @click="getList">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="list">
      <el-table-column label="事件编号" prop="eventId" min-width="240" show-overflow-tooltip />
      <el-table-column label="聚合" min-width="180">
        <template slot-scope="scope">{{ scope.row.aggregateType }} / {{ scope.row.aggregateId }}</template>
      </el-table-column>
      <el-table-column label="事件类型" prop="eventType" min-width="190" show-overflow-tooltip />
      <el-table-column label="重试次数" prop="retryCount" width="100" align="center" />
      <el-table-column label="最后错误" prop="lastError" min-width="260" show-overflow-tooltip />
      <el-table-column label="创建时间" prop="createTime" width="170" />
      <el-table-column label="操作" width="100" fixed="right">
        <template slot-scope="scope">
          <el-button v-hasPermi="['system:businessOutbox:retry']" type="text" size="mini" @click="retry(scope.row)">重试</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
  </div>
</template>

<script>
import { listBusinessOutboxDeadLetters, retryBusinessOutboxDeadLetter } from '@/api/system/businessOutbox'

export default {
  name: 'BusinessOutboxDeadLetter',
  data() {
    return {
      loading: false,
      list: [],
      total: 0,
      queryParams: { pageNum: 1, pageSize: 20 }
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listBusinessOutboxDeadLetters(this.queryParams).then(response => {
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
    }
  }
}
</script>

<style scoped>
.toolbar { margin-bottom: 12px; }
</style>

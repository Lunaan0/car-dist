<template>
  <div class="app-container gift-admin">
    <div class="page-head">
      <div>
        <div class="page-title">汽车配套礼品</div>
        <div class="page-subtitle">登记购车订单随车赠送内容，并维护可选礼品资料。礼品不参与库存和订单金额。</div>
      </div>
    </div>

    <el-tabs v-model="activeTab" @tab-click="handleTabChange">
      <el-tab-pane label="订单礼品记录" name="records">
        <el-form ref="recordQueryForm" :model="recordQuery" size="small" :inline="true" label-width="76px" class="filter-form">
          <el-form-item label="订单编号">
            <el-input v-model="recordQuery.orderNo" placeholder="请输入订单编号" clearable @keyup.enter.native="queryRecords" />
          </el-form-item>
          <el-form-item label="客户">
            <el-input v-model="recordQuery.customerKeyword" placeholder="姓名或手机号" clearable @keyup.enter.native="queryRecords" />
          </el-form-item>
          <el-form-item label="礼品名称">
            <el-input v-model="recordQuery.giftName" placeholder="请输入礼品名称" clearable @keyup.enter.native="queryRecords" />
          </el-form-item>
          <el-form-item label="发放状态">
            <el-select v-model="recordQuery.issueStatus" placeholder="全部" clearable style="width: 130px">
              <el-option label="待发放" value="pending" />
              <el-option label="已发放" value="issued" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" @click="queryRecords">搜索</el-button>
            <el-button icon="el-icon-refresh" @click="resetRecordQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <el-row :gutter="10" class="mb8">
          <el-col :span="1.5"><el-button type="primary" plain icon="el-icon-plus" size="mini" @click="openRecordAdd" v-hasPermi="['dist:car-gift:add']">增加礼品发放记录</el-button></el-col>
          <el-col :span="1.5"><el-button type="success" plain icon="el-icon-finished" size="mini" :disabled="!batchIssueEnabled" @click="openBatchIssue" v-hasPermi="['dist:car-gift:issue']">批量发放</el-button></el-col>
        </el-row>

        <el-alert v-if="lockedOrderNo" :title="`当前仅显示订单 ${lockedOrderNo} 的配套礼品`" type="info" close-text="查看全部订单礼品" @close="clearOrderContext" show-icon class="route-alert" />
        <el-table v-loading="recordLoading" :data="recordList" border @selection-change="handleRecordSelection">
          <el-table-column type="selection" width="48" :selectable="recordSelectable" />
          <el-table-column label="订单编号" prop="orderNo" min-width="175" show-overflow-tooltip />
          <el-table-column label="客户" min-width="150">
            <template slot-scope="scope">
              <div>{{ scope.row.customerName || '-' }}</div>
              <div class="secondary-text">{{ scope.row.customerPhone || '-' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="礼品" min-width="210">
            <template slot-scope="scope">
              <div class="gift-cell">
                <el-image v-if="scope.row.giftImage" :src="scope.row.giftImage" fit="cover" class="gift-thumb" :preview-src-list="[scope.row.giftImage]" />
                <div v-else class="gift-thumb gift-thumb-empty"><i class="el-icon-present" /></div>
                <div class="gift-copy"><strong>{{ scope.row.giftName }}</strong><span>{{ scope.row.specification || '无规格说明' }}</span></div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="95" align="center"><template slot-scope="scope">{{ scope.row.quantity }} {{ scope.row.unit }}</template></el-table-column>
          <el-table-column label="参考价" width="110" align="right"><template slot-scope="scope">{{ centsToYuan(scope.row.referencePriceCents) }}</template></el-table-column>
          <el-table-column label="状态" width="95" align="center"><template slot-scope="scope"><el-tag size="small" :type="scope.row.issueStatus === 'issued' ? 'success' : 'warning'">{{ scope.row.issueStatus === 'issued' ? '已发放' : '待发放' }}</el-tag></template></el-table-column>
          <el-table-column label="发放信息" min-width="155"><template slot-scope="scope"><div>{{ parseTime(scope.row.issuedTime) || '-' }}</div><div class="secondary-text">{{ scope.row.issuedByName || '-' }}</div></template></el-table-column>
          <el-table-column label="创建时间" width="160"><template slot-scope="scope">{{ parseTime(scope.row.createTime) }}</template></el-table-column>
          <el-table-column label="操作" width="190" fixed="right" align="center">
            <template slot-scope="scope">
              <template v-if="scope.row.issueStatus === 'pending' && scope.row.orderStatus !== 'canceled'">
                <el-button type="text" size="mini" icon="el-icon-edit" @click="openRecordEdit(scope.row)" v-hasPermi="['dist:car-gift:edit']">编辑</el-button>
                <el-button type="text" size="mini" icon="el-icon-check" @click="openSingleIssue(scope.row)" v-hasPermi="['dist:car-gift:issue']">发放</el-button>
                <el-button type="text" size="mini" icon="el-icon-delete" class="danger-text" @click="removeRecord(scope.row)" v-hasPermi="['dist:car-gift:remove']">删除</el-button>
              </template>
              <span v-else class="secondary-text">只读</span>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="recordTotal > 0" :total="recordTotal" :page.sync="recordQuery.pageNum" :limit.sync="recordQuery.pageSize" @pagination="loadRecords" />
      </el-tab-pane>

      <el-tab-pane label="礼品库" name="catalog">
        <el-form ref="catalogQueryForm" :model="catalogQuery" size="small" :inline="true" label-width="76px" class="filter-form">
          <el-form-item label="礼品名称"><el-input v-model="catalogQuery.giftName" placeholder="请输入礼品名称" clearable @keyup.enter.native="queryCatalog" /></el-form-item>
          <el-form-item label="分类"><el-input v-model="catalogQuery.categoryName" placeholder="请输入分类" clearable @keyup.enter.native="queryCatalog" /></el-form-item>
          <el-form-item label="状态"><el-select v-model="catalogQuery.status" placeholder="全部" clearable><el-option label="启用" value="enabled" /><el-option label="停用" value="disabled" /></el-select></el-form-item>
          <el-form-item><el-button type="primary" icon="el-icon-search" @click="queryCatalog">搜索</el-button><el-button icon="el-icon-refresh" @click="resetCatalogQuery">重置</el-button></el-form-item>
        </el-form>
        <el-row :gutter="10" class="mb8"><el-col :span="1.5"><el-button type="primary" plain icon="el-icon-plus" size="mini" @click="openGiftAdd" v-hasPermi="['dist:gift-catalog:add']">新增礼品</el-button></el-col></el-row>
        <el-table v-loading="catalogLoading" :data="catalogList" border>
          <el-table-column label="图片" width="88" align="center"><template slot-scope="scope"><el-image v-if="scope.row.imageUrl" :src="scope.row.imageUrl" fit="cover" class="gift-thumb" :preview-src-list="[scope.row.imageUrl]" /><div v-else class="gift-thumb gift-thumb-empty"><i class="el-icon-present" /></div></template></el-table-column>
          <el-table-column label="礼品名称" prop="giftName" min-width="170" show-overflow-tooltip />
          <el-table-column label="分类" prop="categoryName" width="130"><template slot-scope="scope">{{ scope.row.categoryName || '-' }}</template></el-table-column>
          <el-table-column label="规格" prop="specification" min-width="180" show-overflow-tooltip />
          <el-table-column label="单位" prop="unit" width="80" align="center" />
          <el-table-column label="参考价" width="110" align="right"><template slot-scope="scope">{{ centsToYuan(scope.row.referencePriceCents) }}</template></el-table-column>
          <el-table-column label="排序" prop="sortOrder" width="80" align="center" />
          <el-table-column label="状态" width="90" align="center"><template slot-scope="scope"><el-tag size="small" :type="scope.row.status === 'enabled' ? 'success' : 'info'">{{ scope.row.status === 'enabled' ? '启用' : '停用' }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="130" fixed="right" align="center"><template slot-scope="scope"><el-button type="text" size="mini" icon="el-icon-edit" @click="openGiftEdit(scope.row)" v-hasPermi="['dist:gift-catalog:edit']">编辑</el-button><el-button type="text" size="mini" icon="el-icon-delete" class="danger-text" @click="removeGift(scope.row)" v-hasPermi="['dist:gift-catalog:remove']">删除</el-button></template></el-table-column>
        </el-table>
        <pagination v-show="catalogTotal > 0" :total="catalogTotal" :page.sync="catalogQuery.pageNum" :limit.sync="catalogQuery.pageSize" @pagination="loadCatalog" />
      </el-tab-pane>
    </el-tabs>

    <el-dialog :title="recordForm.id ? '编辑订单礼品' : '增加礼品发放记录'" :visible.sync="recordOpen" width="620px" append-to-body>
      <el-form ref="recordForm" :model="recordForm" :rules="recordRules" label-width="96px">
        <el-form-item label="购车订单" prop="orderId">
          <el-select v-model="recordForm.orderId" filterable remote reserve-keyword :remote-method="searchOrders" :loading="orderOptionLoading" :disabled="Boolean(recordForm.id) || Boolean(lockedOrderId)" placeholder="输入订单号、姓名或手机号" style="width: 100%">
            <el-option v-for="item in orderOptions" :key="item.id" :label="orderOptionLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="礼品" prop="giftId"><el-select v-model="recordForm.giftId" filterable placeholder="请选择启用礼品" style="width: 100%"><el-option v-for="item in giftOptions" :key="item.id" :label="`${item.giftName}${item.specification ? ' · ' + item.specification : ''}`" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="赠送数量" prop="quantity"><el-input-number v-model="recordForm.quantity" :min="1" :max="9999" controls-position="right" style="width: 180px" /></el-form-item>
        <el-form-item label="后台备注"><el-input v-model="recordForm.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="仅后台可见" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button type="primary" :loading="saving" @click="submitRecord">确定</el-button><el-button @click="recordOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog title="确认发放礼品" :visible.sync="issueOpen" width="480px" append-to-body>
      <el-alert title="确认后记录将锁定，不能再修改或删除。" type="warning" :closable="false" show-icon />
      <el-form label-width="96px" class="issue-form"><el-form-item label="发放时间"><el-date-picker v-model="issueTime" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" :picker-options="issuePickerOptions" placeholder="默认当前时间" style="width: 100%" /></el-form-item></el-form>
      <div slot="footer"><el-button type="primary" :loading="saving" @click="confirmIssue">确认发放</el-button><el-button @click="issueOpen = false">取消</el-button></div>
    </el-dialog>

    <el-dialog :title="giftForm.id ? '编辑礼品' : '新增礼品'" :visible.sync="giftOpen" width="720px" append-to-body>
      <el-form ref="giftForm" :model="giftForm" :rules="giftRules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="礼品名称" prop="giftName"><el-input v-model="giftForm.giftName" maxlength="100" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="礼品分类"><el-input v-model="giftForm.categoryName" maxlength="50" placeholder="如随车用品" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="计量单位" prop="unit"><el-select v-model="giftForm.unit" filterable allow-create default-first-option style="width: 100%"><el-option v-for="unit in unitOptions" :key="unit" :label="unit" :value="unit" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参考价(元)"><el-input-number v-model="giftForm.referencePriceYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="显示排序"><el-input-number v-model="giftForm.sortOrder" :min="0" :max="32767" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="状态" prop="status"><el-radio-group v-model="giftForm.status"><el-radio label="enabled">启用</el-radio><el-radio label="disabled">停用</el-radio></el-radio-group></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="24"><el-form-item label="礼品图片"><ImageUpload v-model="giftForm.imageUrl" @input="syncGiftObjectKey" :limit="1" :file-size="5" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="24"><el-form-item label="规格说明"><el-input v-model="giftForm.specification" type="textarea" :rows="2" maxlength="255" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="24"><el-form-item label="后台备注"><el-input v-model="giftForm.remark" type="textarea" :rows="2" maxlength="500" show-word-limit /></el-form-item></el-col>
        </el-row>
      </el-form>
      <div slot="footer"><el-button type="primary" :loading="saving" @click="submitGift">确定</el-button><el-button @click="giftOpen = false">取消</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { addGift, addOrderGift, deleteGifts, deleteOrderGifts, getGift, issueOrderGift, issueOrderGifts, listGiftOptions, listGiftOrderOptions, listGifts, listOrderGifts, updateGift, updateOrderGift } from '@/api/dist/carGift'

export default {
  name: 'CarGiftAdmin',
  data() {
    return {
      activeTab: 'records', recordLoading: false, catalogLoading: false, saving: false,
      recordList: [], recordTotal: 0, catalogList: [], catalogTotal: 0,
      recordQuery: { pageNum: 1, pageSize: 10, orderId: undefined, orderNo: undefined, customerKeyword: undefined, giftName: undefined, issueStatus: undefined },
      catalogQuery: { pageNum: 1, pageSize: 10, giftName: undefined, categoryName: undefined, status: undefined },
      lockedOrderId: undefined, lockedOrderNo: '', selectedRecords: [],
      recordOpen: false, recordForm: {}, giftOptions: [], orderOptions: [], orderOptionLoading: false,
      issueOpen: false, issueTime: '', issueRecords: [],
      giftOpen: false, giftForm: {}, unitOptions: ['件', '套', '份', '张', '次', '年'],
      issuePickerOptions: { disabledDate: time => time.getTime() > Date.now() },
      recordRules: { orderId: [{ required: true, message: '请选择购车订单', trigger: 'change' }], giftId: [{ required: true, message: '请选择礼品', trigger: 'change' }], quantity: [{ required: true, message: '请输入赠送数量', trigger: 'change' }] },
      giftRules: { giftName: [{ required: true, message: '请输入礼品名称', trigger: 'blur' }], unit: [{ required: true, message: '请输入计量单位', trigger: 'change' }], status: [{ required: true, message: '请选择状态', trigger: 'change' }] }
    }
  },
  computed: {
    batchIssueEnabled() {
      return this.selectedRecords.length > 0 && this.selectedRecords.every(item => item.orderId === this.selectedRecords[0].orderId && item.issueStatus === 'pending' && item.orderStatus !== 'canceled')
    }
  },
  created() {
    this.syncOrderContextFromRoute()
    this.loadRecords()
  },
  activated() {
    this.syncOrderContextFromRoute(true)
  },
  watch: {
    '$route.fullPath'() {
      this.syncOrderContextFromRoute(true)
    }
  },
  methods: {
    pageData(response) { return response.data || {} },
    createRecordQuery(orderId) {
      return { pageNum: 1, pageSize: 10, orderId, orderNo: undefined, customerKeyword: undefined, giftName: undefined, issueStatus: undefined }
    },
    syncOrderContextFromRoute(loadOnChange = false) {
      const routeOrderId = Number(this.$route.query.orderId)
      const orderId = Number.isInteger(routeOrderId) && routeOrderId > 0 ? routeOrderId : undefined
      const orderNo = orderId ? (this.$route.query.orderNo || String(orderId)) : ''
      if (this.lockedOrderId === orderId && this.lockedOrderNo === orderNo) return false

      // 订单上下文只由路由参数决定。切换订单或退出筛选时同时重建查询，避免缓存页签遗留旧订单或旧筛选条件。
      this.lockedOrderId = orderId
      this.lockedOrderNo = orderNo
      this.recordQuery = this.createRecordQuery(orderId)
      this.selectedRecords = []
      this.orderOptions = orderId ? [{ id: orderId, orderNo }] : []
      if (loadOnChange) this.loadRecords()
      return true
    },
    clearOrderContext() {
      const query = { ...this.$route.query }
      delete query.orderId
      delete query.orderNo
      // 用 replace 仅移除页面筛选上下文，既不触发订单业务操作，也不留下一个无法回退的历史记录。
      this.$router.replace({ path: this.$route.path, query, hash: this.$route.hash }).catch(() => {})
    },
    loadRecords() {
      this.recordLoading = true
      listOrderGifts(this.recordQuery).then(response => { const page = this.pageData(response); this.recordList = page.records || []; this.recordTotal = Number(page.total || 0) }).finally(() => { this.recordLoading = false })
    },
    queryRecords() { this.recordQuery.pageNum = 1; this.loadRecords() },
    resetRecordQuery() {
      if (this.lockedOrderId || this.$route.query.orderId || this.$route.query.orderNo) {
        this.clearOrderContext()
        return
      }
      this.recordQuery = this.createRecordQuery(undefined)
      this.selectedRecords = []
      this.loadRecords()
    },
    loadCatalog() {
      this.catalogLoading = true
      listGifts(this.catalogQuery).then(response => { const page = this.pageData(response); this.catalogList = page.records || []; this.catalogTotal = Number(page.total || 0) }).finally(() => { this.catalogLoading = false })
    },
    queryCatalog() { this.catalogQuery.pageNum = 1; this.loadCatalog() },
    resetCatalogQuery() { this.catalogQuery = { pageNum: 1, pageSize: 10, giftName: undefined, categoryName: undefined, status: undefined }; this.loadCatalog() },
    handleTabChange(tab) { if (tab.name === 'catalog' && !this.catalogList.length) this.loadCatalog() },
    loadGiftOptions() { return listGiftOptions().then(response => { this.giftOptions = response.data || [] }) },
    searchOrders(keyword) {
      this.orderOptionLoading = true
      listGiftOrderOptions({ keyword, limit: 30 }).then(response => { this.orderOptions = response.data || [] }).finally(() => { this.orderOptionLoading = false })
    },
    orderOptionLabel(item) { return [item.orderNo, item.customerName, item.customerPhone].filter(Boolean).join(' · ') },
    openRecordAdd() {
      this.recordForm = { orderId: this.lockedOrderId, giftId: undefined, quantity: 1, remark: '' }
      Promise.all([this.loadGiftOptions(), this.lockedOrderId ? Promise.resolve() : this.searchOrders('')]).then(() => { this.recordOpen = true; this.$nextTick(() => this.$refs.recordForm && this.$refs.recordForm.clearValidate()) })
    },
    openRecordEdit(row) {
      this.recordForm = { id: row.id, orderId: row.orderId, giftId: row.giftId, quantity: row.quantity, remark: row.remark || '' }
      this.orderOptions = [{ id: row.orderId, orderNo: row.orderNo, customerName: row.customerName, customerPhone: row.customerPhone }]
      this.loadGiftOptions().then(() => { this.recordOpen = true; this.$nextTick(() => this.$refs.recordForm && this.$refs.recordForm.clearValidate()) })
    },
    submitRecord() {
      this.$refs.recordForm.validate(valid => {
        if (!valid) return
        this.saving = true
        const action = this.recordForm.id ? updateOrderGift : addOrderGift
        action(this.recordForm).then(() => { this.$modal.msgSuccess('保存成功'); this.recordOpen = false; this.loadRecords() }).finally(() => { this.saving = false })
      })
    },
    removeRecord(row) {
      this.$modal.confirm(`确认删除订单“${row.orderNo}”的礼品“${row.giftName}”吗？`).then(() => deleteOrderGifts(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.loadRecords() }).catch(() => {})
    },
    recordSelectable(row) { return row.issueStatus === 'pending' && row.orderStatus !== 'canceled' },
    handleRecordSelection(rows) { this.selectedRecords = rows },
    openSingleIssue(row) { this.issueRecords = [row]; this.issueTime = this.currentTime(); this.issueOpen = true },
    openBatchIssue() {
      if (!this.batchIssueEnabled) return this.$modal.msgWarning('批量发放必须选择同一订单的待发放礼品')
      this.issueRecords = this.selectedRecords.slice(); this.issueTime = this.currentTime(); this.issueOpen = true
    },
    confirmIssue() {
      const future = this.issueTime && new Date(this.issueTime.replace(/-/g, '/')).getTime() > Date.now()
      if (future) return this.$modal.msgError('发放时间不能晚于当前时间')
      this.saving = true
      const payload = this.issueRecords.length === 1
        ? issueOrderGift(this.issueRecords[0].id, { issuedTime: this.issueTime || null })
        : issueOrderGifts({ orderId: this.issueRecords[0].orderId, ids: this.issueRecords.map(item => item.id), issuedTime: this.issueTime || null })
      payload.then(() => { this.$modal.msgSuccess('礼品已确认发放'); this.issueOpen = false; this.loadRecords() }).finally(() => { this.saving = false })
    },
    openGiftAdd() {
      this.giftForm = { giftName: '', categoryName: '', imageObjectKey: '', imageUrl: '', specification: '', unit: '件', referencePriceYuan: undefined, status: 'enabled', sortOrder: 0, remark: '' }
      this.giftOpen = true; this.$nextTick(() => this.$refs.giftForm && this.$refs.giftForm.clearValidate())
    },
    openGiftEdit(row) {
      getGift(row.id).then(response => { const gift = response.data || {}; this.giftForm = { ...gift, referencePriceYuan: gift.referencePriceCents == null ? undefined : Number(gift.referencePriceCents) / 100 }; this.giftOpen = true; this.$nextTick(() => this.$refs.giftForm && this.$refs.giftForm.clearValidate()) })
    },
    syncGiftObjectKey(value) {
      this.giftForm.imageObjectKey = this.extractGiftObjectKey(value)
    },
    extractGiftObjectKey(value) {
      const imageUrl = String(value || '').split(',')[0].trim()
      if (!imageUrl) return ''
      let pathname = imageUrl
      try { pathname = new URL(imageUrl, window.location.origin).pathname } catch (_) {}
      const publicPath = '/app/storage/public/'
      const pathIndex = pathname.indexOf(publicPath)
      if (pathIndex < 0) return ''
      const objectKey = pathname.slice(pathIndex + publicPath.length)
      try { return decodeURIComponent(objectKey) } catch (_) { return objectKey }
    },
    submitGift() {
      this.$refs.giftForm.validate(valid => {
        if (!valid) return
        const payload = { ...this.giftForm, referencePriceCents: this.giftForm.referencePriceYuan == null ? null : Math.round(Number(this.giftForm.referencePriceYuan) * 100) }
        delete payload.referencePriceYuan
        payload.imageObjectKey = this.giftForm.imageObjectKey || this.extractGiftObjectKey(this.giftForm.imageUrl) || ''
        if (payload.imageObjectKey || !payload.imageUrl) delete payload.imageUrl
        this.saving = true
        const action = payload.id ? updateGift : addGift
        action(payload).then(() => { this.$modal.msgSuccess(payload.id ? '修改成功' : '新增成功'); this.giftOpen = false; this.loadCatalog() }).finally(() => { this.saving = false })
      })
    },
    removeGift(row) { this.$modal.confirm(`确认删除礼品“${row.giftName}”吗？已被订单使用的礼品应改为停用。`).then(() => deleteGifts(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.loadCatalog() }).catch(() => {}) },
    centsToYuan(value) { return value == null ? '-' : `¥${(Number(value) / 100).toFixed(2)}` },
    currentTime() { const now = new Date(); const pad = value => String(value).padStart(2, '0'); return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}` }
  }
}
</script>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 14px; }
.page-title { color: #1f2937; font-size: 20px; line-height: 30px; font-weight: 600; }
.page-subtitle { margin-top: 3px; color: #6b7280; font-size: 13px; line-height: 20px; }
.filter-form { padding-top: 4px; }
.route-alert { margin-bottom: 12px; }
.gift-cell { display: flex; align-items: center; min-width: 0; }
.gift-thumb { width: 48px; height: 48px; flex: 0 0 48px; border-radius: 4px; }
.gift-thumb-empty { display: flex; align-items: center; justify-content: center; color: #9ca3af; background: #f3f4f6; font-size: 20px; }
.gift-copy { display: flex; min-width: 0; margin-left: 10px; flex-direction: column; }
.gift-copy strong, .gift-copy span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.gift-copy span, .secondary-text { margin-top: 3px; color: #909399; font-size: 12px; line-height: 18px; }
.danger-text { color: #f56c6c; }
.issue-form { margin-top: 20px; }
@media (max-width: 768px) { .page-subtitle { max-width: 100%; } }
</style>

<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">配件商城管理</div>
        <div class="page-subtitle">维护商城商品与总部库存，并按门店盘点、出入库和订单履约管理门店配件库存。</div>
      </div>
      <div class="page-actions">
        <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:accessory:add']">新增商品</el-button>
        <el-button icon="el-icon-box" size="small" @click="openStoreInventory" v-hasPermi="['dist:accessory:list']">门店库存</el-button>
        <el-button icon="el-icon-download" size="small" @click="handleExport" v-hasPermi="['dist:accessory:export']">导出</el-button>
      </div>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="88px" class="filter-form">
      <el-form-item label="商品名称">
        <el-input v-model="queryParams.accessoryName" placeholder="请输入商品名称" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="分类">
        <el-select v-model="queryParams.categoryType" placeholder="全部" clearable>
          <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" placeholder="全部" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="accessoryList" border>
      <el-table-column label="商品图片" width="110" align="center">
        <template slot-scope="scope">
          <el-image v-if="scope.row.accessoryImage" :src="scope.row.accessoryImage" fit="cover" class="thumb" :preview-src-list="[scope.row.accessoryImage]" />
          <div v-else class="thumb-placeholder">暂无图片</div>
        </template>
      </el-table-column>
      <el-table-column label="商品名称" prop="accessoryName" min-width="180" show-overflow-tooltip />
      <el-table-column label="分类" width="120">
        <template slot-scope="scope">
          <el-tag size="small" effect="plain">{{ formatCategory(scope.row.categoryType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="适用车型" prop="applicableModel" min-width="150" show-overflow-tooltip />
      <el-table-column label="售价" width="100">
        <template slot-scope="scope">{{ money(scope.row.price) }}</template>
      </el-table-column>
      <el-table-column label="直接成本" width="100">
        <template slot-scope="scope">{{ money(scope.row.cost) }}</template>
      </el-table-column>
      <el-table-column label="市场价" width="100">
        <template slot-scope="scope">{{ money(scope.row.marketPrice) }}</template>
      </el-table-column>
      <el-table-column label="总部库存" prop="stock" width="90" />
      <el-table-column label="规格说明" prop="specification" min-width="180" show-overflow-tooltip />
      <el-table-column label="质保说明" prop="warrantyDesc" min-width="180" show-overflow-tooltip />
      <el-table-column label="状态" width="100">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '上架' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:accessory:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:accessory:remove']">删除</el-button>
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

    <el-dialog :title="form.id ? '编辑商品' : '新增商品'" :visible.sync="open" width="760px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="商品名称" prop="accessoryName">
              <el-input v-model="form.accessoryName" placeholder="请输入商品名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="商品分类" prop="categoryType">
              <el-select v-model="form.categoryType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="售价(元)" prop="price">
              <el-input-number v-model="form.price" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="市场价(元)">
              <el-input-number v-model="form.marketPrice" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="直接成本(元)"><el-input-number v-model="form.cost" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="总部库存">
              <el-input-number v-model="form.stock" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="销售单位" prop="unit">
              <el-select
                v-model="form.unit"
                filterable
                allow-create
                default-first-option
                placeholder="请选择或输入销售单位"
                style="width: 100%"
              >
                <el-option v-for="item in unitOptions" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="适用车型">
              <el-input v-model="form.applicableModel" placeholder="如 全系通用 / XRS7 / 星越Pro" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="显示排序">
              <el-input-number v-model="form.sortOrder" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="商品图片" prop="accessoryImage">
              <ImageUpload v-model="form.accessoryImage" :limit="1" :file-size="5" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio label="0">上架</el-radio>
                <el-radio label="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12" />
          <el-col :span="24">
            <el-form-item label="标签">
              <div class="tag-editor-flat">
                <el-tag
                  v-for="tag in tagValues"
                  :key="tag"
                  closable
                  disable-transitions
                  @close="removeTag(tag)"
                >{{ tag }}</el-tag>
                <el-input
                  ref="tagInput"
                  v-model="tagInput"
                  class="tag-input-flat"
                  placeholder="输入标签后按回车"
                  @keyup.enter.native.stop.prevent="addTags"
                  @blur="addTags"
                />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="规格说明">
              <el-input v-model="form.specification" type="textarea" :rows="3" placeholder="请输入规格说明，如尺寸、材质、功率、包装内容等" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="质保说明">
              <el-input v-model="form.warrantyDesc" type="textarea" :rows="3" placeholder="请输入质保说明，如官方质保 12 个月 / 安装后不退换等" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="运营备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="记录营销补充说明、内部备注等" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog title="门店配件库存" :visible.sync="storeInventoryOpen" width="1120px" append-to-body @open="loadStoreOptions">
      <el-form :model="storeInventoryQuery" size="small" :inline="true" label-width="76px" class="inventory-filter">
        <el-form-item label="门店">
          <el-select v-model="storeInventoryQuery.storeId" filterable placeholder="请选择门店" style="width: 230px" @change="handleStoreInventoryQuery">
            <el-option v-for="store in storeOptions" :key="store.id" :label="store.storeName" :value="store.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="商品名称">
          <el-input v-model="storeInventoryQuery.accessoryName" placeholder="请输入商品名称" clearable @keyup.enter.native="handleStoreInventoryQuery" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="storeInventoryQuery.categoryType" placeholder="全部" clearable>
            <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="el-icon-search" @click="handleStoreInventoryQuery">搜索</el-button>
          <el-button icon="el-icon-refresh" @click="resetStoreInventoryQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-alert v-if="!storeInventoryQuery.storeId" title="请先选择需要维护库存的门店" type="info" :closable="false" show-icon />
      <template v-else>
        <el-table v-loading="storeInventoryLoading" :data="storeInventoryList" border>
          <el-table-column label="商品名称" prop="accessoryName" min-width="180" show-overflow-tooltip />
          <el-table-column label="分类" width="110">
            <template slot-scope="scope">{{ formatCategory(scope.row.categoryType) }}</template>
          </el-table-column>
          <el-table-column label="单位" prop="unit" width="90" />
          <el-table-column label="门店库存" prop="stock" width="110" />
          <el-table-column label="最后调整人" prop="updateBy" width="120" show-overflow-tooltip />
          <el-table-column label="最后调整时间" prop="updateTime" width="170" />
          <el-table-column label="商品状态" width="100">
            <template slot-scope="scope"><el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '上架' : '停用' }}</el-tag></template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template slot-scope="scope">
              <el-button type="text" size="mini" @click="openInventoryAdjust(scope.row)" v-hasPermi="['dist:accessory:edit']">调整</el-button>
              <el-button type="text" size="mini" @click="openInventoryFlows(scope.row)">流水</el-button>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="storeInventoryTotal > 0" :total="storeInventoryTotal" :page.sync="storeInventoryQuery.pageNum" :limit.sync="storeInventoryQuery.pageSize" @pagination="getStoreInventory" />
      </template>
    </el-dialog>

    <el-dialog title="调整门店配件库存" :visible.sync="inventoryAdjustOpen" width="480px" append-to-body>
      <el-form ref="inventoryAdjustForm" :model="inventoryAdjustForm" label-width="96px">
        <el-form-item label="门店"><span>{{ selectedStoreName }}</span></el-form-item>
        <el-form-item label="配件"><span>{{ inventoryAdjustTarget.accessoryName || '-' }}</span></el-form-item>
        <el-form-item label="调整方式" required>
          <el-radio-group v-model="inventoryAdjustForm.operationType">
            <el-radio label="INBOUND">入库</el-radio>
            <el-radio label="OUTBOUND">出库</el-radio>
            <el-radio label="STOCKTAKE">盘点</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="inventoryAdjustForm.operationType === 'STOCKTAKE' ? '实盘库存' : '调整数量'" required>
          <el-input-number v-model="inventoryAdjustForm.quantity" :min="0" :precision="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="调整原因">
          <el-input v-model.trim="inventoryAdjustForm.reason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="请输入调整原因（选填）" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button type="primary" :loading="inventoryAdjusting" @click="submitInventoryAdjust">确定</el-button>
        <el-button @click="inventoryAdjustOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="`${inventoryFlowTarget.accessoryName || '配件'}库存流水`" :visible.sync="inventoryFlowOpen" width="860px" append-to-body>
      <el-table v-loading="inventoryFlowLoading" :data="inventoryFlowList" border>
        <el-table-column label="流水类型" width="130"><template slot-scope="scope">{{ formatInventoryFlowType(scope.row.flowType) }}</template></el-table-column>
        <el-table-column label="变动数量" width="100"><template slot-scope="scope">{{ formatInventoryChange(scope.row.changeQuantity) }}</template></el-table-column>
        <el-table-column label="变动前库存" prop="beforeStock" width="120" />
        <el-table-column label="变动后库存" prop="afterStock" width="120" />
        <el-table-column label="原因" prop="reason" min-width="180" show-overflow-tooltip />
        <el-table-column label="操作人" prop="operatorName" width="120" show-overflow-tooltip />
        <el-table-column label="时间" prop="createTime" width="170" />
      </el-table>
      <pagination v-show="inventoryFlowTotal > 0" :total="inventoryFlowTotal" :page.sync="inventoryFlowQuery.pageNum" :limit.sync="inventoryFlowQuery.pageSize" @pagination="getInventoryFlows" />
    </el-dialog>
  </div>
</template>

<script>
import {
  addAccessory,
  adjustStoreAccessoryInventory,
  exportAccessory,
  getAccessory,
  listAccessory,
  listStoreAccessoryInventory,
  listStoreAccessoryInventoryFlows,
  removeAccessory,
  updateAccessory
} from '@/api/dist/accessory'
import { listDistStoreAll } from '@/api/dist/store'
import { amountRule, lengthRule, requiredString, requiredSelect, requiredUpload } from '@/utils/dist-form-rules'

export default {
  name: 'DistAccessoryAdmin',
  data() {
    return {
      loading: false,
      total: 0,
      open: false,
      storeInventoryOpen: false,
      storeInventoryLoading: false,
      storeInventoryTotal: 0,
      storeInventoryList: [],
      storeOptions: [],
      storeInventoryQuery: {
        storeId: undefined,
        pageNum: 1,
        pageSize: 10,
        accessoryName: undefined,
        categoryType: undefined
      },
      inventoryAdjustOpen: false,
      inventoryAdjusting: false,
      inventoryAdjustTarget: {},
      inventoryAdjustForm: { operationType: 'INBOUND', quantity: 0, reason: '' },
      inventoryFlowOpen: false,
      inventoryFlowLoading: false,
      inventoryFlowTotal: 0,
      inventoryFlowList: [],
      inventoryFlowTarget: {},
      inventoryFlowQuery: { pageNum: 1, pageSize: 10, accessoryId: undefined },
      accessoryList: [],
      tagValues: [],
      tagInput: '',
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        accessoryName: undefined,
        categoryType: undefined,
        status: undefined
      },
      form: this.getForm(),
      categoryOptions: [
        { label: '原厂配件', value: 1 },
        { label: '副厂替换', value: 2 },
        { label: '周边精品', value: 3 }
      ],
      statusOptions: [
        { label: '上架', value: '0' },
        { label: '停用', value: '1' }
      ],
      // 常用销售单位预设（支持 allow-create 自由输入）
      unitOptions: ['件', '套', '个', '条', '瓶', '盒', '对', '组', '台', '副', '米', '升', '包', '箱'],
      // 配件商品表单校验规则：
      // - accessoryName：必填 + 长度上限 100
      // - categoryType：必选
      // - price：金额校验，必填、非负、数字格式（el-input-number 已限制 min=0，仍做后端一致性校验）
      // - unit：销售单位必填 + 长度 20（商品必须有计量单位）
      // - accessoryImage：商品图片必填（商城列表与详情依赖图片展示）
      // - status：状态必选（默认 '0' 上架）
      rules: {
        accessoryName: [
          { required: true, message: '请输入商品名称', trigger: 'blur' },
          ...lengthRule('商品名称', 100)
        ],
        categoryType: [{ required: true, message: '请选择商品分类', trigger: 'change' }],
        price: amountRule('商品售价', { min: 0.01, allowZero: false }),
        unit: [...requiredString('销售单位', 20)],
        accessoryImage: requiredUpload('商品图片'),
        status: requiredSelect('状态')
      }
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getForm() {
      return {
        id: undefined,
        categoryType: 1,
        accessoryName: '',
        accessoryImage: '',
        applicableModel: '',
        specification: '',
        warrantyDesc: '',
        price: 0,
        cost: undefined,
        marketPrice: 0,
        stock: 0,
        unit: '',
        tags: '',
        status: '0',
        sortOrder: 0,
        remark: ''
      }
    },
    getList() {
      this.loading = true
      listAccessory(this.queryParams).then(response => {
        const page = response.data || {}
        this.accessoryList = page.records || []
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
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        accessoryName: undefined,
        categoryType: undefined,
        status: undefined
      }
      this.getList()
    },
    handleAdd() {
      this.form = this.getForm()
      this.tagValues = []
      this.tagInput = ''
      this.open = true
    },
    handleEdit(row) {
      getAccessory(row.id).then(response => {
        this.form = Object.assign(this.getForm(), response.data || {})
        this.tagValues = this.parseTags(this.form.tags)
        this.tagInput = ''
        this.open = true
      })
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) {
          return
        }
        const data = Object.assign({}, this.form, {
          tags: this.tagValues.join(',')
        })
        const request = this.form.id ? updateAccessory(data) : addAccessory(data)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
    },
    /**
     * 解析标签字符串为数组。
     * 支持中英文逗号分隔，自动去重和去空格。
     *
     * @param {string} value 标签字符串
     * @returns {string[]} 标签数组
     */
    parseTags(value) {
      const tags = []
      String(value || '').split(/[,，]/).forEach(item => {
        const tag = item.trim()
        if (tag && !tags.includes(tag)) {
          tags.push(tag)
        }
      })
      return tags
    },
    /**
     * 添加标签。
     * 支持中英文逗号批量输入，自动去重，最多 10 个标签，单个标签不超过 20 字符。
     */
    addTags() {
      const newTags = this.parseTags(this.tagInput)
      if (!newTags.length) {
        this.tagInput = ''
        return
      }
      if (newTags.some(tag => tag.length > 20)) {
        this.$modal.msgWarning('单个标签不能超过 20 个字符')
        return
      }
      const mergedTags = this.tagValues.slice()
      newTags.forEach(tag => {
        if (!mergedTags.includes(tag)) {
          mergedTags.push(tag)
        }
      })
      if (mergedTags.length > 10) {
        this.$modal.msgWarning('标签最多添加 10 个')
        return
      }
      this.tagValues = mergedTags
      this.tagInput = ''
    },
    /**
     * 移除标签。
     *
     * @param {string} tag 要移除的标签
     */
    removeTag(tag) {
      this.tagValues = this.tagValues.filter(item => item !== tag)
    },
    /**
     * 聚焦标签输入框。
     */
    focusTagInput() {
      this.$refs.tagInput && this.$refs.tagInput.focus()
    },
    handleDelete(row) {
      this.$modal.confirm(`确认删除商品“${row.accessoryName}”吗？`).then(() => {
        return removeAccessory(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    handleExport() {
      exportAccessory(this.queryParams)
    },
    openStoreInventory() {
      this.storeInventoryOpen = true
    },
    loadStoreOptions() {
      if (this.storeOptions.length) {
        return
      }
      listDistStoreAll().then(response => {
        this.storeOptions = response.data || []
        if (!this.storeInventoryQuery.storeId && this.storeOptions.length) {
          this.storeInventoryQuery.storeId = this.storeOptions[0].id
          this.getStoreInventory()
        }
      })
    },
    handleStoreInventoryQuery() {
      if (!this.storeInventoryQuery.storeId) {
        this.$modal.msgWarning('请先选择门店')
        return
      }
      this.storeInventoryQuery.pageNum = 1
      this.getStoreInventory()
    },
    resetStoreInventoryQuery() {
      const storeId = this.storeInventoryQuery.storeId
      this.storeInventoryQuery = { storeId, pageNum: 1, pageSize: 10, accessoryName: undefined, categoryType: undefined }
      if (storeId) {
        this.getStoreInventory()
      }
    },
    getStoreInventory() {
      if (!this.storeInventoryQuery.storeId) {
        return
      }
      this.storeInventoryLoading = true
      listStoreAccessoryInventory(this.storeInventoryQuery).then(response => {
        const page = response.data || {}
        this.storeInventoryList = page.records || []
        this.storeInventoryTotal = page.total || 0
      }).finally(() => {
        this.storeInventoryLoading = false
      })
    },
    openInventoryAdjust(row) {
      this.inventoryAdjustTarget = row
      this.inventoryAdjustForm = { operationType: 'INBOUND', quantity: 0, reason: '' }
      this.inventoryAdjustOpen = true
    },
    submitInventoryAdjust() {
      const form = this.inventoryAdjustForm
      if (!Number.isInteger(form.quantity) || form.quantity < 0 || (form.operationType !== 'STOCKTAKE' && form.quantity === 0)) {
        this.$modal.msgWarning(form.operationType === 'STOCKTAKE' ? '盘点库存不能小于 0' : '调整数量必须大于 0')
        return
      }
      this.inventoryAdjusting = true
      adjustStoreAccessoryInventory(this.storeInventoryQuery.storeId, this.inventoryAdjustTarget.accessoryId, form).then(() => {
        this.$modal.msgSuccess('门店库存已调整')
        this.inventoryAdjustOpen = false
        this.getStoreInventory()
      }).finally(() => {
        this.inventoryAdjusting = false
      })
    },
    openInventoryFlows(row) {
      this.inventoryFlowTarget = row
      this.inventoryFlowQuery = { pageNum: 1, pageSize: 10, accessoryId: row.accessoryId }
      this.inventoryFlowOpen = true
      this.getInventoryFlows()
    },
    getInventoryFlows() {
      if (!this.storeInventoryQuery.storeId) {
        return
      }
      this.inventoryFlowLoading = true
      listStoreAccessoryInventoryFlows({ storeId: this.storeInventoryQuery.storeId, ...this.inventoryFlowQuery }).then(response => {
        const page = response.data || {}
        this.inventoryFlowList = page.records || []
        this.inventoryFlowTotal = page.total || 0
      }).finally(() => {
        this.inventoryFlowLoading = false
      })
    },
    formatInventoryFlowType(value) {
      return { INBOUND: '手工入库', OUTBOUND: '手工出库', STOCKTAKE: '盘点', ORDER_DEDUCT: '订单扣减', ORDER_CANCEL_RESTORE: '取消回补' }[value] || value || '-'
    },
    formatInventoryChange(value) {
      const amount = Number(value || 0)
      return `${amount > 0 ? '+' : ''}${amount}`
    },
    formatCategory(value) {
      const item = this.categoryOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    money(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return `${Number(value).toFixed(2)} 元`
    },
  },
  computed: {
    selectedStoreName() {
      const current = this.storeOptions.find(item => item.id === this.storeInventoryQuery.storeId)
      return current ? current.storeName : '-'
    }
  }
}
</script>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
  padding: 18px 20px;
  border-radius: 14px;
  background: linear-gradient(135deg, #fff7e8 0%, #fffdf8 58%, #ffffff 100%);
  border: 1px solid #f2dfba;
}

.page-actions {
  display: flex;
  gap: 10px;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}

.page-subtitle {
  margin-top: 6px;
  color: #6d7785;
  line-height: 1.6;
}

.filter-form {
  padding: 14px 16px 2px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 8px 24px rgba(31, 45, 61, 0.05);
}

.thumb {
  width: 64px;
  height: 64px;
  border-radius: 10px;
  background: #f5f7fa;
}

.thumb-placeholder {
  width: 64px;
  height: 64px;
  margin: 0 auto;
  border-radius: 10px;
  background: #f5f7fa;
  color: #909399;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  line-height: 1.4;
}

.feature-tag-editor {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 4px 8px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  background: #fff;
  transition: border-color 0.2s, box-shadow 0.2s;
  cursor: text;
}

.feature-tag-editor:hover {
  border-color: #c0c4cc;
}

.feature-tag-editor:focus-within {
  border-color: #409eff;
  box-shadow: 0 0 0 1px #409eff inset;
}

.feature-tag-input {
  flex: 1;
  min-width: 150px;
}

.feature-tag-editor ::v-deep .feature-tag-input .el-input__inner {
  height: 30px;
  padding: 0;
  border: 0;
  box-shadow: none;
}

/* 平铺标签样式：无边框容器，标签与输入框自然排列 */
.tag-editor-flat {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-height: 32px;
}

.tag-input-flat {
  width: 180px;
}

.tag-input-flat ::v-deep .el-input__inner {
  height: 32px;
}
</style>

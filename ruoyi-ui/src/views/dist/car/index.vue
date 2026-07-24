<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">全网车源管理</div>
        <div class="page-subtitle">统一维护车型主数据、版本配置、官方售价与在售状态，支撑前端选车和价格试算。</div>
      </div>
      <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:car:add']">新增车型</el-button>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="88px" class="filter-form">
      <el-form-item label="关键词">
        <el-input v-model="queryParams.keyword" placeholder="车型名称 / 编码" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="品牌">
        <el-input v-model="queryParams.brand" placeholder="请输入品牌" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="车型类别">
        <el-select v-model="queryParams.categoryName" placeholder="全部" clearable>
          <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="车源状态">
        <el-select v-model="queryParams.statusCode" placeholder="全部" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="上架状态">
        <el-select v-model="queryParams.isActive" placeholder="全部" clearable>
          <el-option v-for="item in activeOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="carList" border>
      <el-table-column label="车型编码" prop="code" min-width="120" />
      <el-table-column label="封面图" width="110" align="center">
        <template slot-scope="scope">
          <div v-if="scope.row.imagePath" class="thumb">
            <image-preview :src="scope.row.coverUrl" :width="64" :height="64" />
          </div>
          <div v-else class="thumb-placeholder">暂无图片</div>
        </template>
      </el-table-column>
      <el-table-column label="车型名称" prop="name" min-width="160" show-overflow-tooltip />
      <el-table-column label="品牌" prop="brand" width="120" />
      <el-table-column label="类别" width="110">
        <template slot-scope="scope">
          <el-tag size="small" effect="plain">{{ scope.row.category || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="车源状态" width="110">
        <template slot-scope="scope">
          <el-tag size="small" :type="statusTagType(scope.row.status)">{{ formatStatus(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="上架状态" width="100">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.isActive ? 'success' : 'info'">{{ scope.row.isActive ? '上架中' : '已下架' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="版本数" prop="variantCount" width="90" />
      <el-table-column label="默认版本" prop="defaultVariantName" min-width="150" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.defaultVariantName || '未设置' }}</template>
      </el-table-column>
      <el-table-column label="售价区间" min-width="150">
        <template slot-scope="scope">
          <span>{{ formatPriceRange(scope.row.minPriceCents, scope.row.maxPriceCents) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="排序" prop="sortOrder" width="80" />
      <el-table-column label="操作" align="center" width="310" fixed="right">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handleVariants(scope.row)" v-hasPermi="['dist:car:query']">版本配置</el-button>
          <el-button size="mini" type="text" @click="handleInventory(scope.row)" v-hasPermi="['dist:car:list']">库存管理</el-button>
          <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:car:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:car:remove']">删除</el-button>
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

    <el-dialog :title="modelDialogTitle" :visible.sync="modelOpen" width="760px" append-to-body>
      <el-form ref="modelForm" :model="modelForm" :rules="modelRules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="车型编码" prop="code">
              <el-input v-model.trim="modelForm.code" maxlength="32" placeholder="如 XRS7" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="车型名称" prop="name">
              <el-input v-model.trim="modelForm.name" maxlength="64" placeholder="请输入车型名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="品牌" prop="brand">
              <el-input v-model.trim="modelForm.brand" maxlength="32" placeholder="请输入品牌" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="车型类别" prop="category">
              <el-select v-model="modelForm.category" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in categoryOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="车源状态" prop="status">
              <el-select v-model="modelForm.status" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="modelForm.sortOrder" :min="0" :max="32767" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="封面图">
              <CarModelCoverUpload v-model="modelForm.imagePath" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="是否上架">
              <el-switch v-model="modelForm.isActive" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="车型简介">
              <el-input v-model="modelForm.description" type="textarea" :rows="3" placeholder="请输入车型简介" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="运营备注">
              <el-input v-model.trim="modelForm.remark" type="textarea" :rows="2" maxlength="255" show-word-limit placeholder="可记录渠道策略、主推说明等" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitModel">确定</el-button>
        <el-button @click="modelOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="variantDialogTitle" :visible.sync="variantOpen" width="960px" append-to-body>
      <div class="variant-toolbar">
        <div class="variant-tip">当前车型：{{ currentModel.name || '-' }}</div>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="handleAddVariant" v-hasPermi="['dist:car:edit']">新增版本</el-button>
      </div>

      <el-table v-loading="variantLoading" :data="variantList" border>
        <el-table-column label="版本名称" prop="name" min-width="150" show-overflow-tooltip />
        <el-table-column label="官方售价" width="130">
          <template slot-scope="scope">{{ centsToYuan(scope.row.priceCents) }} 元</template>
        </el-table-column>
        <el-table-column label="续航(km)" prop="rangeKm" width="100" />
        <el-table-column label="质保年限" width="100">
          <template slot-scope="scope">{{ scope.row.warrantyYears || 0 }} 年</template>
        </el-table-column>
        <el-table-column label="质保范围" prop="warrantyScope" min-width="180" show-overflow-tooltip />
        <el-table-column label="能源类型" width="110">
          <template slot-scope="scope">{{ formatOption(scope.row.energyType, energyTypeOptions) }}</template>
        </el-table-column>
        <el-table-column label="驱动形式" width="110">
          <template slot-scope="scope">{{ formatOption(scope.row.driveType, driveTypeOptions) }}</template>
        </el-table-column>
        <el-table-column label="座位数" prop="seats" width="90" />
        <el-table-column label="默认展示" width="100">
          <template slot-scope="scope">
            <el-tag size="small" :type="scope.row.isDefault ? 'success' : 'info'">{{ scope.row.isDefault ? '默认' : '普通' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="亮点配置" min-width="240">
          <template slot-scope="scope">
            <span>{{ featuresSummary(scope.row.features) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" prop="remark" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="150">
          <template slot-scope="scope">
            <el-button size="mini" type="text" @click="handlePackages(scope.row)" v-hasPermi="['dist:car:query']">套餐管理</el-button>
            <el-button size="mini" type="text" @click="handleEditVariant(scope.row)" v-hasPermi="['dist:car:edit']">编辑</el-button>
            <el-button size="mini" type="text" @click="handleDeleteVariant(scope.row)" v-hasPermi="['dist:car:remove']">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog :title="variantForm.id ? '编辑版本配置' : '新增版本配置'" :visible.sync="variantFormOpen" width="720px" append-to-body>
      <el-form ref="variantFormRef" :model="variantForm" :rules="variantRules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="版本名称" prop="name">
              <el-input v-model.trim="variantForm.name" maxlength="64" placeholder="如 智驾Pro版" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="官方售价(元)" prop="priceYuan">
              <el-input-number v-model="variantForm.priceYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="续航(km)" prop="rangeKm">
              <el-input-number v-model="variantForm.rangeKm" :min="0" :max="32767" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="座位数" prop="seats">
              <el-input-number v-model="variantForm.seats" :min="1" :max="127" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="驱动形式" prop="driveType">
              <el-select v-model="variantForm.driveType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in driveTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="能源类型" prop="energyType">
              <el-select v-model="variantForm.energyType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in energyTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="质保年限" prop="warrantyYears">
              <el-input-number v-model="variantForm.warrantyYears" :min="0" :max="20" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="亮点配置">
              <el-input v-model="variantForm.featuresText" type="textarea" :rows="4" placeholder="每行一项，如：L2智驾&#10;8155芯片" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="质保范围" prop="warrantyScope">
              <el-input v-model.trim="variantForm.warrantyScope" type="textarea" :rows="3" maxlength="1000" show-word-limit placeholder="质保年限大于 0 时必填，例如：三电系统、驱动总成及整车核心部件" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="默认展示">
              <el-switch v-model="variantForm.isDefault" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="版本备注">
              <el-input v-model.trim="variantForm.remark" type="textarea" :rows="2" maxlength="255" show-word-limit placeholder="可记录版本维护说明" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitVariant">确定</el-button>
        <el-button @click="variantFormOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <CarInventoryDialog :visible.sync="inventoryOpen" :model="currentModel" />
    <CarSalePackageDialog :visible.sync="packageOpen" :variant="currentVariant" />
  </div>
</template>

<script>
import {
  addCarModel,
  addCarVariant,
  getCarModel,
  listCarModels,
  listCarVariants,
  removeCarModel,
  removeCarVariant,
  updateCarModel,
  updateCarVariant,
  presignCarModelCover
} from '@/api/dist/car'
import CarModelCoverUpload from './CarModelCoverUpload'
import CarInventoryDialog from './CarInventoryDialog'
import CarSalePackageDialog from './CarSalePackageDialog'

export default {
  name: 'DistCarAdmin',
  components: { CarModelCoverUpload, CarInventoryDialog, CarSalePackageDialog },
  data() {
    return {
      loading: false,
      variantLoading: false,
      total: 0,
      carList: [],
      variantList: [],
      modelOpen: false,
      variantOpen: false,
      variantFormOpen: false,
      inventoryOpen: false,
      packageOpen: false,
      currentModel: {},
      currentVariant: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        brand: undefined,
        categoryName: undefined,
        statusCode: undefined,
        isActive: undefined
      },
      modelForm: this.getModelForm(),
      variantForm: this.getVariantForm(),
      categoryOptions: [
        { label: '轿车', value: '轿车' },
        { label: 'SUV', value: 'SUV' },
        { label: 'MPV', value: 'MPV' },
        { label: 'Coupe', value: 'Coupe' },
        { label: '掀背车', value: '掀背车' },
        { label: '敞篷车', value: '敞篷车' },
        { label: '皮卡', value: '皮卡' },
        { label: '跨界车', value: '跨界车' },
        { label: '小型SUV', value: '小型SUV' },
        { label: '商务车', value: '商务车' },
        { label: '越野车', value: '越野车' },
        { label: '电动车', value: '电动车' },
        { label: '混动车', value: '混动车' },
        { label: '其他', value: '其他' }
      ],
      statusOptions: [
        { label: '新车', value: 0 },
        { label: '二手车', value: 1 },
        { label: '以租代购', value: 2 }
      ],
      activeOptions: [
        { label: '上架中', value: true },
        { label: '已下架', value: false }
      ],
      driveTypeOptions: [
        { label: '前置前驱', value: 0 },
        { label: '前置后驱', value: 1 },
        { label: '全时四驱', value: 2 },
        { label: '分时四驱', value: 3 }
      ],
      energyTypeOptions: [
        { label: '纯燃油', value: 0 },
        { label: '纯电动', value: 1 },
        { label: '插电混动', value: 2 },
        { label: '油电混动', value: 3 },
        { label: '增程式', value: 4 },
        { label: '氢燃料电池', value: 5 }
      ],
      modelRules: {
        code: [{ required: true, message: '请输入车型编码', trigger: 'blur' }],
        name: [{ required: true, message: '请输入车型名称', trigger: 'blur' }],
        brand: [{ required: true, message: '请输入品牌', trigger: 'blur' }],
        category: [{ required: true, message: '请选择车型类别', trigger: 'change' }],
        status: [{ required: true, message: '请选择车源状态', trigger: 'change' }]
      },
      variantRules: {
        name: [{ required: true, message: '请输入版本名称', trigger: 'blur' }],
        priceYuan: [{ required: true, message: '请输入官方售价', trigger: 'change' }],
        rangeKm: [{ required: true, message: '请输入续航里程', trigger: 'change' }],
        driveType: [{ required: true, message: '请选择驱动形式', trigger: 'change' }],
        energyType: [{ required: true, message: '请选择能源类型', trigger: 'change' }],
        seats: [{ required: true, message: '请输入座位数', trigger: 'change' }]
      }
    }
  },
  computed: {
    modelDialogTitle() {
      return this.modelForm.id ? '编辑车型' : '新增车型'
    },
    variantDialogTitle() {
      return this.currentModel.name ? `版本配置 - ${this.currentModel.name}` : '版本配置'
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getModelForm() {
      return {
        id: undefined,
        code: '',
        name: '',
        imagePath: '',
        brand: '',
        category: '',
        description: '',
        status: 0,
        isActive: true,
        sortOrder: 0,
        remark: ''
      }
    },
    getVariantForm() {
      return {
        id: undefined,
        modelId: undefined,
        name: '',
        priceYuan: 0,
        rangeKm: undefined,
        driveType: undefined,
        energyType: undefined,
        seats: undefined,
        warrantyYears: 0,
        warrantyScope: '',
        isDefault: false,
        featuresText: '',
        remark: ''
      }
    },
    getList() {
      this.loading = true
      listCarModels(this.queryParams).then(response => {
        const page = response.data || {}
        this.hydrateCoverUrls(page.records || []).then(list => {
          this.carList = list
        })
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
    hydrateCoverUrls(records) {
      return Promise.all(records.map(item => {
        if (!item.imagePath) {
          return Object.assign({}, item, { coverUrl: '' })
        }
        if (/^https?:\/\//i.test(item.imagePath)) {
          return Object.assign({}, item, { coverUrl: item.imagePath })
        }
        return presignCarModelCover(item.imagePath)
          .then(response => Object.assign({}, item, { coverUrl: response.data || '' }))
          .catch(() => Object.assign({}, item, { coverUrl: '' }))
      }))
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        brand: undefined,
        categoryName: undefined,
        statusCode: undefined,
        isActive: undefined
      }
      this.getList()
    },
    handleAdd() {
      this.modelForm = this.getModelForm()
      this.modelOpen = true
    },
    handleEdit(row) {
      getCarModel(row.id).then(response => {
        this.modelForm = Object.assign(this.getModelForm(), response.data || {})
        this.modelOpen = true
      })
    },
    submitModel() {
      this.$refs.modelForm.validate(valid => {
        if (!valid) {
          return
        }
        const request = this.modelForm.id ? updateCarModel(this.modelForm) : addCarModel(this.modelForm)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.modelOpen = false
          this.getList()
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm(`确认删除车型“${row.name}”吗？`).then(() => {
        return removeCarModel(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    handleVariants(row) {
      this.currentModel = row
      this.variantOpen = true
      this.loadVariants(row.id)
    },
    handleInventory(row) {
      this.currentModel = row
      this.inventoryOpen = true
    },
    loadVariants(modelId) {
      this.variantLoading = true
      listCarVariants(modelId).then(response => {
        this.variantList = response.data || []
        this.variantLoading = false
      }).catch(() => {
        this.variantLoading = false
      })
    },
    handleAddVariant() {
      this.variantForm = this.getVariantForm()
      this.variantForm.modelId = this.currentModel.id
      this.variantForm.isDefault = this.variantList.length === 0
      this.variantFormOpen = true
    },
    handleEditVariant(row) {
      this.variantForm = {
        id: row.id,
        modelId: this.currentModel.id,
        name: row.name,
        priceYuan: this.centsNumber(row.priceCents),
        rangeKm: row.rangeKm,
        driveType: row.driveType,
        energyType: row.energyType,
        seats: row.seats,
        warrantyYears: row.warrantyYears || 0,
        warrantyScope: row.warrantyScope || '',
        isDefault: row.isDefault,
        featuresText: this.featuresToLines(row.features),
        remark: row.remark || ''
      }
      this.variantFormOpen = true
    },
    handlePackages(row) {
      this.currentVariant = row
      this.packageOpen = true
    },
    submitVariant() {
      this.$refs.variantFormRef.validate(valid => {
        if (!valid) {
          return
        }
        const payload = {
          id: this.variantForm.id,
          modelId: this.variantForm.modelId,
          name: this.variantForm.name,
          priceCents: this.yuanToCents(this.variantForm.priceYuan),
          rangeKm: this.variantForm.rangeKm,
          driveType: this.variantForm.driveType,
          energyType: this.variantForm.energyType,
          seats: this.variantForm.seats,
          warrantyYears: this.variantForm.warrantyYears,
          warrantyScope: this.variantForm.warrantyScope,
          isDefault: this.variantForm.isDefault,
          features: JSON.stringify(this.featuresToArray(this.variantForm.featuresText)),
          remark: this.variantForm.remark
        }
        const request = payload.id ? updateCarVariant(payload) : addCarVariant(payload)
        request.then(() => {
          this.$modal.msgSuccess('版本配置保存成功')
          this.variantFormOpen = false
          this.loadVariants(this.currentModel.id)
          this.getList()
        })
      })
    },
    handleDeleteVariant(row) {
      this.$modal.confirm(`确认删除版本配置“${row.name}”吗？已关联实车库存或历史订单的版本不能删除。`).then(() => {
        return removeCarVariant(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.loadVariants(this.currentModel.id)
        this.getList()
      }).catch(() => {})
    },
    centsToYuan(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return (Number(value) / 100).toFixed(2)
    },
    centsNumber(value) {
      if (value === undefined || value === null || value === '') {
        return 0
      }
      return Number((Number(value) / 100).toFixed(2))
    },
    yuanToCents(value) {
      return Math.round(Number(value || 0) * 100)
    },
    formatPriceRange(min, max) {
      if (min === undefined || min === null) {
        return '-'
      }
      if (max === undefined || max === null || Number(min) === Number(max)) {
        return `${this.centsToYuan(min)} 元`
      }
      return `${this.centsToYuan(min)} - ${this.centsToYuan(max)} 元`
    },
    formatStatus(value) {
      const item = this.statusOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    statusTagType(value) {
      if (value === 0) {
        return 'success'
      }
      if (value === 1) {
        return 'warning'
      }
      return 'info'
    },
    formatOption(value, options) {
      const item = options.find(option => option.value === value)
      return item ? item.label : '-'
    },
    featuresSummary(features) {
      const arr = this.featuresToArray(features)
      return arr.length ? arr.join(' / ') : '-'
    },
    featuresToLines(features) {
      return this.featuresToArray(features).join('\n')
    },
    featuresToArray(features) {
      if (!features) {
        return []
      }
      if (Array.isArray(features)) {
        return features.filter(Boolean)
      }
      try {
        const parsed = JSON.parse(features)
        return Array.isArray(parsed) ? parsed.filter(Boolean) : []
      } catch (e) {
        return String(features).split(/\n|,|，/).map(item => item.trim()).filter(Boolean)
      }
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
  background: linear-gradient(135deg, #eef6ff 0%, #f7fbff 58%, #ffffff 100%);
  border: 1px solid #dce8f7;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}

.page-subtitle {
  margin-top: 6px;
  color: #60758a;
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

.variant-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.variant-tip {
  color: #5f6b7a;
  font-weight: 500;
}
</style>

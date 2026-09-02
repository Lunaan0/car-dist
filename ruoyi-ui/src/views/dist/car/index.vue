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
            <el-form-item
              label="品牌"
              prop="brand"
              :class="{ 'brand-field-selected': isBrandSelected }"
            >
              <el-select
                v-model.trim="modelForm.brand"
                filterable
                remote
                allow-create
                default-first-option
                clearable
                reserve-keyword
                :remote-method="remoteSearchBrands"
                :loading="brandLoading"
                placeholder="请选择或输入品牌"
                popper-class="car-brand-select-dropdown"
                style="width: 100%"
                @visible-change="handleBrandVisibleChange"
                @clear="remoteSearchBrands('')"
              >
                <el-option v-for="item in brandOptions" :key="item" :label="item" :value="item" />
                <el-option v-if="brandLoading && brandOptions.length" key="__brand_loading__" label="加载中..." value="__brand_loading__" disabled />
                <el-option v-if="!brandHasMore && brandOptions.length" key="__brand_no_more__" label="没有更多品牌" value="__brand_no_more__" disabled />
              </el-select>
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
            <el-form-item label="封面图" prop="imagePath">
              <CarModelCoverUpload v-model="modelForm.imagePath" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="是否上架" prop="isActive">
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
        <el-table-column label="整车成本" width="120">
          <template slot-scope="scope">{{ centsToYuan(scope.row.vehicleCostCents) }} 元</template>
        </el-table-column>
        <el-table-column label="附属成本" width="180">
          <template slot-scope="scope">上牌 {{ centsToYuan(scope.row.licenseCostCents) }} / GPS {{ centsToYuan(scope.row.gpsCostCents) }}</template>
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
          <el-col :span="12"><el-form-item label="整车成本(元)"><el-input-number v-model="variantForm.vehicleCostYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="上牌成本(元)"><el-input-number v-model="variantForm.licenseCostYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="GPS成本(元)"><el-input-number v-model="variantForm.gpsCostYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="客户服务成本(元)"><el-input-number v-model="variantForm.customerServiceCostYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="保险成本(元)"><el-input-number v-model="variantForm.insuranceCostYuan" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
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
            <el-form-item label="整车参数(JSON)">
              <el-input v-model.trim="variantForm.specificationsJson" type="textarea" :rows="4" maxlength="2000" show-word-limit placeholder='仅填写数值字段，例如：{"lengthMm":4800,"widthMm":1900,"heightMm":1650,"wheelbaseMm":2900,"maxPowerKw":230}' />
              <div class="el-form-item__tip">支持：长/宽/高/轴距(mm)、整备质量(kg)、最大功率(kW)、最大扭矩(N·m)、电池容量(kWh)、快充时间(min)、0-100km/h(s)、综合油耗(L/100km)。</div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="质保范围" prop="warrantyScope">
              <el-input v-model.trim="variantForm.warrantyScope" type="textarea" :rows="3" maxlength="1000" show-word-limit placeholder="质保年限大于 0 时必填，例如：三电系统、驱动总成及整车核心部件" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="默认展示" prop="isDefault">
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
  listCarModelBrands,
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
import { requiredString, requiredSelect, amountRule, integerRangeRule, lengthRule, conditionalRequiredRule, requiredUpload, switchRequired } from '@/utils/dist-form-rules'

// S3 预签名地址默认有效 5 分钟；前端提前失效，避免使用临界过期地址。
const COVER_URL_CACHE_TTL = 45 * 1000
const coverPreviewUrlRequests = new Map()

export default {
  name: 'DistCarAdmin',
  components: { CarModelCoverUpload, CarInventoryDialog, CarSalePackageDialog },
  data() {
    return {
      loading: false,
      variantLoading: false,
      total: 0,
      carList: [],
      coverPreviewUrlCache: {},
      listRequestSeq: 0,
      variantList: [],
      modelOpen: false,
      variantOpen: false,
      variantFormOpen: false,
      inventoryOpen: false,
      packageOpen: false,
      currentModel: {},
      currentVariant: {},
      brandOptions: [],
      brandPageNum: 1,
      brandPageSize: 20,
      brandKeyword: '',
      brandLoading: false,
      brandHasMore: true,
      brandRequestSeq: 0,
      brandScrollWrap: null,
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
      // 车型表单校验：
      // - code/name/brand：必填 + 长度上限（编码 32、名称 64、品牌 32）
      // - category/status：必选
      // - imagePath：封面图必填（车型列表与前端选车依赖封面图展示）
      // - isActive：是否上架必选（Boolean，true 上架 / false 下架，必须有值）
      modelRules: {
        code: [...requiredString('车型编码', 32)],
        name: [...requiredString('车型名称', 64)],
        brand: [...requiredString('品牌', 32)],
        category: requiredSelect('车型类别'),
        status: requiredSelect('车源状态'),
        imagePath: requiredUpload('封面图'),
        isActive: [
          {
            required: true,
            validator: (rule, value, callback) => {
              // Boolean 字段：true 上架 / false 下架，仅 null/undefined 视为未选
              if (value === undefined || value === null) {
                return callback(new Error('请选择是否上架'))
              }
              callback()
            },
            trigger: 'change'
          }
        ]
      },
      // 版本表单校验：
      // - name：必填 + 长度 64
      // - priceYuan：金额校验 ≥0（允许 0 元特价车型）
      // - rangeKm：整数 ≥0
      // - seats：整数 1-127（el-input-number 已设上下限，仍做后端一致性校验）
      // - driveType/energyType：必选
      // - warrantyScope：条件必填（warrantyYears>0 时必须填写，与后端实体注释一致），最长 1000 字符
      variantRules: {
        name: [...requiredString('版本名称', 64)],
        priceYuan: amountRule('官方售价', { min: 0.01, allowZero: false }),
        rangeKm: integerRangeRule('续航里程', { min: 0, max: 32767 }),
        driveType: requiredSelect('驱动形式'),
        energyType: requiredSelect('能源类型'),
        seats: integerRangeRule('座位数', { min: 1, max: 127 }),
        // 默认展示开关：业务上必须明确（true/false），避免接口默认值丢失导致默认版本缺失
        isDefault: switchRequired('默认展示'),
        warrantyScope: [
          ...conditionalRequiredRule('质保范围', () => Number(this.variantForm.warrantyYears) > 0),
          ...lengthRule('质保范围', 1000)
        ]
      }
    }
  },
  computed: {
    modelDialogTitle() {
      return this.modelForm.id ? '编辑车型' : '新增车型'
    },
    variantDialogTitle() {
      return this.currentModel.name ? `版本配置 - ${this.currentModel.name}` : '版本配置'
    },
    // 品牌字段是否已选择值，用于区分选中/未选中的视觉样式
    isBrandSelected() {
      return !!(this.modelForm && this.modelForm.brand)
    }
  },
  created() {
    this.getList()
  },
  beforeDestroy() {
    this.unbindBrandDropdownScroll()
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
        vehicleCostYuan: undefined,
        licenseCostYuan: undefined,
        gpsCostYuan: undefined,
        customerServiceCostYuan: undefined,
        insuranceCostYuan: undefined,
        rangeKm: undefined,
        driveType: undefined,
        energyType: undefined,
        seats: undefined,
        warrantyYears: 0,
        warrantyScope: '',
        isDefault: false,
        featuresText: '',
        specificationsJson: '',
        remark: ''
      }
    },
    getList() {
      const requestSeq = ++this.listRequestSeq
      this.loading = true
      listCarModels(this.queryParams).then(response => {
        const page = response.data || {}
        this.removeExpiredCoverUrls()
        this.hydrateCoverUrls(page.records || []).then(list => {
          if (requestSeq !== this.listRequestSeq) {
            return
          }
          this.carList = list
          this.total = page.total || 0
          this.loading = false
        })
      }).catch(() => {
        if (requestSeq === this.listRequestSeq) {
          this.loading = false
        }
      })
    },
    resetBrandPagination(keyword = '') {
      this.brandOptions = []
      this.brandPageNum = 1
      this.brandKeyword = keyword || ''
      this.brandHasMore = true
      this.brandLoading = false
      this.brandRequestSeq += 1
    },
    loadBrands() {
      if (this.brandLoading || !this.brandHasMore) {
        return
      }
      const requestPage = this.brandPageNum
      const requestSeq = ++this.brandRequestSeq
      this.brandLoading = true
      listCarModelBrands({
        keyword: this.brandKeyword,
        pageNum: requestPage,
        pageSize: this.brandPageSize
      }).then(response => {
        if (requestSeq !== this.brandRequestSeq) {
          return
        }
        const page = response.data || {}
        const records = (page.records || []).filter(Boolean)
        const exists = new Set(this.brandOptions)
        const nextOptions = requestPage === 1 ? [] : this.brandOptions.slice()
        records.forEach(item => {
          if (!exists.has(item)) {
            exists.add(item)
            nextOptions.push(item)
          }
        })
        this.brandOptions = nextOptions
        const current = Number(page.current || requestPage)
        const pages = Number(page.pages || 0)
        this.brandHasMore = pages > 0 ? current < pages : records.length >= this.brandPageSize
        this.brandPageNum = requestPage + 1
        this.bindBrandDropdownScroll()
      }).finally(() => {
        if (requestSeq === this.brandRequestSeq) {
          this.brandLoading = false
        }
      })
    },
    remoteSearchBrands(keyword) {
      this.resetBrandPagination(keyword)
      this.loadBrands()
    },
    handleBrandVisibleChange(visible) {
      if (visible) {
        if (!this.brandOptions.length) {
          this.resetBrandPagination(this.brandKeyword)
          this.loadBrands()
        }
        this.bindBrandDropdownScroll()
        return
      }
      this.unbindBrandDropdownScroll()
    },
    bindBrandDropdownScroll() {
      this.$nextTick(() => {
        window.setTimeout(() => {
          const wrap = document.querySelector('.car-brand-select-dropdown .el-select-dropdown__wrap')
          if (!wrap || wrap === this.brandScrollWrap) {
            return
          }
          this.unbindBrandDropdownScroll()
          this.brandScrollWrap = wrap
          wrap.addEventListener('scroll', this.handleBrandDropdownScroll)
        }, 0)
      })
    },
    unbindBrandDropdownScroll() {
      if (this.brandScrollWrap) {
        this.brandScrollWrap.removeEventListener('scroll', this.handleBrandDropdownScroll)
        this.brandScrollWrap = null
      }
    },
    handleBrandDropdownScroll(event) {
      const target = event.target
      if (target.scrollTop + target.clientHeight >= target.scrollHeight - 24) {
        this.loadBrands()
      }
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    getCachedCoverUrl(objectKey) {
      const cacheItem = this.coverPreviewUrlCache[objectKey]
      if (cacheItem && cacheItem.expiresAt > Date.now()) {
        return cacheItem.url
      }
      if (cacheItem) {
        this.$delete(this.coverPreviewUrlCache, objectKey)
      }
      return ''
    },
    removeExpiredCoverUrls() {
      const now = Date.now()
      Object.keys(this.coverPreviewUrlCache).forEach(objectKey => {
        if (this.coverPreviewUrlCache[objectKey].expiresAt <= now) {
          this.$delete(this.coverPreviewUrlCache, objectKey)
        }
      })
    },
    resolveCoverUrl(objectKey) {
      const pendingRequest = coverPreviewUrlRequests.get(objectKey)
      if (pendingRequest) {
        return pendingRequest
      }
      const request = presignCarModelCover(objectKey)
        .then(response => {
          const coverUrl = response.data || ''
          if (coverUrl) {
            this.$set(this.coverPreviewUrlCache, objectKey, {
              url: coverUrl,
              expiresAt: Date.now() + COVER_URL_CACHE_TTL
            })
          }
          return coverUrl
        })
        .finally(() => {
          coverPreviewUrlRequests.delete(objectKey)
        })
      coverPreviewUrlRequests.set(objectKey, request)
      return request
    },
    hydrateCoverUrls(records) {
      return Promise.all(records.map(item => {
        if (!item.imagePath) {
          return Object.assign({}, item, { coverUrl: '' })
        }
        // 兼容旧的 car-model/yyyy/... 对象键和新的 car-model/cover/yyyy/... 对象键；
        // 两者都属于车型照片目录，需要按需获取预签名地址。
        if (!item.imagePath.startsWith('car-model/')) {
          return Object.assign({}, item, { coverUrl: item.imagePath })
        }
        const cachedCoverUrl = this.getCachedCoverUrl(item.imagePath)
        if (cachedCoverUrl) {
          return Object.assign({}, item, { coverUrl: cachedCoverUrl })
        }
        return this.resolveCoverUrl(item.imagePath)
          .then(coverUrl => Object.assign({}, item, { coverUrl }))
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
      this.resetBrandPagination('')
      this.modelOpen = true
    },
    handleEdit(row) {
      getCarModel(row.id).then(response => {
        this.modelForm = Object.assign(this.getModelForm(), response.data || {})
        this.resetBrandPagination('')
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
        vehicleCostYuan: this.centsOptionalNumber(row.vehicleCostCents),
        licenseCostYuan: this.centsOptionalNumber(row.licenseCostCents),
        gpsCostYuan: this.centsOptionalNumber(row.gpsCostCents),
        customerServiceCostYuan: this.centsOptionalNumber(row.customerServiceCostCents),
        insuranceCostYuan: this.centsOptionalNumber(row.insuranceCostCents),
        rangeKm: row.rangeKm,
        driveType: row.driveType,
        energyType: row.energyType,
        seats: row.seats,
        warrantyYears: row.warrantyYears || 0,
        warrantyScope: row.warrantyScope || '',
        isDefault: row.isDefault,
        featuresText: this.featuresToLines(row.features),
        specificationsJson: row.specificationsJson || '',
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
          vehicleCostCents: this.yuanToOptionalCents(this.variantForm.vehicleCostYuan),
          licenseCostCents: this.yuanToOptionalCents(this.variantForm.licenseCostYuan),
          gpsCostCents: this.yuanToOptionalCents(this.variantForm.gpsCostYuan),
          customerServiceCostCents: this.yuanToOptionalCents(this.variantForm.customerServiceCostYuan),
          insuranceCostCents: this.yuanToOptionalCents(this.variantForm.insuranceCostYuan),
          rangeKm: this.variantForm.rangeKm,
          driveType: this.variantForm.driveType,
          energyType: this.variantForm.energyType,
          seats: this.variantForm.seats,
          warrantyYears: this.variantForm.warrantyYears,
          warrantyScope: this.variantForm.warrantyScope,
          isDefault: this.variantForm.isDefault,
          features: JSON.stringify(this.featuresToArray(this.variantForm.featuresText)),
          specificationsJson: this.variantForm.specificationsJson,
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
    centsOptionalNumber(value) {
      return value === undefined || value === null || value === '' ? undefined : this.centsNumber(value)
    },
    yuanToCents(value) {
      return Math.round(Number(value || 0) * 100)
    },
    yuanToOptionalCents(value) {
      return value === undefined || value === null || value === '' ? null : this.yuanToCents(value)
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

/* 品牌字段选中状态高亮：浅蓝背景 + 主题色边框 + 加粗文字，与未选中状态形成明显视觉差异 */
.brand-field-selected ::v-deep .el-input__inner {
  background-color: #f0f7ff;
  border-color: #409eff;
  font-weight: 500;
  color: #303133;
}

/* 品牌下拉面板自定义样式 */
.car-brand-select-dropdown .el-select-dropdown__item {
  font-size: 14px;
}

.car-brand-select-dropdown .el-select-dropdown__item.is-disabled {
  color: #a8abb2;
  font-style: italic;
}
</style>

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

    <el-dialog :title="modelDialogTitle" :visible.sync="modelOpen" width="760px" custom-class="model-form-dialog" append-to-body>
      <el-form ref="modelForm" :model="modelForm" :rules="modelRules" label-width="100px">
        <el-row class="model-form-grid" :gutter="16">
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
              <CarModelCoverUpload v-model="modelForm.imagePath" :original-path.sync="modelForm.originalImagePath" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="详情图">
              <CarModelDetailImagesUpload v-model="modelForm.detailImages" />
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
        <el-table-column label="展示图片" width="100">
          <template slot-scope="scope">
            <el-tag size="small" :type="scope.row.imagePath ? 'success' : 'info'">{{ scope.row.imagePath ? '已设置' : '使用车型图' }}</el-tag>
          </template>
        </el-table-column>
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

    <el-dialog :title="variantForm.id ? '编辑版本配置' : '新增版本配置'" :visible.sync="variantFormOpen" width="860px" custom-class="variant-form-dialog" append-to-body>
      <el-form ref="variantFormRef" :model="variantForm" :rules="variantRules" label-width="120px">
        <el-row class="variant-form-grid" :gutter="16">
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
              <el-input-number v-model="variantForm.warrantyYears" :min="0" :max="20" :precision="0" controls-position="right" style="width: 100%" @change="handleWarrantyYearsChange" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="亮点配置">
              <div class="tag-editor">
                <div class="tag-editor-list">
                  <el-tag v-for="item in variantForm.featureTags" :key="item" closable size="small" @close="removeFeatureTag(item)">{{ item }}</el-tag>
                  <el-input v-model.trim="variantForm.featureInput" class="tag-editor-input" size="small" placeholder="输入亮点后按 Enter" @keyup.enter.native.prevent="addFeatureTag" />
                  <el-button type="text" size="mini" @click="addFeatureTag">添加</el-button>
                </div>
                <div class="form-tip">每个亮点单独确认，最多 20 项，重复内容会自动忽略。</div>
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="整车参数">
              <div class="spec-editor">
                <div v-for="(item, index) in variantForm.specificationRows" :key="item.id" class="spec-row">
                  <el-input v-if="item.isCustom" v-model.trim="item.customName" class="spec-key spec-custom-key" maxlength="64" placeholder="自定义参数名称" />
                  <el-select v-else v-model="item.key" filterable placeholder="参数名称" class="spec-key" @change="handleSpecificationKeyChange(item)">
                    <el-option v-if="item.key && !specificationOptions.some(option => option.key === item.key)" :label="item.key + '（历史字段）'" :value="item.key" disabled />
                    <el-option v-for="option in specificationOptions" :key="option.key" :label="option.label" :value="option.key" :disabled="isSpecificationKeyUsed(option.key, index)" />
                    <el-option label="自定义参数" value="__custom__" />
                  </el-select>
                  <el-input v-model.trim="item.value" class="spec-value" :placeholder="item.isCustom ? '请输入参数内容' : '请输入非负数值'" />
                  <el-input v-if="item.isCustom" v-model.trim="item.unit" class="spec-unit-custom" maxlength="16" placeholder="单位" />
                  <el-select v-else v-model="item.unit" class="spec-unit-select" placeholder="单位" @change="convertSpecificationUnit(item, $event)">
                    <el-option v-for="unit in specificationUnitOptions(item.key)" :key="unit.value" :label="unit.label" :value="unit.value" />
                  </el-select>
                  <el-button v-if="item.isCustom" type="text" class="spec-switch" @click="resetCustomSpecificationRow(item)">标准</el-button>
                  <el-button type="text" class="spec-remove" :disabled="variantForm.specificationRows.length === 1" @click="removeSpecificationRow(index)">删除</el-button>
                </div>
                <el-button type="primary" plain size="mini" icon="el-icon-plus" @click="addSpecificationRow">新增参数</el-button>
                <div class="form-tip">标准参数会按统一单位保存；选择“自定义参数”后可填写名称、内容和单位。空行不会提交。</div>
              </div>
            </el-form-item>
          </el-col>
          <el-col v-if="hasWarranty" :span="24">
            <el-form-item label="质保范围" prop="warrantyScope">
              <div class="tag-editor warranty-editor">
                <div class="common-scope-list">
                  <el-button v-for="item in warrantyScopeOptions" :key="item" size="mini" plain :type="isWarrantyScopeSelected(item) ? 'primary' : ''" @click="toggleWarrantyScope(item)">{{ item }}</el-button>
                </div>
                <div class="tag-editor-list">
                  <el-tag v-for="item in variantForm.warrantyTags" :key="item" closable size="small" @close="removeWarrantyTag(item)">{{ item }}</el-tag>
                  <el-input v-model.trim="variantForm.warrantyInput" class="tag-editor-input" size="small" placeholder="输入自定义范围后按 Enter" @keyup.enter.native.prevent="addWarrantyTag" />
                  <el-button type="text" size="mini" @click="addWarrantyTag">添加</el-button>
                </div>
                <div class="form-tip">质保年限大于 0 年时至少选择或添加一项范围。</div>
              </div>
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
          <el-col :span="24">
            <el-form-item label="版本展示图">
              <CarModelCoverUpload v-model="variantForm.imagePath" :original-path.sync="variantForm.originalImagePath" label="版本展示图" />
              <div class="form-tip">选填；未设置时 App 使用车型封面图。</div>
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
import CarModelDetailImagesUpload from './CarModelDetailImagesUpload'
import CarInventoryDialog from './CarInventoryDialog'
import CarSalePackageDialog from './CarSalePackageDialog'
import { requiredString, requiredSelect, amountRule, integerRangeRule, lengthRule, conditionalRequiredRule, requiredUpload, switchRequired } from '@/utils/dist-form-rules'

// S3 预签名地址默认有效 5 分钟；前端提前失效，避免使用临界过期地址。
const COVER_URL_CACHE_TTL = 45 * 1000
const coverPreviewUrlRequests = new Map()

export default {
  name: 'DistCarAdmin',
  components: { CarModelCoverUpload, CarModelDetailImagesUpload, CarInventoryDialog, CarSalePackageDialog },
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
      specificationOptions: [
        { key: 'lengthMm', label: '车身长度', unit: 'mm', units: [{ value: 'mm', label: 'mm', factor: 1 }, { value: 'cm', label: 'cm', factor: 10 }, { value: 'm', label: 'm', factor: 1000 }] },
        { key: 'widthMm', label: '车身宽度', unit: 'mm', units: [{ value: 'mm', label: 'mm', factor: 1 }, { value: 'cm', label: 'cm', factor: 10 }, { value: 'm', label: 'm', factor: 1000 }] },
        { key: 'heightMm', label: '车身高度', unit: 'mm', units: [{ value: 'mm', label: 'mm', factor: 1 }, { value: 'cm', label: 'cm', factor: 10 }, { value: 'm', label: 'm', factor: 1000 }] },
        { key: 'wheelbaseMm', label: '轴距', unit: 'mm', units: [{ value: 'mm', label: 'mm', factor: 1 }, { value: 'cm', label: 'cm', factor: 10 }, { value: 'm', label: 'm', factor: 1000 }] },
        { key: 'curbWeightKg', label: '整备质量', unit: 'kg', units: [{ value: 'kg', label: 'kg', factor: 1 }, { value: 't', label: 't', factor: 1000 }] },
        { key: 'maxPowerKw', label: '最大功率', unit: 'kW', units: [{ value: 'kW', label: 'kW', factor: 1 }, { value: 'PS', label: 'PS', factor: 0.73549875 }, { value: 'hp', label: 'hp', factor: 0.745699872 }] },
        { key: 'maxTorqueNm', label: '最大扭矩', unit: 'N·m', units: [{ value: 'N·m', label: 'N·m', factor: 1 }, { value: 'kgf·m', label: 'kgf·m', factor: 9.80665 }] },
        { key: 'batteryCapacityKwh', label: '电池容量', unit: 'kWh', units: [{ value: 'kWh', label: 'kWh', factor: 1 }, { value: 'Wh', label: 'Wh', factor: 0.001 }] },
        { key: 'fastChargeMinutes', label: '快充时间', unit: 'min', units: [{ value: 'min', label: 'min', factor: 1 }, { value: 'h', label: 'h', factor: 60 }] },
        { key: 'zeroToHundredSeconds', label: '0-100km/h 加速时间', unit: 's', units: [{ value: 's', label: 's', factor: 1 }] },
        { key: 'fuelConsumptionLPer100Km', label: '综合油耗', unit: 'L/100km', units: [{ value: 'L/100km', label: 'L/100km', factor: 1 }, { value: 'km/L', label: 'km/L', inverse: true }] }
      ],
      warrantyScopeOptions: ['三电系统', '驱动总成', '发动机', '变速箱', '底盘', '整车核心部件'],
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
          ...conditionalRequiredRule('质保范围', () => Number(this.variantForm.warrantyYears) > 0 && !(this.variantForm.warrantyTags || []).length),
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
    },
    hasWarranty() {
      return Number(this.variantForm && this.variantForm.warrantyYears) > 0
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
        originalImagePath: '',
        // 详情图对象键数组，保存时由后端拼接为逗号分隔字符串
        detailImages: [],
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
        imagePath: '',
        originalImagePath: '',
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
        featureTags: [],
        featureInput: '',
        warrantyTags: [],
        warrantyInput: '',
        specificationRows: [{ id: 1, key: '', value: '', unit: '', isCustom: false, customName: '' }],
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
        // 历史数据无详情图时后端可能返回 null，组件需要数组
        if (!Array.isArray(this.modelForm.detailImages)) {
          this.modelForm.detailImages = []
        }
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
      this.variantForm.specificationRows = [{ id: Date.now(), key: '', value: '', unit: '', isCustom: false, customName: '' }]
      this.variantFormOpen = true
    },
    handleEditVariant(row) {
      const specificationRows = this.specificationsToRows(row.specificationsJson)
      const hasInvalidSpecifications = specificationRows.some(item => item.key && !this.specificationOptions.some(option => option.key === item.key))
      if (hasInvalidSpecifications) {
        this.$message.warning('该版本包含历史整车参数字段，请先清理后再保存')
      }
      this.variantForm = {
        id: row.id,
        modelId: this.currentModel.id,
        name: row.name,
        imagePath: row.imagePath || '',
        originalImagePath: row.originalImagePath || '',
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
        featureTags: this.featuresToArray(row.features),
        featureInput: '',
        warrantyTags: this.warrantyToArray(row.warrantyScope),
        warrantyInput: '',
        specificationRows,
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
        const activeRows = this.variantForm.specificationRows.filter(item => item.isCustom
          ? String(item.customName || '').trim() || String(item.value || '').trim() || String(item.unit || '').trim()
          : item.key || String(item.value || '').trim())
        const keys = activeRows.map(item => item.isCustom ? String(item.customName || '').trim() : item.key).filter(Boolean)
        if (activeRows.some(item => !item.isCustom && !this.specificationOptions.some(option => option.key === item.key))) {
          this.$message.error('整车参数包含不支持的历史字段，请更换参数名称')
          return
        }
        if (new Set(keys).size !== keys.length) {
          this.$message.error('整车参数名称不能重复')
          return
        }
        if (activeRows.some(item => item.isCustom
          ? !String(item.customName || '').trim() || !String(item.value || '').trim() || !String(item.unit || '').trim()
          : !item.key || Number.isNaN(Number(item.value)) || Number(item.value) < 0)) {
          this.$message.error('请完善整车参数名称、内容和单位')
          return
        }
        const payload = {
          id: this.variantForm.id,
          modelId: this.variantForm.modelId,
          name: this.variantForm.name,
          imagePath: this.variantForm.imagePath || null,
          originalImagePath: this.variantForm.originalImagePath || null,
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
          warrantyScope: this.hasWarranty ? this.variantForm.warrantyTags.join('\n') : null,
          isDefault: this.variantForm.isDefault,
          features: JSON.stringify(this.variantForm.featureTags),
          specificationsJson: this.rowsToSpecificationsJson(),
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
    addFeatureTag() {
      const value = String(this.variantForm.featureInput || '').trim()
      if (value && !this.variantForm.featureTags.includes(value) && this.variantForm.featureTags.length < 20) {
        this.variantForm.featureTags.push(value)
      }
      this.variantForm.featureInput = ''
    },
    removeFeatureTag(value) {
      this.variantForm.featureTags = this.variantForm.featureTags.filter(item => item !== value)
    },
    warrantyToArray(value) {
      return String(value || '').split(/\n|,|，/).map(item => item.trim()).filter(Boolean).filter((item, index, list) => list.indexOf(item) === index)
    },
    addWarrantyTag() {
      const value = String(this.variantForm.warrantyInput || '').trim()
      if (value && !this.variantForm.warrantyTags.includes(value)) {
        this.variantForm.warrantyTags.push(value)
      }
      this.variantForm.warrantyInput = ''
    },
    removeWarrantyTag(value) {
      this.variantForm.warrantyTags = this.variantForm.warrantyTags.filter(item => item !== value)
    },
    isWarrantyScopeSelected(value) {
      return this.variantForm.warrantyTags.includes(value)
    },
    toggleWarrantyScope(value) {
      if (this.isWarrantyScopeSelected(value)) {
        this.removeWarrantyTag(value)
      } else {
        this.variantForm.warrantyTags.push(value)
      }
    },
    handleWarrantyYearsChange(value) {
      if (Number(value) <= 0) {
        this.variantForm.warrantyTags = []
        this.variantForm.warrantyInput = ''
        this.$nextTick(() => {
          if (this.$refs.variantFormRef) {
            this.$refs.variantFormRef.clearValidate('warrantyScope')
          }
        })
      }
    },
    specificationsToRows(value) {
      let parsed = {}
      try { parsed = value ? JSON.parse(value) : {} } catch (e) { parsed = {} }
      const rows = Object.keys(parsed).map((key, index) => {
        const item = parsed[key]
        if (item && typeof item === 'object' && !Array.isArray(item) && Object.prototype.hasOwnProperty.call(item, 'value')) {
          return { id: `${key}-${index}`, key: '__custom__', customName: key, value: item.value, unit: item.unit || '', isCustom: true, lastUnit: item.unit || '' }
        }
        const unit = this.specificationDefaultUnit(key)
        return { id: `${key}-${index}`, key, value: item, unit, isCustom: false, customName: '', lastUnit: unit }
      })
      return rows.length ? rows : [{ id: Date.now(), key: '', value: '', unit: '', isCustom: false, customName: '' }]
    },
    rowsToSpecificationsJson() {
      const result = {}
      this.variantForm.specificationRows.forEach(item => {
        const key = item.isCustom ? String(item.customName || '').trim() : String(item.key || '').trim()
        const value = String(item.value === undefined || item.value === null ? '' : item.value).trim()
        if (item.isCustom) {
          if (key && value !== '' && String(item.unit || '').trim()) {
            result[key] = { value, unit: String(item.unit).trim() }
          }
        } else if (key && value !== '') {
          result[key] = this.specificationToBaseValue(key, item.unit, Number(value))
        }
      })
      return Object.keys(result).length ? JSON.stringify(result) : null
    },
    addSpecificationRow() {
      this.variantForm.specificationRows.push({ id: Date.now() + this.variantForm.specificationRows.length, key: '', value: '', unit: '', isCustom: false, customName: '' })
    },
    removeSpecificationRow(index) {
      if (this.variantForm.specificationRows.length > 1) this.variantForm.specificationRows.splice(index, 1)
    },
    isSpecificationKeyUsed(key, currentIndex) {
      return this.variantForm.specificationRows.some((item, index) => index !== currentIndex && !item.isCustom && item.key === key)
    },
    validateSpecificationKeys() {
      const duplicate = this.variantForm.specificationRows.some((item, index, rows) => {
        const name = item.isCustom ? String(item.customName || '').trim() : item.key
        return name && rows.findIndex(other => (other.isCustom ? String(other.customName || '').trim() : other.key) === name) !== index
      })
      if (duplicate) this.$message.warning('整车参数名称不能重复')
    },
    specificationOption(key) {
      return this.specificationOptions.find(option => option.key === key)
    },
    specificationDefaultUnit(key) {
      const item = this.specificationOption(key)
      return item ? item.unit : ''
    },
    specificationUnitOptions(key) {
      const item = this.specificationOption(key)
      return item ? item.units : []
    },
    handleSpecificationKeyChange(row) {
      if (row.key === '__custom__') {
        row.isCustom = true
        row.customName = ''
        row.value = ''
        row.unit = ''
        row.lastUnit = ''
        return
      }
      row.isCustom = false
      row.customName = ''
      row.unit = this.specificationDefaultUnit(row.key)
      row.lastUnit = row.unit
      row.value = ''
      this.validateSpecificationKeys()
    },
    resetCustomSpecificationRow(row) {
      row.isCustom = false
      row.key = ''
      row.customName = ''
      row.value = ''
      row.unit = ''
      row.lastUnit = ''
    },
    convertSpecificationUnit(row, nextUnit) {
      const previousUnit = row.lastUnit || this.specificationDefaultUnit(row.key)
      const value = Number(row.value)
      if (row.value !== '' && Number.isFinite(value) && previousUnit && nextUnit && previousUnit !== nextUnit) {
        const baseValue = this.specificationToBaseValue(row.key, previousUnit, value)
        row.value = this.specificationFromBaseValue(row.key, nextUnit, baseValue)
      }
      row.lastUnit = nextUnit
    },
    specificationToBaseValue(key, unit, value) {
      const option = this.specificationOption(key)
      const unitMeta = option && option.units.find(item => item.value === unit)
      if (!unitMeta) return value
      return unitMeta.inverse ? (value === 0 ? 0 : 100 / value) : value * unitMeta.factor
    },
    specificationFromBaseValue(key, unit, value) {
      const option = this.specificationOption(key)
      const unitMeta = option && option.units.find(item => item.value === unit)
      if (!unitMeta) return value
      const result = unitMeta.inverse ? (value === 0 ? 0 : 100 / value) : value / unitMeta.factor
      return Number(result.toFixed(6))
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

.tag-editor-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-height: 36px;
  padding: 6px 8px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
}

.tag-editor-input {
  flex: 1;
  min-width: 180px;
}

.tag-editor-input ::v-deep .el-input__inner {
  border: 0;
  padding: 0 4px;
}

.form-tip {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
}

.common-scope-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.spec-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.spec-key { width: 220px; }
.spec-custom-key { width: 220px; }
.spec-value { flex: 1; }
.spec-unit-select { width: 112px; }
.spec-unit-custom { width: 112px; }
.spec-switch { width: 34px; }
.spec-remove { width: 42px; }

@media (max-width: 900px) {
  .spec-key { width: 170px; }
  .spec-custom-key { width: 170px; }
  .spec-unit-select { width: 92px; }
  .spec-unit-custom { width: 92px; }
}
</style>

<style>
/* 新增/编辑车型弹窗使用固定两列布局，避免品牌输入状态变化影响后续字段的自动换行。 */
.model-form-dialog .model-form-grid {
  display: grid;
  direction: ltr;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 16px;
  margin-left: 0;
  margin-right: 0;
}

.model-form-dialog .model-form-grid > .el-col {
  float: none !important;
  display: block !important;
  width: auto !important;
  min-width: 0;
  padding-left: 0 !important;
  padding-right: 0 !important;
}

.model-form-dialog .model-form-grid > .el-col.el-col-24 {
  grid-column: 1 / -1;
}

/* 固定车型基础字段的左右列，避免弹窗继承外层文字方向后出现列顺序翻转。 */
.model-form-dialog .model-form-grid > .el-col:nth-child(odd):nth-child(-n+6) {
  grid-column: 1 !important;
}

.model-form-dialog .model-form-grid > .el-col:nth-child(even):nth-child(-n+6) {
  grid-column: 2 !important;
}

@media (max-width: 768px) {
  .model-form-dialog .model-form-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .model-form-dialog .model-form-grid > .el-col.el-col-12,
  .model-form-dialog .model-form-grid > .el-col.el-col-24 {
    grid-column: 1 !important;
  }
}

/* 版本配置弹窗 append-to-body 后不带当前组件的 scoped 属性，必须使用弹窗级全局规则。
 * 通过 Grid 固定每个字段所在的列，彻底覆盖 Element UI el-col 的 float 布局。 */
.variant-form-dialog .variant-form-grid {
  display: grid;
  direction: ltr !important;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  grid-auto-flow: row;
  column-gap: 16px;
  margin-left: 0;
  margin-right: 0;
}

.variant-form-dialog .variant-form-grid > .el-col {
  float: none !important;
  display: block !important;
  width: auto !important;
  min-width: 0;
  padding-left: 0 !important;
  padding-right: 0 !important;
  vertical-align: initial;
}

.variant-form-dialog,
.variant-form-dialog .el-dialog,
.variant-form-dialog .el-dialog__body,
.variant-form-dialog .el-form {
  direction: ltr !important;
}

.variant-form-dialog .variant-form-grid > .el-col.el-col-24 {
  grid-column: 1 / -1;
}

/* 明确指定前 12 个元信息字段的位置，避免历史主题样式或 el-col 扩展规则改变自动放置顺序。 */
.variant-form-dialog .variant-form-grid > .el-col:nth-child(odd):nth-child(-n+11) {
  grid-column: 1 !important;
}

.variant-form-dialog .variant-form-grid > .el-col:nth-child(even):nth-child(-n+12) {
  grid-column: 2 !important;
}

.variant-form-dialog .variant-form-grid > .el-col:nth-child(n+13) {
  grid-column: 1 / -1 !important;
}

.variant-form-dialog .variant-form-grid .el-form-item {
  position: relative;
  margin-bottom: 28px;
}

.variant-form-dialog .variant-form-grid .el-form-item__error {
  position: absolute;
  top: 100%;
  left: 0;
  padding-top: 2px;
  line-height: 18px;
}

.variant-form-dialog .variant-form-grid .el-form-item__label {
  white-space: nowrap;
}

.variant-form-dialog .el-dialog__body {
  max-height: calc(100vh - 190px);
  overflow-y: auto;
  padding: 20px 24px 8px;
}

@media (max-width: 768px) {
  .variant-form-dialog .variant-form-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .variant-form-dialog .variant-form-grid > .el-col.el-col-12,
  .variant-form-dialog .variant-form-grid > .el-col.el-col-24 {
    grid-column: 1;
  }
}
</style>

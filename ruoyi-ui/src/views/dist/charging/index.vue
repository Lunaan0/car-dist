<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">充电服务管理</div>
        <div class="page-subtitle">统一维护点位、收费标准与设备状态，直接支撑前端充电站查询与下单能力。</div>
      </div>
      <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAddStation" v-hasPermi="['dist:charging:add']">新增站点</el-button>
    </div>

    <div class="summary-grid">
      <div class="summary-card">
        <div class="summary-label">当前列表站点</div>
        <div class="summary-value">{{ stationList.length }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">可用充电桩</div>
        <div class="summary-value">{{ summaryAvailablePiles }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">停用站点</div>
        <div class="summary-value">{{ summaryDisabledStations }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">平均服务费（元/度）</div>
        <div class="summary-value">{{ summaryServiceFeeByMode(0) }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">平均服务费（元/时）</div>
        <div class="summary-value">{{ summaryServiceFeeByMode(1) }}</div>
      </div>
    </div>

    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="88px" class="filter-form">
      <el-form-item label="站点名称">
        <el-input v-model="queryParams.stationName" placeholder="请输入站点名称" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="站点编号">
        <el-input v-model="queryParams.stationCode" placeholder="请输入站点编号" clearable @keyup.enter.native="handleQuery" />
      </el-form-item>
      <el-form-item label="运营类型">
        <el-select v-model="queryParams.operatorType" placeholder="全部" clearable>
          <el-option v-for="item in operatorOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="城市">
        <el-input v-model="queryParams.city" placeholder="请输入城市" clearable @keyup.enter.native="handleQuery" />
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

    <el-table v-loading="loading" :data="stationList" border>
      <el-table-column label="站点图片" width="110" align="center">
        <template slot-scope="scope">
          <el-image v-if="scope.row.imageUrl" :src="scope.row.imageUrl" fit="cover" class="thumb" :preview-src-list="[scope.row.imageUrl]" />
          <div v-else class="thumb-placeholder">暂无图片</div>
        </template>
      </el-table-column>
      <el-table-column label="站点名称" prop="stationName" min-width="180" show-overflow-tooltip />
      <el-table-column label="站点编号" prop="stationCode" min-width="150" />
      <el-table-column label="运营类型" width="110">
        <template slot-scope="scope">{{ formatOperator(scope.row.operatorType) }}</template>
      </el-table-column>
      <el-table-column label="城市" min-width="120">
        <template slot-scope="scope">{{ [scope.row.province, scope.row.city, scope.row.district].filter(Boolean).join(' / ') || '-' }}</template>
      </el-table-column>
      <el-table-column label="收费标准" min-width="220">
        <template slot-scope="scope">
          <div>电费 {{ decimal(scope.row.electricityFee) }} / {{ billingUnit(scope.row.electricityFeeBillingMode) }}</div>
          <div>服务费 {{ decimal(scope.row.serviceFee) }} / {{ billingUnit(scope.row.serviceFeeBillingMode) }}</div>
          <div>停车费 {{ decimal(scope.row.parkingFee) }} / 小时</div>
        </template>
      </el-table-column>
      <el-table-column label="直接成本" min-width="220">
        <template slot-scope="scope">
          <div>电费 {{ decimal(scope.row.electricityCost) }} / {{ billingUnit(scope.row.electricityFeeBillingMode) }}</div>
          <div>服务费 {{ decimal(scope.row.serviceCost) }} / {{ billingUnit(scope.row.serviceFeeBillingMode) }}</div>
          <div>停车费 {{ decimal(scope.row.parkingCost) }} / 小时</div>
        </template>
      </el-table-column>
      <el-table-column label="桩数" width="110">
        <template slot-scope="scope">{{ scope.row.availablePiles || 0 }} / {{ scope.row.totalPiles || 0 }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template slot-scope="scope">
          <el-tag size="small" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handlePiles(scope.row)" v-hasPermi="['dist:charging:query']">充电桩</el-button>
          <el-button size="mini" type="text" @click="handleEditStation(scope.row)" v-hasPermi="['dist:charging:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDeleteStation(scope.row)" v-hasPermi="['dist:charging:remove']">删除</el-button>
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

    <el-dialog :title="stationForm.id ? '编辑站点' : '新增站点'" :visible.sync="stationOpen" width="860px" append-to-body>
      <el-form ref="stationFormRef" :model="stationForm" :rules="stationRules" label-width="110px">
        <el-row :gutter="16" class="station-basic-fields">
          <el-col :span="12">
            <el-form-item label="站点名称" prop="stationName">
              <el-input v-model="stationForm.stationName" maxlength="64" show-word-limit placeholder="请输入站点名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="站点编号" prop="stationCode">
              <el-input v-model="stationForm.stationCode" maxlength="64" show-word-limit placeholder="请输入站点编号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="运营类型" prop="operatorType">
              <el-select v-model="stationForm.operatorType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in operatorOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="营业时间" prop="businessHours">
              <div class="business-hours-editor">
                <el-time-picker
                  v-model="stationForm.businessHoursRange"
                  is-range
                  range-separator="至"
                  start-placeholder="开始时间"
                  end-placeholder="结束时间"
                  format="HH:mm"
                  value-format="HH:mm"
                  :disabled="stationForm.is24Hours"
                  @change="syncStationBusinessHours"
                />
                <el-checkbox v-model="stationForm.is24Hours" @change="syncStationBusinessHours">24小时营业</el-checkbox>
                <span v-if="stationForm.businessHours && !stationForm.is24Hours && !stationForm.businessHoursRange" class="business-hours-legacy">
                  当前保存值：{{ stationForm.businessHours }}
                </span>
              </div>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="24">
            <el-form-item label="所在地区" prop="regionPath">
              <el-cascader
                v-model="stationForm.regionPath"
                :options="regionOptions"
                :props="regionProps"
                style="width: 100%"
                clearable
                filterable
                placeholder="请依次选择省份、市、区县"
                @change="handleStationRegionChange"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="详细地址" prop="address">
              <el-input v-model="stationForm.address" maxlength="200" show-word-limit placeholder="请输入详细地址" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="评分">
              <el-input-number v-model="stationForm.rating" :min="0" :max="5" :precision="1" :step="0.1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16" class="billing-mode-row">
          <el-col :span="24">
            <el-form-item label="电费计费方式" prop="electricityFeeBillingMode">
              <el-radio-group v-model="stationForm.electricityFeeBillingMode">
                <el-radio :label="0">按度计费（元/度）</el-radio>
                <el-radio :label="1">按时计费（元/时）</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="服务费计费方式" prop="serviceFeeBillingMode">
              <el-radio-group v-model="stationForm.serviceFeeBillingMode">
                <el-radio :label="0">按度计费（元/度）</el-radio>
                <el-radio :label="1">按时计费（元/时）</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item :label="`电费(元/${billingUnit(stationForm.electricityFeeBillingMode)})`" prop="electricityFee">
              <el-input-number v-model="stationForm.electricityFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item :label="`服务费(元/${billingUnit(stationForm.serviceFeeBillingMode)})`" prop="serviceFee">
              <el-input-number v-model="stationForm.serviceFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="停车费(元/时)" prop="parkingFee">
              <el-input-number v-model="stationForm.parkingFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8"><el-form-item :label="`电费成本(元/${billingUnit(stationForm.electricityFeeBillingMode)})`"><el-input-number v-model="stationForm.electricityCost" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item :label="`服务费成本(元/${billingUnit(stationForm.serviceFeeBillingMode)})`"><el-input-number v-model="stationForm.serviceCost" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="停车费成本(元/时)"><el-input-number v-model="stationForm.parkingCost" :min="0" :precision="2" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24">
            <el-form-item label="站点图片">
              <ImageUpload v-model="stationForm.imageUrl" :limit="1" :file-size="5" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="stationForm.status">
                <el-radio label="0">启用</el-radio>
                <el-radio label="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="站点标签">
              <div class="feature-tag-editor" @click="focusStationTagInput">
                <el-tag
                  v-for="tag in stationTagValues"
                  :key="tag"
                  closable
                  disable-transitions
                  @close="removeStationTag(tag)"
                >{{ tag }}</el-tag>
                <el-input
                  ref="stationTagInput"
                  v-model="stationTagInput"
                  class="feature-tag-input"
                  placeholder="输入标签后按回车"
                  @keyup.enter.native.stop.prevent="addStationTags"
                  @blur="addStationTags"
                />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="运营备注">
              <el-input v-model="stationForm.remark" type="textarea" :rows="3" placeholder="记录合作方式、场地说明、特殊收费策略等" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitStation">确定</el-button>
        <el-button @click="stationOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="pileDialogTitle" :visible.sync="pileOpen" width="980px" append-to-body>
      <div class="pile-toolbar">
        <div class="pile-hint">站点：{{ currentStation.stationName || '-' }}</div>
        <el-button type="primary" size="small" icon="el-icon-plus" @click="handleAddPile" v-hasPermi="['dist:charging:add']">新增充电桩</el-button>
      </div>

      <el-table v-loading="pileLoading" :data="pileList" border>
        <el-table-column label="桩编号" prop="pileNo" width="120" />
        <el-table-column label="桩名称" prop="pileName" min-width="150" show-overflow-tooltip />
        <el-table-column label="类型" width="110">
          <template slot-scope="scope">{{ chargeTypeLabel(scope.row.chargeType) }}</template>
        </el-table-column>
        <el-table-column label="电流" width="110">
          <template slot-scope="scope">{{ currentTypeLabel(scope.row.currentType) }}</template>
        </el-table-column>
        <el-table-column label="接口" min-width="120">
          <template slot-scope="scope">{{ interfaceTypeLabel(scope.row.interfaceTypeCode) }}</template>
        </el-table-column>
        <el-table-column label="功率" width="100">
          <template slot-scope="scope">{{ scope.row.powerKw || '-' }} kW</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <el-tag size="small" :type="pileStatusType(scope.row.status)">{{ pileStatusLabel(scope.row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200">
          <template slot-scope="scope">
            <el-button size="mini" type="text" @click="handleRealtime(scope.row)" v-hasPermi="['dist:charging:edit']">实时数据</el-button>
            <el-button size="mini" type="text" @click="handleEditPile(scope.row)" v-hasPermi="['dist:charging:edit']">编辑</el-button>
            <el-button size="mini" type="text" @click="handleDeletePile(scope.row)" v-hasPermi="['dist:charging:remove']">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog :title="pileForm.id ? '编辑充电桩' : '新增充电桩'" :visible.sync="pileFormOpen" width="720px" append-to-body>
      <el-form ref="pileFormRef" :model="pileForm" :rules="pileRules" label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="桩编号" prop="pileNo">
              <el-input v-model="pileForm.pileNo" maxlength="32" show-word-limit placeholder="如 A1 / B02" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="OCPP设备标识" prop="ocppChargePointId">
              <el-input v-model="pileForm.ocppChargePointId" maxlength="64" show-word-limit placeholder="选填，如 CP-001 / A2" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="桩名称" prop="pileName">
              <el-input v-model="pileForm.pileName" maxlength="32" show-word-limit placeholder="请输入桩名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="充电类型" prop="chargeType">
              <el-select v-model="pileForm.chargeType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in chargeTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="电流类型" prop="currentType">
              <el-select v-model="pileForm.currentType" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in currentTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="接口标准" prop="interfaceTypeCode">
              <el-select v-model="pileForm.interfaceTypeCode" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in interfaceTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="额定功率(kW)" prop="powerKw">
              <el-input-number v-model="pileForm.powerKw" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最小电压" prop="voltageMin">
              <el-input-number v-model="pileForm.voltageMin" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最大电压" prop="voltageMax">
              <el-input-number v-model="pileForm.voltageMax" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最大电流">
              <el-input-number v-model="pileForm.currentMax" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备状态" prop="status">
              <el-select v-model="pileForm.status" placeholder="请选择" style="width: 100%">
                <el-option v-for="item in pileStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="pileForm.sortOrder" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" @click="submitPile">确定</el-button>
        <el-button @click="pileFormOpen = false">取消</el-button>
      </div>
    </el-dialog>

    <!-- 实时数据编辑弹窗 -->
    <el-dialog title="充电桩实时数据" :visible.sync="realtimeOpen" width="620px" append-to-body>
      <div class="realtime-hint">
        桩编号：{{ currentPile.pileNo || '-' }}&nbsp;&nbsp;|&nbsp;&nbsp;桩名称：{{ currentPile.pileName || '-' }}
      </div>
      <el-form ref="realtimeFormRef" :model="realtimeForm" :rules="realtimeRules" label-width="120px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="当前电压(V)">
              <el-input-number v-model="realtimeForm.voltage" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="当前电流(A)">
              <el-input-number v-model="realtimeForm.currentA" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="当前功率(kW)">
              <el-input-number v-model="realtimeForm.powerKw" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="接口温度(°C)">
              <el-input-number v-model="realtimeForm.interfaceTemp" :min="0" :precision="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="累计运行天数">
              <el-input-number v-model="realtimeForm.runningDays" :min="0" :precision="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div slot="footer">
        <el-button type="primary" :loading="realtimeLoading" @click="submitRealtime">保存</el-button>
        <el-button @click="realtimeOpen = false">取消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addChargingPile,
  addChargingStation,
  getChargingStation,
  getPileRealtime,
  listChargingPiles,
  listChargingStations,
  removeChargingPile,
  removeChargingStation,
  updateChargingPile,
  updateChargingStation,
  updatePileRealtime
} from '@/api/dist/charging'
import { lengthRule, requiredSelect, requiredString, amountRule } from '@/utils/dist-form-rules'
import { regionData, codeToText } from 'element-china-area-data'

export default {
  name: 'DistChargingAdmin',
  data() {
    return {
      loading: false,
      pileLoading: false,
      total: 0,
      stationList: [],
      pileList: [],
      stationOpen: false,
      pileOpen: false,
      pileFormOpen: false,
      realtimeOpen: false,
      realtimeLoading: false,
      realtimeForm: this.getRealtimeForm(),
      currentPile: {},
      currentStation: {},
      stationTagValues: [],
      stationTagInput: '',
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        stationName: undefined,
        stationCode: undefined,
        operatorType: undefined,
        city: undefined,
        status: undefined
      },
      stationForm: this.getStationForm(),
      regionOptions: regionData,
      regionProps: { value: 'value', label: 'label', children: 'children', emitPath: true },
      pileForm: this.getPileForm(),
      operatorOptions: [
        { label: '自营', value: 0 },
        { label: '加盟', value: 1 },
        { label: '第三方', value: 2 }
      ],
      statusOptions: [
        { label: '启用', value: '0' },
        { label: '停用', value: '1' }
      ],
      chargeTypeOptions: [
        { label: '快充', value: 0 },
        { label: '慢充', value: 1 }
      ],
      currentTypeOptions: [
        { label: '直流', value: 0 },
        { label: '交流', value: 1 }
      ],
      interfaceTypeOptions: [
        { label: '国标交流', value: 0 },
        { label: '国标直流', value: 1 },
        { label: 'CCS1', value: 2 },
        { label: 'CCS2', value: 3 },
        { label: 'CHAdeMO', value: 4 },
        { label: 'Tesla NACS', value: 5 },
        { label: 'GB/T 2015', value: 6 }
      ],
      pileStatusOptions: [
        { label: '可用', value: 0 },
        { label: '占用', value: 1 },
        { label: '故障', value: 2 },
        { label: '维护中', value: 3 }
      ],
      // 充电站表单校验：
      // - stationName/stationCode：必填 + 长度 64
      // - operatorType：必选
      // - province/city/district 通过行政区级联选择，详细地址由运营人员填写
      // - 经纬度由地图定位等可信来源提供，不要求运营人员手工填写
      // - businessHours：营业时段必填
      // - electricityFee/serviceFee/parkingFee：收费标准必填（停车费允许 0）
      // - status：启用/停用必选
      stationRules: {
        stationName: [
          { required: true, message: '请输入站点名称', trigger: 'blur' },
          ...lengthRule('站点名称', 64)
        ],
        stationCode: [
          { required: true, message: '请输入站点编号', trigger: 'blur' },
          ...lengthRule('站点编号', 64)
        ],
        operatorType: requiredSelect('运营类型'),
        businessHours: requiredString('营业时间', 32),
        regionPath: [{
          validator: (rule, value, callback) => Array.isArray(value) && value.length === 3
            ? callback()
            : callback(new Error('请选择省、市、区县')),
          trigger: 'change'
        }],
        address: requiredString('详细地址', 200),
        electricityFee: amountRule('电费', { min: 0.01, allowZero: false }),
        serviceFee: amountRule('服务费', { min: 0.01, allowZero: false }),
        parkingFee: amountRule('停车费', { min: 0, allowZero: true }),
        status: requiredSelect('状态')
      },
      // 充电桩表单校验：
      // - pileNo 必填+长度 32；pileName 必填+长度 32
      // - chargeType/currentType/interfaceTypeCode：必选
      // - powerKw/voltageMin/voltageMax：设备规格必填
      // - status：设备状态必选
      pileRules: {
        pileNo: [
          { required: true, message: '请输入桩编号', trigger: 'blur' },
          ...lengthRule('桩编号', 32)
        ],
        ocppChargePointId: [
          { pattern: /^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$/, message: '填写时仅支持字母、数字、点、下划线、连字符和冒号', trigger: 'blur' }
        ],
        pileName: requiredString('桩名称', 32),
        chargeType: requiredSelect('充电类型'),
        currentType: requiredSelect('电流类型'),
        interfaceTypeCode: requiredSelect('接口标准'),
        powerKw: amountRule('额定功率', { min: 0, allowZero: true }),
        voltageMin: amountRule('最小电压', { min: 0, allowZero: true, required: false }),
        voltageMax: amountRule('最大电压', { min: 0, allowZero: true, required: false }),
        status: requiredSelect('设备状态')
      },
      // 实时数据表单校验：数值字段非必填，但填写时必须 >= 0
      realtimeRules: {
        voltage: amountRule('当前电压', { min: 0, allowZero: true, required: false }),
        currentA: amountRule('当前电流', { min: 0, allowZero: true, required: false }),
        powerKw: amountRule('当前功率', { min: 0, allowZero: true, required: false }),
        interfaceTemp: amountRule('接口温度', { min: 0, allowZero: true, required: false }),
        runningDays: amountRule('累计运行天数', { min: 0, allowZero: true, required: false })
      }
    }
  },
  computed: {
    summaryAvailablePiles() {
      return this.stationList.reduce((sum, item) => sum + Number(item.availablePiles || 0), 0)
    },
    summaryDisabledStations() {
      return this.stationList.filter(item => item.status === '1').length
    },
    pileDialogTitle() {
      return this.currentStation.stationName ? `充电桩管理 - ${this.currentStation.stationName}` : '充电桩管理'
    }
  },
  created() {
    this.getList()
  },
  methods: {
    summaryServiceFeeByMode(billingMode) {
      const stations = this.stationList.filter(item => Number(item.serviceFeeBillingMode || 0) === billingMode)
      if (!stations.length) {
        return '0.00'
      }
      const total = stations.reduce((sum, item) => sum + Number(item.serviceFee || 0), 0)
      return (total / stations.length).toFixed(2)
    },
    getStationForm() {
      return {
        id: undefined,
        stationName: '',
        stationCode: '',
        operatorType: 0,
        province: '',
        city: '',
        district: '',
        regionPath: [],
        address: '',
        longitude: undefined,
        latitude: undefined,
        businessHours: '',
        businessHoursRange: null,
        is24Hours: false,
        imageUrl: '',
        rating: 4.5,
        electricityFeeBillingMode: 0,
        serviceFeeBillingMode: 0,
        serviceFee: 0,
        electricityFee: 0,
        parkingFee: 0,
        electricityCost: undefined,
        serviceCost: undefined,
        parkingCost: undefined,
        tags: '',
        status: '0',
        remark: ''
      }
    },
    getPileForm() {
      return {
        id: undefined,
        stationId: undefined,
        pileNo: '',
        ocppChargePointId: '',
        pileName: '',
        chargeType: 0,
        currentType: 0,
        interfaceTypeCode: 0,
        powerKw: 0,
        voltageMin: 0,
        voltageMax: 0,
        currentMax: 0,
        status: 0,
        sortOrder: 0
      }
    },
    getRealtimeForm() {
      return {
        pileId: undefined,
        voltage: undefined,
        currentA: undefined,
        powerKw: undefined,
        interfaceTemp: undefined,
        runningDays: undefined
      }
    },
    getList() {
      this.loading = true
      listChargingStations(this.queryParams).then(response => {
        const page = response.data || {}
        this.stationList = page.records || []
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
        stationName: undefined,
        stationCode: undefined,
        operatorType: undefined,
        city: undefined,
        status: undefined
      }
      this.getList()
    },
    handleAddStation() {
      this.stationForm = this.getStationForm()
      this.stationTagValues = []
      this.stationTagInput = ''
      this.stationOpen = true
    },
    handleEditStation(row) {
      getChargingStation(row.id).then(response => {
        this.stationForm = Object.assign(this.getStationForm(), response.data || {})
        this.initializeStationBusinessHours()
        this.stationForm.regionPath = this.findStationRegionPath(this.stationForm.province, this.stationForm.city, this.stationForm.district)
        this.stationTagValues = this.parseStationTags(this.stationForm.tags)
        this.stationTagInput = ''
        this.stationOpen = true
      })
    },
    initializeStationBusinessHours() {
      const value = String(this.stationForm.businessHours || '').trim()
      if (value === '24小时营业') {
        this.stationForm.is24Hours = true
        this.stationForm.businessHoursRange = null
        return
      }
      const match = value.match(/^(\d{1,2}:\d{2})\s*[-至~]\s*(\d{1,2}:\d{2})$/)
      if (match) {
        const normalize = time => time.length === 4 ? `0${time}` : time
        this.stationForm.businessHoursRange = [normalize(match[1]), normalize(match[2])]
      }
    },
    syncStationBusinessHours() {
      if (this.stationForm.is24Hours) {
        this.stationForm.businessHours = '24小时营业'
        this.stationForm.businessHoursRange = null
        return
      }
      const range = this.stationForm.businessHoursRange
      this.stationForm.businessHours = Array.isArray(range) && range.length === 2
        ? `${range[0]}-${range[1]}`
        : ''
    },
    handleStationRegionChange(value) {
      const region = Array.isArray(value) ? value : []
      this.stationForm.province = codeToText[region[0]] || ''
      const cityName = codeToText[region[1]] || ''
      this.stationForm.city = cityName === '市辖区' ? this.stationForm.province : cityName
      this.stationForm.district = codeToText[region[2]] || ''
      this.$nextTick(() => this.$refs.stationFormRef && this.$refs.stationFormRef.validateField('regionPath'))
    },
    findStationRegionPath(province, city, district) {
      if (!province || !city || !district) return []
      const provinceNode = this.regionOptions.find(item => item.label === province)
      const cityNode = provinceNode && (provinceNode.children || []).find(item => item.label === city || (city === province && item.label === '市辖区'))
      const districtNode = cityNode && (cityNode.children || []).find(item => item.label === district)
      return districtNode ? [provinceNode.value, cityNode.value, districtNode.value] : []
    },
    submitStation() {
      this.$refs.stationFormRef.validate(valid => {
        if (!valid) {
          return
        }
        const data = Object.assign({}, this.stationForm, {
          tags: this.stationTagValues.join(',')
        })
        const request = this.stationForm.id ? updateChargingStation(data) : addChargingStation(data)
        request.then(() => {
          this.$modal.msgSuccess('站点保存成功')
          this.stationOpen = false
          this.getList()
        })
      })
    },
    /**
     * 解析站点标签字符串为数组。
     * 支持中英文逗号分隔，自动去重和去空格。
     *
     * @param {string} value 标签字符串
     * @returns {string[]} 标签数组
     */
    parseStationTags(value) {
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
     * 添加站点标签。
     * 支持中英文逗号批量输入，自动去重，最多 10 个标签，单个标签不超过 20 字符。
     */
    addStationTags() {
      const newTags = this.parseStationTags(this.stationTagInput)
      if (!newTags.length) {
        this.stationTagInput = ''
        return
      }
      if (newTags.some(tag => tag.length > 20)) {
        this.$modal.msgWarning('单个标签不能超过 20 个字符')
        return
      }
      const mergedTags = this.stationTagValues.slice()
      newTags.forEach(tag => {
        if (!mergedTags.includes(tag)) {
          mergedTags.push(tag)
        }
      })
      if (mergedTags.length > 10) {
        this.$modal.msgWarning('标签最多添加 10 个')
        return
      }
      this.stationTagValues = mergedTags
      this.stationTagInput = ''
    },
    /**
     * 移除站点标签。
     *
     * @param {string} tag 要移除的标签
     */
    removeStationTag(tag) {
      this.stationTagValues = this.stationTagValues.filter(item => item !== tag)
    },
    /**
     * 聚焦站点标签输入框。
     */
    focusStationTagInput() {
      this.$refs.stationTagInput && this.$refs.stationTagInput.focus()
    },
    handleDeleteStation(row) {
      this.$modal.confirm(`确认删除站点“${row.stationName}”吗？`).then(() => {
        return removeChargingStation(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      }).catch(() => {})
    },
    handlePiles(row) {
      this.currentStation = row
      this.pileOpen = true
      this.loadPiles(row.id)
    },
    loadPiles(stationId) {
      this.pileLoading = true
      listChargingPiles(stationId).then(response => {
        this.pileList = response.data || []
        this.pileLoading = false
      }).catch(() => {
        this.pileLoading = false
      })
    },
    handleAddPile() {
      this.pileForm = this.getPileForm()
      this.pileForm.stationId = this.currentStation.id
      this.pileFormOpen = true
    },
    handleEditPile(row) {
      this.pileForm = Object.assign(this.getPileForm(), row, {
        id: row.pileId,
        stationId: row.stationId || this.currentStation.id,
        interfaceTypeCode: row.interfaceTypeCode
      })
      this.pileFormOpen = true
    },
    submitPile() {
      this.$refs.pileFormRef.validate(valid => {
        if (!valid) {
          return
        }
        const payload = {
          id: this.pileForm.id,
          stationId: this.pileForm.stationId,
          pileNo: this.pileForm.pileNo,
          ocppChargePointId: this.pileForm.ocppChargePointId,
          pileName: this.pileForm.pileName,
          chargeType: this.pileForm.chargeType,
          currentType: this.pileForm.currentType,
          interfaceType: this.pileForm.interfaceTypeCode,
          powerKw: this.pileForm.powerKw,
          voltageMin: this.pileForm.voltageMin,
          voltageMax: this.pileForm.voltageMax,
          currentMax: this.pileForm.currentMax,
          status: this.pileForm.status,
          sortOrder: this.pileForm.sortOrder
        }
        const request = payload.id ? updateChargingPile(payload) : addChargingPile(payload)
        request.then(() => {
          this.$modal.msgSuccess('充电桩保存成功')
          this.pileFormOpen = false
          this.loadPiles(this.currentStation.id)
          this.getList()
        })
      })
    },
    handleDeletePile(row) {
      this.$modal.confirm(`确认删除充电桩"${row.pileNo}"吗？`).then(() => {
        return removeChargingPile(row.pileId)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.loadPiles(this.currentStation.id)
        this.getList()
      }).catch(() => {})
    },
    /**
     * 打开充电桩实时数据编辑弹窗。
     * 先查询已有实时数据，回显到表单中供修改。
     */
    handleRealtime(row) {
      this.currentPile = row
      this.realtimeForm = this.getRealtimeForm()
      this.realtimeForm.pileId = row.pileId
      this.realtimeOpen = true
      this.realtimeLoading = true
      getPileRealtime(row.pileId).then(response => {
        const data = response.data
        if (data) {
          this.realtimeForm = Object.assign(this.getRealtimeForm(), data)
        }
        this.realtimeLoading = false
      }).catch(() => {
        this.realtimeLoading = false
      })
    },
    /**
     * 保存充电桩实时数据。
     * 调用 saveOrUpdate 接口，按 pileId 自动判断新增或更新。
     * 提交前剔除 id 字段，避免后端误用旧主键插入新记录。
     */
    submitRealtime() {
      this.$refs.realtimeFormRef.validate(valid => {
        if (!valid) {
          return
        }
        this.realtimeLoading = true
        const payload = Object.assign({}, this.realtimeForm)
        delete payload.id
        updatePileRealtime(payload).then(() => {
          this.$modal.msgSuccess('实时数据保存成功')
          this.realtimeOpen = false
          this.realtimeLoading = false
        }).catch(() => {
          this.realtimeLoading = false
        })
      })
    },
    formatOperator(value) {
      const item = this.operatorOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    billingUnit(billingMode) {
      return Number(billingMode) === 1 ? '时' : '度'
    },
    chargeTypeLabel(value) {
      const item = this.chargeTypeOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    currentTypeLabel(value) {
      const item = this.currentTypeOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    interfaceTypeLabel(value) {
      const item = this.interfaceTypeOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    pileStatusLabel(value) {
      const item = this.pileStatusOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    pileStatusType(value) {
      if (value === 0) {
        return 'success'
      }
      if (value === 1) {
        return 'warning'
      }
      if (value === 2) {
        return 'danger'
      }
      return 'info'
    },
    decimal(value) {
      if (value === undefined || value === null || value === '') {
        return '0.00'
      }
      return Number(value).toFixed(2)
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
  background: linear-gradient(135deg, #eefaf5 0%, #f9fffc 58%, #ffffff 100%);
  border: 1px solid #d5eadf;
}

.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}

.page-subtitle {
  margin-top: 6px;
  color: #647684;
  line-height: 1.6;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.summary-card {
  padding: 16px 18px;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 10px 26px rgba(28, 55, 43, 0.06);
}

.summary-label {
  color: #7a8a97;
  font-size: 13px;
}

.summary-value {
  margin-top: 10px;
  font-size: 28px;
  font-weight: 600;
  color: #1f2d3d;
}

.filter-form {
  padding: 14px 16px 2px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 8px 24px rgba(31, 45, 61, 0.05);
}

/* 基础信息使用稳定的两列网格，校验错误提示变成多行时也不会挤乱后续字段。 */
.station-basic-fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.station-basic-fields > .el-col {
  float: none;
  width: auto;
  max-width: none;
}

.station-basic-fields > .el-col:nth-child(1) { grid-column: 1; grid-row: 1; }
.station-basic-fields > .el-col:nth-child(2) { grid-column: 2; grid-row: 1; }
.station-basic-fields > .el-col:nth-child(3) { grid-column: 1; grid-row: 2; }
.station-basic-fields > .el-col:nth-child(4) { grid-column: 2; grid-row: 2; }

.business-hours-editor {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.business-hours-editor ::v-deep .el-date-editor--timerange {
  width: 300px;
}

.business-hours-legacy {
  color: #909399;
  font-size: 12px;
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

.pile-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.pile-hint {
  color: #5f6b7a;
  font-weight: 500;
}

.realtime-hint {
  margin-bottom: 16px;
  padding: 10px 14px;
  border-radius: 8px;
  background: #f0f9ff;
  color: #4a6fa5;
  font-size: 13px;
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

@media (max-width: 1200px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }

  .station-basic-fields {
    grid-template-columns: 1fr;
  }

  .station-basic-fields > .el-col:nth-child(n) {
    grid-column: 1;
    grid-row: auto;
  }
}
</style>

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
        <div class="summary-label">平均度电服务费</div>
        <div class="summary-value">{{ summaryServiceFee }}</div>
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
          <div>电费 {{ decimal(scope.row.electricityFee) }} / 度</div>
          <div>服务费 {{ decimal(scope.row.serviceFee) }} / 度</div>
          <div>停车费 {{ decimal(scope.row.parkingFee) }} / 小时</div>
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
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="站点名称" prop="stationName">
              <el-input v-model="stationForm.stationName" placeholder="请输入站点名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="站点编号" prop="stationCode">
              <el-input v-model="stationForm.stationCode" placeholder="请输入站点编号" />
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
            <el-form-item label="营业时间">
              <el-input v-model="stationForm.businessHours" placeholder="如 24小时营业 / 08:00-22:00" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="省份">
              <el-input v-model="stationForm.province" placeholder="请输入省份" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="城市">
              <el-input v-model="stationForm.city" placeholder="请输入城市" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="区县">
              <el-input v-model="stationForm.district" placeholder="请输入区县" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="详细地址">
              <el-input v-model="stationForm.address" placeholder="请输入详细地址" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="经度">
              <el-input-number v-model="stationForm.longitude" :precision="6" :step="0.000001" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="纬度">
              <el-input-number v-model="stationForm.latitude" :precision="6" :step="0.000001" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="评分">
              <el-input-number v-model="stationForm.rating" :min="0" :max="5" :precision="1" :step="0.1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="电费(元/度)">
              <el-input-number v-model="stationForm.electricityFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="服务费(元/度)">
              <el-input-number v-model="stationForm.serviceFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="停车费(元/时)">
              <el-input-number v-model="stationForm.parkingFee" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="站点图片">
              <ImageUpload v-model="stationForm.imageUrl" :limit="1" :file-size="5" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="stationForm.status">
                <el-radio label="0">启用</el-radio>
                <el-radio label="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="站点标签">
              <el-input v-model="stationForm.tags" placeholder="多个标签请用逗号分隔，如 超快充,免费停车" />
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
        <el-table-column label="操作" width="150">
          <template slot-scope="scope">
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
              <el-input v-model="pileForm.pileNo" placeholder="如 A1 / B02" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="桩名称">
              <el-input v-model="pileForm.pileName" placeholder="请输入桩名称" />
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
          <el-col :span="12">
            <el-form-item label="额定功率(kW)">
              <el-input-number v-model="pileForm.powerKw" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最小电压">
              <el-input-number v-model="pileForm.voltageMin" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最大电压">
              <el-input-number v-model="pileForm.voltageMax" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最大电流">
              <el-input-number v-model="pileForm.currentMax" :min="0" :precision="2" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备状态">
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
  </div>
</template>

<script>
import {
  addChargingPile,
  addChargingStation,
  getChargingStation,
  listChargingPiles,
  listChargingStations,
  removeChargingPile,
  removeChargingStation,
  updateChargingPile,
  updateChargingStation
} from '@/api/dist/charging'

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
      currentStation: {},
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
      stationRules: {
        stationName: [{ required: true, message: '请输入站点名称', trigger: 'blur' }],
        stationCode: [{ required: true, message: '请输入站点编号', trigger: 'blur' }],
        operatorType: [{ required: true, message: '请选择运营类型', trigger: 'change' }]
      },
      pileRules: {
        pileNo: [{ required: true, message: '请输入桩编号', trigger: 'blur' }],
        chargeType: [{ required: true, message: '请选择充电类型', trigger: 'change' }],
        currentType: [{ required: true, message: '请选择电流类型', trigger: 'change' }],
        interfaceTypeCode: [{ required: true, message: '请选择接口标准', trigger: 'change' }]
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
    summaryServiceFee() {
      if (!this.stationList.length) {
        return '0.00'
      }
      const total = this.stationList.reduce((sum, item) => sum + Number(item.serviceFee || 0), 0)
      return (total / this.stationList.length).toFixed(2)
    },
    pileDialogTitle() {
      return this.currentStation.stationName ? `充电桩管理 - ${this.currentStation.stationName}` : '充电桩管理'
    }
  },
  created() {
    this.getList()
  },
  methods: {
    getStationForm() {
      return {
        id: undefined,
        stationName: '',
        stationCode: '',
        operatorType: 0,
        province: '',
        city: '',
        district: '',
        address: '',
        longitude: undefined,
        latitude: undefined,
        businessHours: '',
        imageUrl: '',
        rating: 4.5,
        serviceFee: 0,
        electricityFee: 0,
        parkingFee: 0,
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
      this.stationOpen = true
    },
    handleEditStation(row) {
      getChargingStation(row.id).then(response => {
        this.stationForm = Object.assign(this.getStationForm(), response.data || {})
        this.stationOpen = true
      })
    },
    submitStation() {
      this.$refs.stationFormRef.validate(valid => {
        if (!valid) {
          return
        }
        const request = this.stationForm.id ? updateChargingStation(this.stationForm) : addChargingStation(this.stationForm)
        request.then(() => {
          this.$modal.msgSuccess('站点保存成功')
          this.stationOpen = false
          this.getList()
        })
      })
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
      this.$modal.confirm(`确认删除充电桩“${row.pileNo}”吗？`).then(() => {
        return removeChargingPile(row.pileId)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.loadPiles(this.currentStation.id)
        this.getList()
      }).catch(() => {})
    },
    formatOperator(value) {
      const item = this.operatorOptions.find(option => option.value === value)
      return item ? item.label : value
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

@media (max-width: 1200px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }
}
</style>

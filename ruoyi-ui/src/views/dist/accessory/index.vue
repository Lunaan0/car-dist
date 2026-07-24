<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">配件商城管理</div>
        <div class="page-subtitle">维护商城商品、分类、价格、库存、规格与质保说明，支撑前端商城交易链路。</div>
      </div>
      <div class="page-actions">
        <el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:accessory:add']">新增商品</el-button>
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
      <el-table-column label="市场价" width="100">
        <template slot-scope="scope">{{ money(scope.row.marketPrice) }}</template>
      </el-table-column>
      <el-table-column label="库存" prop="stock" width="80" />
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
          <el-col :span="12">
            <el-form-item label="库存">
              <el-input-number v-model="form.stock" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="销售单位">
              <el-input v-model="form.unit" placeholder="如 件 / 套 / 个" />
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
            <el-form-item label="商品图片">
              <ImageUpload v-model="form.accessoryImage" :limit="1" :file-size="5" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio label="0">上架</el-radio>
                <el-radio label="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="标签">
              <el-input v-model="form.tags" placeholder="多个标签用逗号分隔" />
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
  </div>
</template>

<script>
import {
  addAccessory,
  exportAccessory,
  getAccessory,
  listAccessory,
  removeAccessory,
  updateAccessory
} from '@/api/dist/accessory'

export default {
  name: 'DistAccessoryAdmin',
  data() {
    return {
      loading: false,
      total: 0,
      open: false,
      accessoryList: [],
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
      rules: {
        accessoryName: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
        categoryType: [{ required: true, message: '请选择商品分类', trigger: 'change' }],
        price: [{ required: true, message: '请输入商品售价', trigger: 'blur' }]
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
      this.open = true
    },
    handleEdit(row) {
      getAccessory(row.id).then(response => {
        this.form = Object.assign(this.getForm(), response.data || {})
        this.open = true
      })
    },
    submitForm() {
      this.$refs.formRef.validate(valid => {
        if (!valid) {
          return
        }
        const request = this.form.id ? updateAccessory(this.form) : addAccessory(this.form)
        request.then(() => {
          this.$modal.msgSuccess('保存成功')
          this.open = false
          this.getList()
        })
      })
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
    formatCategory(value) {
      const item = this.categoryOptions.find(option => option.value === value)
      return item ? item.label : value
    },
    money(value) {
      if (value === undefined || value === null || value === '') {
        return '-'
      }
      return `${Number(value).toFixed(2)} 元`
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
</style>

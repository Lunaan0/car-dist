<template>
  <div class="app-container dist-role-page">
    <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" v-show="showSearch">
      <el-form-item label="关键字">
        <el-input
          v-model="queryParams.keyword"
          placeholder="角色名称 / 标识"
          clearable
          style="width: 220px"
          @keyup.enter.native="handleQuery"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" placeholder="请选择状态" clearable style="width: 160px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="层级">
        <el-select v-model="queryParams.level" placeholder="请选择层级" clearable style="width: 160px">
          <el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="岗位">
        <el-select v-model="queryParams.roleType" placeholder="请选择岗位" clearable style="width: 180px">
          <el-option v-for="item in roleTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="数据范围">
        <el-select v-model="queryParams.dataScope" placeholder="请选择数据范围" clearable style="width: 180px">
          <el-option v-for="item in dataScopeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
        <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb12">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:role:add']">新增角色</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="success" plain icon="el-icon-edit" size="mini" :disabled="single" @click="handleEdit()" v-hasPermi="['dist:role:edit']">编辑角色</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="danger" plain icon="el-icon-delete" size="mini" :disabled="multiple" @click="handleDelete()" v-hasPermi="['dist:role:remove']">删除角色</el-button>
      </el-col>
      <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="roleList" @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="角色名称" prop="roleName" min-width="150" :show-overflow-tooltip="true" />
      <el-table-column label="角色标识" prop="roleKey" min-width="150" :show-overflow-tooltip="true" />
      <el-table-column label="适用层级" min-width="150">
        <template slot-scope="scope">
          <span>{{ formatLevels(scope.row.applicableLevels) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="适用岗位" min-width="180">
        <template slot-scope="scope">
          <span>{{ formatRoleTypes(scope.row.applicableRoleTypes) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="数据范围" width="160">
        <template slot-scope="scope">
          <el-tag size="mini" effect="plain">{{ formatDataScope(scope.row.dataScope) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="严格隔离" width="150">
        <template slot-scope="scope">
          <div class="flag-pair">
            <span :class="{ active: scope.row.strictLevel }">层级</span>
            <span :class="{ active: scope.row.strictRegion }">区域</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="绑定人数" prop="boundUserCount" width="90" align="center" />
      <el-table-column label="状态" width="100" align="center">
        <template slot-scope="scope">
          <el-switch
            v-model="scope.row.status"
            active-value="0"
            inactive-value="1"
            @change="handleStatusChange(scope.row)"
            v-hasPermi="['dist:role:edit']"
          />
          <span v-if="!$auth.hasPermi('dist:role:edit')">{{ scope.row.status === '0' ? '启用' : '停用' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="160" align="center">
        <template slot-scope="scope">
          <span>{{ parseTime(scope.row.createTime) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" align="center" fixed="right">
        <template slot-scope="scope">
          <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:role:edit']">编辑</el-button>
          <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:role:remove']">删除</el-button>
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

    <el-dialog :title="dialogTitle" :visible.sync="open" width="1100px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="110px">
        <el-alert
          class="dialog-hint"
          type="info"
          :closable="false"
          show-icon
          title="建议默认保持层级与区域严格隔离开启；角色菜单或数据范围调整后，相关账号重新登录后权限刷新最稳定。"
        />
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="角色名称" prop="roleName">
              <el-input v-model="form.roleName" maxlength="50" show-word-limit placeholder="请输入权限角色名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="角色标识" prop="roleKey">
              <el-input v-model="form.roleKey" maxlength="100" show-word-limit placeholder="请输入权限角色标识" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="显示顺序" prop="roleSort">
              <el-input-number v-model="form.roleSort" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio v-for="item in statusOptions" :key="item.value" :label="item.value">{{ item.label }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="数据范围" prop="dataScope">
              <el-select v-model="form.dataScope" placeholder="请选择数据范围" @change="handleDataScopeChange">
                <el-option v-for="item in dataScopeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="适用层级" prop="applicableLevels">
              <el-select v-model="form.applicableLevels" multiple collapse-tags placeholder="全部层级可用">
                <el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="适用岗位" prop="applicableRoleTypes">
              <el-select v-model="form.applicableRoleTypes" multiple collapse-tags placeholder="全部岗位可用">
                <el-option v-for="item in roleTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-card shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>隔离规则</span>
          </div>
          <el-row :gutter="20">
            <el-col :span="6">
              <div class="switch-field">
                <span>严格层级隔离</span>
                <el-switch v-model="form.strictLevel" />
              </div>
            </el-col>
            <el-col :span="6">
              <div class="switch-field">
                <span>严格区域隔离</span>
                <el-switch v-model="form.strictRegion" />
              </div>
            </el-col>
            <el-col :span="6">
              <div class="switch-field">
                <span>菜单父子联动</span>
                <el-switch v-model="form.menuCheckStrictly" />
              </div>
            </el-col>
            <el-col :span="6">
              <div class="switch-field">
                <span>组织父子联动</span>
                <el-switch v-model="form.scopeCheckStrictly" />
              </div>
            </el-col>
          </el-row>
        </el-card>

        <el-card shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>菜单权限</span>
            <div class="tree-tools">
              <el-button type="text" size="mini" @click="toggleTreeExpand('menuTree', menuTreeData, true)">展开</el-button>
              <el-button type="text" size="mini" @click="toggleTreeExpand('menuTree', menuTreeData, false)">收起</el-button>
              <el-button type="text" size="mini" @click="setTreeChecked('menuTree', menuTreeData, true)">全选</el-button>
              <el-button type="text" size="mini" @click="setTreeChecked('menuTree', [], false)">清空</el-button>
            </div>
          </div>
          <el-tree
            ref="menuTree"
            v-loading="menuTreeLoading"
            class="tree-box"
            :data="menuTreeData"
            node-key="id"
            show-checkbox
            default-expand-all
            :check-strictly="!form.menuCheckStrictly"
            :props="treeProps"
          />
        </el-card>

        <el-card v-if="form.dataScope === 'custom_org'" shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>自定义组织范围</span>
            <div class="tree-tools">
              <el-button type="text" size="mini" @click="toggleTreeExpand('scopeTree', orgTreeData, true)">展开</el-button>
              <el-button type="text" size="mini" @click="toggleTreeExpand('scopeTree', orgTreeData, false)">收起</el-button>
              <el-button type="text" size="mini" @click="setTreeChecked('scopeTree', orgTreeData, true)">全选</el-button>
              <el-button type="text" size="mini" @click="setTreeChecked('scopeTree', [], false)">清空</el-button>
            </div>
          </div>
          <el-tree
            ref="scopeTree"
            v-loading="orgTreeLoading"
            class="tree-box scope-tree"
            :data="orgTreeData"
            node-key="id"
            show-checkbox
            default-expand-all
            :check-strictly="!form.scopeCheckStrictly"
            :props="treeProps"
          >
            <span slot-scope="{ data }" class="scope-tree-node">
              <span class="scope-tree-node__label">{{ data.label }}</span>
              <span class="scope-tree-node__count">{{ data.childrenCount || 0 }}人</span>
            </span>
          </el-tree>
        </el-card>

        <el-card v-if="form.dataScope === 'custom_region'" shadow="never" class="config-card">
          <div slot="header" class="config-card__header">
            <span>自定义区域范围</span>
            <el-button type="primary" plain size="mini" icon="el-icon-plus" @click="addRegionRow">新增区域</el-button>
          </div>
          <div v-if="form.scopeRegions.length" class="region-list">
            <div v-for="(item, index) in form.scopeRegions" :key="index" class="region-row">
              <el-input v-model="item.provinceName" placeholder="省份" />
              <el-input v-model="item.cityName" placeholder="城市" />
              <el-input v-model="item.districtName" placeholder="区县" />
              <el-button type="text" class="danger-btn" @click="removeRegionRow(index)">删除</el-button>
            </div>
          </div>
          <el-empty v-else description="暂无自定义区域，点击右上角新增" :image-size="80" />
        </el-card>

        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="请输入角色说明或隔离规则备注" />
        </el-form-item>
      </el-form>

      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitForm">确 定</el-button>
        <el-button @click="open = false">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  addDistPermissionRole,
  changeDistPermissionRoleStatus,
  deleteDistPermissionRole,
  getDistPermissionMenuTree,
  getDistPermissionRole,
  listDistPermissionRole,
  updateDistPermissionRole
} from '@/api/dist/role'
import { getDistUserTree } from '@/api/dist/user'
// 引入通用长度校验，对齐 SysRole 实体 @Size 注解：
// - roleName: max=50（与 system/role 保持一致）
// - roleKey:  max=100
import { lengthRule, requiredMultiple } from '@/utils/dist-form-rules'

export default {
  name: 'DistRoleAdmin',
  data() {
    return {
      loading: false,
      menuTreeLoading: false,
      orgTreeLoading: false,
      showSearch: true,
      open: false,
      dialogTitle: '',
      total: 0,
      roleList: [],
      ids: [],
      single: true,
      multiple: true,
      menuTreeData: [],
      orgTreeData: [],
      treeProps: {
        children: 'children',
        label: 'label'
      },
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        status: undefined,
        level: undefined,
        roleType: undefined,
        dataScope: undefined
      },
      statusOptions: [
        { label: '启用', value: '0' },
        { label: '停用', value: '1' }
      ],
      levelOptions: [
        { label: '业务员', value: 1 },
        { label: '门店', value: 2 },
        { label: '区县代', value: 3 },
        { label: '市代', value: 4 },
        { label: '省代', value: 5 },
        { label: '总部', value: 6 }
      ],
      roleTypeOptions: [
        { label: '业务员', value: 'salesman' },
        { label: '门店', value: 'store' },
        { label: '区县代', value: 'district_agent' },
        { label: '市代', value: 'city_agent' },
        { label: '省代', value: 'province_agent' },
        { label: '总部', value: 'admin' }
      ],
      dataScopeOptions: [
        { label: '仅本人', value: 'self' },
        { label: '直属下级', value: 'direct_children' },
        { label: '本人及直属下级', value: 'self_and_direct_children' },
        { label: '自定义组织', value: 'custom_org' },
        { label: '自定义区域', value: 'custom_region' }
      ],
      form: this.getEmptyForm(),
      rules: {
        roleName: [
          { required: true, message: '请输入权限角色名称', trigger: 'blur' },
          ...lengthRule('权限角色名称', 50)
        ],
        roleKey: [
          { required: true, message: '请输入权限角色标识', trigger: 'blur' },
          ...lengthRule('权限角色标识', 100)
        ],
        roleSort: [{ required: true, message: '请输入显示顺序', trigger: 'change' }],
        status: [{ required: true, message: '请选择状态', trigger: 'change' }],
        dataScope: [{ required: true, message: '请选择数据范围', trigger: 'change' }],
        // 适用层级/适用岗位：六层分销与岗位范围控制，影响角色分配
        applicableLevels: requiredMultiple('适用层级'),
        applicableRoleTypes: requiredMultiple('适用岗位')
      }
    }
  },
  created() {
    this.getList()
    this.loadTreeData()
  },
  methods: {
    getEmptyForm() {
      return {
        id: undefined,
        roleName: undefined,
        roleKey: undefined,
        roleSort: 1,
        status: '0',
        dataScope: 'direct_children',
        applicableLevels: [],
        applicableRoleTypes: [],
        strictLevel: true,
        strictRegion: true,
        menuCheckStrictly: true,
        scopeCheckStrictly: true,
        menuIds: [],
        scopeUserIds: [],
        scopeRegions: [],
        remark: undefined
      }
    },
    getList() {
      this.loading = true
      listDistPermissionRole(this.queryParams).then(response => {
        const page = response.data || {}
        this.roleList = page.records || []
        this.total = page.total || 0
      }).finally(() => {
        this.loading = false
      })
    },
    loadTreeData() {
      this.loadMenuTree()
      this.loadOrgTree()
    },
    loadMenuTree() {
      this.menuTreeLoading = true
      return getDistPermissionMenuTree().then(response => {
        this.menuTreeData = response.data || []
      }).finally(() => {
        this.menuTreeLoading = false
      })
    },
    loadOrgTree() {
      this.orgTreeLoading = true
      return getDistUserTree().then(response => {
        this.orgTreeData = response.data || []
      }).finally(() => {
        this.orgTreeLoading = false
      })
    },
    handleSelectionChange(selection) {
      this.ids = selection.map(item => item.id)
      this.single = selection.length !== 1
      this.multiple = selection.length === 0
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
        keyword: undefined,
        status: undefined,
        level: undefined,
        roleType: undefined,
        dataScope: undefined
      }
      this.getList()
    },
    async handleAdd() {
      this.dialogTitle = '新增权限角色'
      this.open = true
      this.form = this.getEmptyForm()
      this.$nextTick(() => {
        if (this.$refs.form) {
          this.$refs.form.clearValidate()
        }
        this.clearTreeCheckedKeys()
      })
      await this.ensureDialogTreesReady()
    },
    async handleEdit(row) {
      const roleId = row ? row.id : this.ids[0]
      if (!roleId) {
        return
      }
      this.dialogTitle = '编辑权限角色'
      this.open = true
      const [detailResponse] = await Promise.all([
        getDistPermissionRole(roleId),
        this.ensureDialogTreesReady()
      ])
      this.form = this.normalizeDetail(detailResponse.data || {})
      this.$nextTick(() => {
        if (this.$refs.form) {
          this.$refs.form.clearValidate()
        }
        this.syncTreeCheckedKeys()
      })
    },
    ensureDialogTreesReady() {
      const tasks = []
      if (!this.menuTreeData.length) {
        tasks.push(this.loadMenuTree())
      }
      if (!this.orgTreeData.length) {
        tasks.push(this.loadOrgTree())
      }
      return tasks.length ? Promise.all(tasks) : Promise.resolve()
    },
    normalizeDetail(detail) {
      return {
        ...this.getEmptyForm(),
        ...detail,
        status: detail.status || '0',
        applicableLevels: Array.isArray(detail.applicableLevelList) ? detail.applicableLevelList : [],
        applicableRoleTypes: Array.isArray(detail.applicableRoleTypeList) ? detail.applicableRoleTypeList : [],
        strictLevel: detail.strictLevel !== false,
        strictRegion: detail.strictRegion !== false,
        menuCheckStrictly: detail.menuCheckStrictly !== false,
        scopeCheckStrictly: detail.scopeCheckStrictly !== false,
        menuIds: detail.menuIds || [],
        scopeUserIds: detail.scopeUserIds || [],
        scopeRegions: Array.isArray(detail.scopeRegions) && detail.scopeRegions.length
          ? detail.scopeRegions.map(item => ({
            provinceName: item.provinceName || '',
            cityName: item.cityName || '',
            districtName: item.districtName || ''
          }))
          : []
      }
    },
    clearTreeCheckedKeys() {
      if (this.$refs.menuTree) {
        this.$refs.menuTree.setCheckedKeys([])
      }
      if (this.$refs.scopeTree) {
        this.$refs.scopeTree.setCheckedKeys([])
      }
    },
    syncTreeCheckedKeys() {
      if (this.$refs.menuTree) {
        this.$refs.menuTree.setCheckedKeys(this.getMenuIdsWithAllOperations(this.form.menuIds || []))
      }
      if (this.$refs.scopeTree) {
        this.$refs.scopeTree.setCheckedKeys(this.form.scopeUserIds || [])
      }
    },
    handleDataScopeChange(value) {
      if (value !== 'custom_org' && this.$refs.scopeTree) {
        this.$refs.scopeTree.setCheckedKeys([])
      }
      if (value !== 'custom_region') {
        this.form.scopeRegions = []
      }
    },
    addRegionRow() {
      this.form.scopeRegions.push({
        provinceName: '',
        cityName: '',
        districtName: ''
      })
    },
    removeRegionRow(index) {
      this.form.scopeRegions.splice(index, 1)
    },
    toggleTreeExpand(refName, treeData, expanded) {
      const tree = this.$refs[refName]
      if (!tree || !tree.store || !tree.store.nodesMap) {
        return
      }
      const walk = nodes => {
        (nodes || []).forEach(node => {
          if (tree.store.nodesMap[node.id]) {
            tree.store.nodesMap[node.id].expanded = expanded
          }
          if (node.children && node.children.length) {
            walk(node.children)
          }
        })
      }
      walk(treeData)
    },
    setTreeChecked(refName, treeData, checked) {
      const tree = this.$refs[refName]
      if (!tree) {
        return
      }
      tree.setCheckedNodes(checked ? treeData : [])
    },
    getTreeCheckedKeys(refName) {
      const tree = this.$refs[refName]
      if (!tree) {
        return []
      }
      const checkedKeys = tree.getCheckedKeys()
      const halfCheckedKeys = tree.getHalfCheckedKeys()
      return Array.from(new Set([].concat(checkedKeys, halfCheckedKeys)))
    },
    getMenuIdsWithAllOperations(menuIds) {
      const checkedIds = new Set(menuIds || [])
      const collectChildren = nodes => {
        const currentNodes = nodes || []
        currentNodes.forEach(node => {
          if (checkedIds.has(node.id)) {
            // 角色只要被授予某个菜单，就应同时拥有该菜单下全部操作权限；操作按钮在菜单树中
            // 也是子节点。这里统一补齐所有后代节点，避免受“菜单父子联动”配置影响而漏传按钮权限。
            const collectDescendants = children => {
              const currentChildren = children || []
              currentChildren.forEach(child => {
                checkedIds.add(child.id)
                collectDescendants(child.children)
              })
            }
            collectDescendants(node.children)
          }
          collectChildren(node.children)
        })
      }
      collectChildren(this.menuTreeData)
      return Array.from(checkedIds)
    },
    buildSubmitData() {
      const data = {
        ...this.form,
        applicableLevels: this.form.applicableLevels || [],
        applicableRoleTypes: this.form.applicableRoleTypes || [],
        menuIds: this.getMenuIdsWithAllOperations(this.getTreeCheckedKeys('menuTree')),
        scopeUserIds: this.form.dataScope === 'custom_org' ? this.getTreeCheckedKeys('scopeTree') : [],
        scopeRegions: this.form.dataScope === 'custom_region'
          ? (this.form.scopeRegions || [])
            .map(item => ({
              provinceName: (item.provinceName || '').trim(),
              cityName: (item.cityName || '').trim(),
              districtName: (item.districtName || '').trim()
            }))
            .filter(item => item.provinceName || item.cityName || item.districtName)
          : []
      }
      return data
    },
    validateSubmitData(data) {
      if (data.dataScope === 'custom_org' && (!data.scopeUserIds || !data.scopeUserIds.length)) {
        this.$modal.msgError('请选择至少一个自定义组织成员')
        return false
      }
      if (data.dataScope === 'custom_region' && (!data.scopeRegions || !data.scopeRegions.length)) {
        this.$modal.msgError('请至少配置一条自定义区域')
        return false
      }
      return true
    },
    submitForm() {
      this.$refs.form.validate(valid => {
        if (!valid) {
          return
        }
        const data = this.buildSubmitData()
        if (!this.validateSubmitData(data)) {
          return
        }
        const request = data.id ? updateDistPermissionRole(data) : addDistPermissionRole(data)
        request.then(() => {
          this.$modal.msgSuccess((data.id ? '修改成功' : '新增成功') + '，相关账号重新登录后权限生效更稳定')
          this.open = false
          this.getList()
        })
      })
    },
    handleStatusChange(row) {
      const text = row.status === '0' ? '启用' : '停用'
      this.$modal.confirm('确认要' + text + '“' + row.roleName + '”吗？').then(() => {
        return changeDistPermissionRoleStatus({
          id: row.id,
          status: row.status
        })
      }).then(() => {
        this.$modal.msgSuccess(text + '成功')
      }).catch(() => {
        row.status = row.status === '0' ? '1' : '0'
      })
    },
    handleDelete(row) {
      const ids = row ? row.id : this.ids.join(',')
      if (!ids) {
        return
      }
      this.$modal.confirm('确认要删除选中的权限角色吗？').then(() => {
        return deleteDistPermissionRole(ids)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.getList()
      })
    },
    formatLevels(value) {
      if (!value) {
        return '全部层级'
      }
      return value.split(',').map(item => this.levelLabel(Number(item))).filter(Boolean).join(' / ')
    },
    formatRoleTypes(value) {
      if (!value) {
        return '全部岗位'
      }
      return value.split(',').map(item => this.roleTypeLabel(item)).filter(Boolean).join(' / ')
    },
    formatDataScope(value) {
      const option = this.dataScopeOptions.find(item => item.value === value)
      return option ? option.label : value || '-'
    },
    levelLabel(value) {
      const option = this.levelOptions.find(item => item.value === Number(value))
      return option ? option.label : ''
    },
    roleTypeLabel(value) {
      const option = this.roleTypeOptions.find(item => item.value === value)
      return option ? option.label : ''
    }
  }
}
</script>

<style lang="scss" scoped>
.dist-role-page {
  .mb12 {
    margin-bottom: 12px;
  }
}

.flag-pair {
  display: inline-flex;
  gap: 6px;

  span {
    padding: 2px 8px;
    border-radius: 999px;
    background: #f2f4f8;
    color: #8a94ab;
    font-size: 12px;
  }

  .active {
    background: #e8f1ff;
    color: #2f6df6;
  }
}

.config-card {
  margin-bottom: 16px;

  ::v-deep .el-card__header {
    padding: 12px 16px;
  }

  ::v-deep .el-card__body {
    padding: 16px;
  }
}

.dialog-hint {
  margin-bottom: 16px;
}

.config-card__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-weight: 600;
}

.tree-tools {
  display: flex;
  align-items: center;
  gap: 10px;
}

.switch-field {
  height: 40px;
  padding: 0 12px;
  border-radius: 12px;
  border: 1px solid #e7eef8;
  background: #fafcff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.tree-box {
  max-height: 320px;
  overflow: auto;
  padding-right: 8px;
}

.scope-tree-node {
  width: 100%;
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.scope-tree-node__label {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scope-tree-node__count {
  flex-shrink: 0;
  color: #8a94ab;
  font-size: 12px;
}

.region-list {
  display: grid;
  gap: 10px;
}

.region-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr)) auto;
  gap: 10px;
  align-items: center;
}

.danger-btn {
  color: #f56c6c;
}

@media (max-width: 1200px) {
  .region-row {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 768px) {
  .region-row {
    grid-template-columns: 1fr;
  }
}
</style>

<template>
  <div class="org-manage-page">
    <div class="org-sidebar">
      <div class="org-tree-shell" v-loading="treeLoading">
        <div class="tree-selection-card">
          <div class="tree-selection-card__head">
            <span class="tree-selection-card__title">当前筛选</span>
            <span>
              <el-button type="text" size="mini" @click="resetTreeFilter">查看全部</el-button>
              <el-button type="text" size="mini" icon="el-icon-refresh" :loading="treeLoading" @click="refreshOrganization">刷新组织</el-button>
            </span>
          </div>
          <el-tooltip
            effect="dark"
            :content="selectedTreeLabel"
            placement="top-start"
            :disabled="!selectedTreeLabel || selectedTreeLabel.length < 24"
          >
            <div class="tree-selection-card__value">{{ selectedTreeLabel }}</div>
          </el-tooltip>
        </div>

        <tree-panel
          ref="orgTreeRef"
          class="org-tree-panel"
          title="六级组织架构"
          title-icon-class="el-icon-share"
          :tree-data="treeData"
          :tree-props="treeProps"
          node-key="id"
          search-placeholder="请输入组织链路关键词"
          storage-key="dist-user-tree-width"
          :default-width="380"
          :min-width="320"
          :max-width="520"
          :default-expand-all="treeMode !== 'LAZY'"
          :default-expanded-keys="treeExpandedKeys"
          :lazy="treeMode === 'LAZY'"
          :load="loadTreeChildren"
          is-leaf="leaf"
          :filter-method="treeFilterMethod"
          :expand-on-click-node="false"
          @node-click="handleTreeNodeClick"
          @search="handleTreeSearch"
          @refresh="loadTree"
        >
          <template slot="node" slot-scope="{ data }">
            <span class="org-tree-node" :class="{ 'is-placeholder': data.placeholder }">
              <el-tooltip effect="dark" :content="data.label" placement="top" :open-delay="250">
                <span class="org-tree-node__label">{{ data.label }}</span>
              </el-tooltip>
              <span v-if="data.placeholder" class="org-tree-node__badge placeholder">待配置</span>
              <span class="org-tree-node__badge" :class="{ danger: !data.placeholder && data.status }">{{ data.childrenCount || 0 }}人</span>
            </span>
          </template>
        </tree-panel>

        <div class="org-sidebar-guide">
          <div class="org-sidebar-guide__stats">
            <div class="org-sidebar-guide__stat">
              <span>总人数</span>
              <strong>{{ dashboard.totalCount || 0 }}</strong>
            </div>
            <div class="org-sidebar-guide__stat">
              <span>启用</span>
              <strong>{{ dashboard.enabledCount || 0 }}</strong>
            </div>
            <div class="org-sidebar-guide__stat">
              <span>在岗</span>
              <strong>{{ dashboard.activeCount || 0 }}</strong>
            </div>
          </div>
          <div class="org-sidebar-guide__chart-section">
            <div class="org-sidebar-guide__chart-head">
              <span>组织层级分布</span>
              <em>当前筛选下账号构成</em>
            </div>
            <insight-donut-chart
              class-name="sidebar-donut-chart"
              height="210px"
              title="组织层级分布"
              center-label="组织账号"
              :series-data="levelChartData"
              :colors="['#2f6df6', '#4bbf8a', '#ffb648', '#ff7d6b', '#7e8ba0', '#8a6df4']"
            />
            <div class="org-sidebar-guide__legend">
              <div v-for="item in levelInsightItems" :key="item.name" class="org-sidebar-guide__legend-item">
                <div class="org-sidebar-guide__legend-meta">
                  <span class="org-sidebar-guide__legend-dot" :style="{ background: item.color }"></span>
                  <span>{{ item.name }}</span>
                </div>
                <strong>{{ item.value }}</strong>
              </div>
            </div>
          </div>
          <div class="org-sidebar-guide__chart-section secondary">
            <div class="org-sidebar-guide__chart-head">
              <span>在岗状态分布</span>
              <em>启用与在岗情况快速总结</em>
            </div>
            <insight-donut-chart
              class-name="sidebar-donut-chart"
              height="190px"
              title="在岗状态分布"
              center-label="在岗成员"
              :series-data="staffingChartData"
              :colors="['#58c27d', '#ffb648']"
            />
            <div class="org-sidebar-guide__status-summary">
              <div class="org-sidebar-guide__status-pill">
                <span>启用率</span>
                <strong>{{ enabledRateText }}</strong>
              </div>
              <div class="org-sidebar-guide__status-pill success">
                <span>在岗率</span>
                <strong>{{ activeRateText }}</strong>
              </div>
            </div>
            <div class="org-sidebar-guide__status-grid">
              <div v-for="item in statusInsightItems" :key="item.name" class="org-sidebar-guide__status-item">
                <span>{{ item.name }}</span>
                <strong>{{ item.value }}</strong>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="org-main">
      <div class="summary-grid">
        <el-card shadow="hover" class="summary-card accent-blue">
          <div class="summary-label">组织总人数</div>
          <div class="summary-value">{{ dashboard.totalCount || 0 }}</div>
          <div class="summary-foot">总部到业务员六级账号总量</div>
        </el-card>
        <el-card shadow="hover" class="summary-card accent-green">
          <div class="summary-label">启用账号</div>
          <div class="summary-value">{{ dashboard.enabledCount || 0 }}</div>
          <div class="summary-foot">当前可正常使用的组织账号</div>
        </el-card>
        <el-card shadow="hover" class="summary-card accent-red">
          <div class="summary-label">冻结账号</div>
          <div class="summary-value">{{ dashboard.disabledCount || 0 }}</div>
          <div class="summary-foot">已停用或需限制访问的账号</div>
        </el-card>
        <el-card shadow="hover" class="summary-card accent-orange">
          <div class="summary-label">在岗人员</div>
          <div class="summary-value">{{ dashboard.activeCount || 0 }}</div>
          <div class="summary-foot">在岗状态为“正常在岗”的成员</div>
        </el-card>
      </div>

      <el-card shadow="never" class="level-card">
        <div class="level-strip">
          <div class="level-strip__intro">
            <span>层级平铺速览</span>
            <em>总部以下五级账号概览</em>
          </div>
          <div class="level-pill-grid">
            <div
              v-for="item in levelSummaryItems"
              :key="item.key"
              class="level-pill"
              :style="{ '--level-pill-accent': item.color }"
            >
              <span class="level-pill__label">
                <i class="level-pill__dot"></i>
                {{ item.label }}
              </span>
              <strong>{{ item.value }}</strong>
            </div>
          </div>
        </div>
      </el-card>

      <el-card shadow="never" class="main-card">
        <el-tabs v-model="activeTab" @tab-click="handleTabChange">
          <el-tab-pane label="组织成员" name="members">
            <el-form ref="queryForm" :model="queryParams" size="small" :inline="true" label-width="84px" v-show="showSearch">
              <el-form-item label="关键词">
                <el-input v-model="queryParams.keyword" placeholder="姓名 / 账号 / 上级" clearable @keyup.enter.native="handleMemberQuery" />
              </el-form-item>
              <el-form-item label="手机号">
                <el-input v-model="queryParams.phone" placeholder="请输入手机号" clearable @keyup.enter.native="handleMemberQuery" />
              </el-form-item>
              <el-form-item label="层级">
                <el-select v-model="queryParams.level" placeholder="请选择层级" clearable>
                  <el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
              </el-form-item>
              <el-form-item label="账号状态">
                <el-select v-model="queryParams.status" placeholder="请选择状态" clearable>
                  <el-option v-for="item in statusOptions" :key="String(item.value)" :label="item.label" :value="item.value" />
                </el-select>
              </el-form-item>
              <el-form-item label="在岗状态">
                <el-select v-model="queryParams.jobStatus" placeholder="请选择在岗状态" clearable>
                  <el-option v-for="item in jobStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
              </el-form-item>
              <el-form-item>
                <el-button type="primary" icon="el-icon-search" size="mini" @click="handleMemberQuery">搜索</el-button>
                <el-button icon="el-icon-refresh" size="mini" @click="resetMemberQuery">重置</el-button>
              </el-form-item>
            </el-form>

            <el-row :gutter="10" class="mb12">
              <el-col :span="1.5">
                <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd" v-hasPermi="['dist:user:add']">新增账号</el-button>
              </el-col>
              <right-toolbar :showSearch.sync="showSearch" @queryTable="getMemberList" />
            </el-row>

            <el-table v-loading="loading" :data="memberList">
              <el-table-column label="账号" min-width="140" prop="username" />
              <el-table-column label="姓名" min-width="120" prop="realName" />
              <el-table-column label="手机号" min-width="130" prop="phone" />
              <el-table-column label="层级" min-width="110">
                <template slot-scope="scope">
                  <span>{{ formatLevel(scope.row.level) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="在岗状态" width="110" align="center">
                <template slot-scope="scope">
                  <el-tag size="small" :type="jobStatusTagType(scope.row.jobStatus)">{{ formatJobStatus(scope.row.jobStatus) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="账号状态" width="100" align="center">
                <template slot-scope="scope">
                  <el-tag size="small" :type="scope.row.status ? 'danger' : 'success'">{{ scope.row.status ? '停用' : '启用' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="创建时间" width="170" align="center">
                <template slot-scope="scope">
                  <span>{{ parseTime(scope.row.createTime) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="250" align="center" fixed="right">
                <template slot-scope="scope">
                  <el-button
                    v-if="scope.row.roleType === 'salesman' && scope.row.jobStatus === 'pending'"
                    size="mini"
                    type="text"
                    icon="el-icon-circle-check"
                    @click="handleJobAudit(scope.row)"
                    v-hasPermi="['dist:user:edit']"
                  >审核</el-button>
                  <el-button size="mini" type="text" @click="handleEdit(scope.row)" v-hasPermi="['dist:user:edit']">编辑</el-button>
                  <el-button size="mini" type="text" icon="el-icon-key" @click="handleResetPassword(scope.row)" v-hasPermi="['dist:user:edit']">修改密码</el-button>
                  <el-button size="mini" type="text" @click="handleDelete(scope.row)" v-hasPermi="['dist:user:remove']">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
            <pagination
              v-show="memberTotal > 0"
              :total="memberTotal"
              :page.sync="queryParams.pageNum"
              :limit.sync="queryParams.pageSize"
              @pagination="getMemberList"
            />
          </el-tab-pane>
        </el-tabs>
      </el-card>
      <el-dialog :title="memberDialogTitle" :visible.sync="memberDialogOpen" width="720px" append-to-body>
        <el-form ref="memberForm" :model="form" :rules="memberRules" label-width="100px" class="member-dialog-form" autocomplete="off">
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="账号" prop="username"><el-input v-model="form.username" :disabled="!!agentContext" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="姓名" prop="realName"><el-input v-model="form.realName" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="手机号" prop="phone"><el-input v-model="form.phone" type="tel" inputmode="numeric" maxlength="11" placeholder="请输入11位手机号" @input="handlePhoneInput" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="邮箱"><el-input v-model="form.email" /></el-form-item></el-col>
            <el-col v-if="!form.id" :span="12"><el-form-item class="member-dialog-form__item" label="登录密码" prop="password"><el-input v-model="form.password" type="password" show-password autocomplete="new-password" maxlength="20" /></el-form-item></el-col>
            <el-col v-if="!form.id" :span="12"><el-form-item class="member-dialog-form__item" label="确认密码" prop="confirmPassword"><el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" maxlength="20" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="角色类型" prop="roleType"><el-select v-model="form.roleType" :disabled="!!agentContext" @change="handleRoleTypeChange"><el-option v-for="item in roleTypeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="组织层级" prop="level"><el-select v-model="form.level" :disabled="!!agentContext" @change="handleLevelChange"><el-option v-for="item in levelOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
            <el-col :span="12"><el-form-item class="member-dialog-form__item" label="上级账号" prop="parentId"><el-select v-model="form.parentId" clearable :disabled="!!agentContext" :placeholder="form.id ? '编辑时可不绑定上级账号' : (isUnassignedStore ? '无代理区域可留空' : '请选择上级账号')"><el-option v-for="item in parentOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item></el-col>
            <el-col v-if="!(form.roleType === 'store' && !form.id)" :span="12"><el-form-item class="member-dialog-form__item" label="代表主体" prop="companyId"><el-select v-model="form.companyId" clearable filterable :disabled="!!agentContext" placeholder="请选择代表主体"><el-option v-for="item in companyOptionsForForm" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item></el-col>
            <el-col :span="12">
              <el-form-item class="member-dialog-form__item" label="账号状态" prop="status">
                <el-radio-group v-model="form.status" size="small" class="account-status-control">
                  <el-radio-button :label="false">启用</el-radio-button>
                  <el-radio-button :label="true">停用</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </el-col>
            <el-col v-if="agentContext" :span="24"><el-form-item class="member-dialog-form__item" label="申请区域"><span class="agent-region-preview">{{ [form.provinceName, form.cityName, form.districtName].filter(Boolean).join(' / ') || '-' }}</span></el-form-item></el-col>
            <el-col v-if="form.roleType === 'salesman' || (form.roleType === 'store' && form.id)" :span="12"><el-form-item class="member-dialog-form__item" label="所属门店" prop="storeId"><el-select v-model="form.storeId" filterable placeholder="请选择门店"><el-option v-for="item in storeOptions" :key="item.id" :label="item.storeName" :value="item.id" /></el-select></el-form-item></el-col>
            <template v-if="form.roleType === 'store' && !form.id">
              <el-col :span="12"><el-form-item class="member-dialog-form__item" label="门店名称" prop="storeName"><el-input v-model="form.storeName" maxlength="100" /></el-form-item></el-col>
              <el-col :span="24" class="store-address-field">
                <el-form-item class="member-dialog-form__item" label="门店经营地址" prop="storeRegion">
                  <el-cascader
                    v-model="form.storeRegion"
                    class="store-region-picker"
                    :options="regionOptions"
                    :props="regionProps"
                    filterable
                    clearable
                    placeholder="请先选择省、市（区县可选）"
                    @change="handleStoreRegionChange"
                  />
                </el-form-item>
              </el-col>
              <el-col :span="24">
                <el-form-item class="member-dialog-form__item store-address-detail" label="详细地址" prop="storeLocation">
                  <el-input v-model.trim="form.storeLocationDetail" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="请输入道路、街道、楼栋、门牌号等具体地址" />
                  <div class="store-address-preview"><span class="store-address-preview__label">完整地址</span><span class="store-address-preview__value">{{ storeFullAddress || '选择省市并填写详细地址后自动生成' }}</span></div>
                </el-form-item>
              </el-col>
              <el-col :span="24">
                <div class="store-map-panel">
                  <div class="store-map-panel__head"><span class="store-map-panel__title">地图定位</span><el-button type="primary" plain size="mini" icon="el-icon-location" :loading="mapLoading" :disabled="!storeFullAddress" @click="resolveStoreAddress">解析地址</el-button></div>
                  <div v-if="mapStatus === 'success'" class="store-map-result store-map-result--success"><i class="el-icon-success" aria-hidden="true" /><span>已定位：{{ mapResult.fullAddress || storeFullAddress }}</span><span v-if="mapResult.location" class="store-map-result__coordinates">坐标 {{ mapResult.location }}</span><a v-if="mapResult.location" class="store-map-result__link" :href="mapViewUrl" target="_blank" rel="noopener">在地图中查看</a></div>
                  <div v-else-if="mapStatus === 'error'" class="store-map-result store-map-result--error"><i class="el-icon-warning-outline" aria-hidden="true" /><span>{{ mapMessage }}</span></div>
                  <div v-else class="store-map-result store-map-result--idle">填写地址后可解析地图位置，解析失败不影响保存。</div>
                </div>
              </el-col>
              <el-col :span="24">
                <el-form-item label="签约证明">
                  <file-upload v-model="form.storeContractUrl" :limit="1" :file-size="10" :file-type="['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png']" />
                  <div class="form-tip">非必填。未上传时合同状态为“未上传”，上传后进入“待审核”，也可稍后在分销门店管理中补传。</div>
                </el-form-item>
              </el-col>
              <el-col :span="24">
                <el-form-item label="推荐人">
                  <el-select
                    v-model="form.storeReferrerUserId"
                    ref="storeReferrerSelect"
                    filterable
                    clearable
                    :filter-method="filterStoreReferrerOptions"
                    popper-class="referrer-select-popper"
                    placeholder="可选择业务员、门店或车主"
                    no-data-text="暂无可选推荐人"
                    no-match-text="未找到匹配的推荐人"
                    @visible-change="handleStoreReferrerVisibleChange"
                  >
                    <el-option-group v-for="group in storeReferrerGroups" :key="group.roleType" :label="`${group.label}（${group.options.length}）`">
                      <el-option v-for="item in group.options" :key="item.id" :label="item.label" :value="item.id" />
                    </el-option-group>
                  </el-select>
                  <div class="form-tip">业务员荐店默认奖励 10000 元，门店荐店默认奖励 30000 元；新门店签署合作合同后生效并释放奖励。</div>
                </el-form-item>
              </el-col>
            </template>
            <el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" /></el-form-item></el-col>
          </el-row>
        </el-form>
        <div slot="footer"><el-button @click="memberDialogOpen = false">取消</el-button><el-button type="primary" @click="submitMemberForm">确定</el-button></div>
      </el-dialog>
      <el-dialog title="修改 App 登录密码" :visible.sync="passwordDialogOpen" width="480px" append-to-body @closed="resetPasswordDialog">
        <el-form ref="passwordForm" :model="passwordForm" :rules="passwordRules" label-width="100px">
          <el-alert :title="`正在修改“${passwordTargetName}”的登录密码`" type="warning" :closable="false" show-icon class="mb12" />
          <el-form-item label="新密码" prop="password">
            <el-input v-model="passwordForm.password" type="password" show-password autocomplete="new-password" maxlength="20" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="passwordForm.confirmPassword" type="password" show-password autocomplete="new-password" maxlength="20" />
          </el-form-item>
        </el-form>
        <div slot="footer"><el-button @click="passwordDialogOpen = false">取消</el-button><el-button type="danger" @click="submitPasswordForm">修改密码</el-button></div>
      </el-dialog>
      <el-dialog title="审核业务员" :visible.sync="jobAuditDialogOpen" width="500px" append-to-body @closed="resetJobAuditDialog">
        <el-alert
          :title="`正在审核“${jobAuditTargetName}”的业务员在岗资格`"
          type="info"
          :closable="false"
          show-icon
          class="mb12"
        />
        <el-form ref="jobAuditForm" :model="jobAuditForm" :rules="jobAuditRules" label-width="84px">
          <el-form-item label="审核结论" prop="decision">
            <el-radio-group v-model="jobAuditForm.decision">
              <el-radio label="approved">审核通过</el-radio>
              <el-radio label="rejected">审核驳回</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="审核说明" prop="remark">
            <el-input
              v-model="jobAuditForm.remark"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              :placeholder="jobAuditForm.decision === 'rejected' ? '请填写驳回原因' : '可填写审核备注'"
            />
          </el-form-item>
        </el-form>
        <div slot="footer">
          <el-button :disabled="jobAuditSubmitting" @click="jobAuditDialogOpen = false">取消</el-button>
          <el-button type="primary" :loading="jobAuditSubmitting" @click="submitJobAudit">确认审核</el-button>
        </div>
      </el-dialog>
    </div>
  </div>
</template>
<script>
import {
  addDistUser,
  deleteDistUser,
  getDistUser,
  getDistUserArchive,
  getDistUserDashboard,
  getDistUserParentOptions,
  getDistUserStoreReferrerOptions,
  getDistUserTreeEntry,
  getDistUserTreeChildren,
  searchDistUserTree,
  refreshDistUserOrganization,
  listDistUser,
  listDistUserChangeLog,
  resetDistUserPassword,
  updateDistUser,
  updateDistUserEmployee,
  updateDistUserParent,
  updateDistUserRegion,
  updateDistUserStatus
} from '@/api/dist/user'
import { listDistStoreAll } from '@/api/dist/store'
import { listDistCompanyOptions } from '@/api/dist/company'
import { createStoreAgentUpgradeAccount } from '@/api/dist/storeAgentUpgrade'
import InsightDonutChart from './InsightDonutChart'
import TreePanel from '@/components/TreePanel'
import { phoneRule, lengthRule } from '@/utils/dist-form-rules'
import { regionData, codeToText } from 'element-china-area-data'
import { geocodeAddress } from '@/api/map'

export default {
  name: 'DistUserAdmin',
  components: { InsightDonutChart, TreePanel },
  data() {
    return {
      showSearch: true,
      activeTab: 'members',
      loading: false,
      logLoading: false,
      treeLoading: false,
      archiveLoading: false,
      selectedTreeLabel: '全部组织',
      dashboard: {},
      treeData: [],
      treeMode: 'FULL',
      treeExpandedKeys: [],
      treeSearchTimer: null,
      treeSearchKeyword: '',
      memberList: [],
      memberTotal: 0,
      logList: [],
      logTotal: 0,
      parentOptions: [],
      storeOptions: [],
      companyOptions: [],
      agentContext: null,
      storeReferrerOptions: [],
      storeReferrerQuery: '',
      memberDialogOpen: false,
      memberDialogTitle: '',
      passwordDialogOpen: false,
      passwordTargetName: '',
      jobAuditDialogOpen: false,
      jobAuditSubmitting: false,
      jobAuditTargetName: '',
      parentDialogOpen: false,
      regionDialogOpen: false,
      statusDialogOpen: false,
      archiveDialogOpen: false,
      regionOptions: regionData,
      regionProps: { value: 'value', label: 'label', children: 'children', emitPath: true, checkStrictly: true },
      mapLoading: false,
      mapStatus: 'idle',
      mapMessage: '',
      mapResult: {},
      treeProps: {
        children: 'children',
        label: 'label'
      },
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        phone: undefined,
        level: undefined,
        status: undefined,
        jobStatus: undefined,
        treeNodeId: undefined
      },
      logQueryParams: {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        changeType: undefined,
        treeNodeId: undefined
      },
      form: this.getEmptyForm(),
      passwordForm: {
        id: undefined,
        password: '',
        confirmPassword: ''
      },
      jobAuditForm: {
        id: undefined,
        status: false,
        decision: 'approved',
        remark: undefined
      },
      parentForm: {
        id: undefined,
        parentId: undefined,
        remark: undefined
      },
      regionForm: {
        id: undefined,
        provinceName: undefined,
        cityName: undefined,
        districtName: undefined,
        provinceCode: undefined,
        cityCode: undefined,
        districtCode: undefined,
        cascadeToChildren: true,
        remark: undefined
      },
      statusForm: {
        id: undefined,
        status: false,
        jobStatus: 'active',
        remark: undefined
      },
      archiveData: {
        profile: {},
        upline: [],
        subordinates: [],
        recentLogs: []
      },
      roleTypeOptions: [
        { label: '业务员', value: 'salesman', level: 1 },
        { label: '门店', value: 'store', level: 2 },
        { label: '区县代', value: 'district_agent', level: 3 },
        { label: '市代', value: 'city_agent', level: 4 },
        { label: '省代', value: 'province_agent', level: 5 },
        { label: '总部', value: 'admin', level: 6 }
      ],
      levelOptions: [
        { label: '业务员', value: 1, roleType: 'salesman' },
        { label: '门店', value: 2, roleType: 'store' },
        { label: '区县代', value: 3, roleType: 'district_agent' },
        { label: '市代', value: 4, roleType: 'city_agent' },
        { label: '省代', value: 5, roleType: 'province_agent' },
        { label: '总部', value: 6, roleType: 'admin' }
      ],
      statusOptions: [
        { label: '启用', value: false },
        { label: '停用', value: true }
      ],
      jobStatusOptions: [
        { label: '正常在岗', value: 'active' },
        { label: '暂停在岗', value: 'suspended' },
        { label: '迁移中', value: 'transferred' },
        { label: '已离岗', value: 'left' },
        { label: '待审核', value: 'pending' },
        { label: '已拒绝', value: 'rejected' },
        { label: '待签合同', value: 'pending_contract' },
        { label: '待设置密码', value: 'pending_password' }
      ],
      changeTypeOptions: [
        { label: '新增账号', value: 'CREATE' },
        { label: '编辑档案', value: 'PROFILE_UPDATE' },
        { label: '上下级绑定', value: 'PARENT_BIND' },
        { label: '区域调整', value: 'REGION_UPDATE' },
        { label: '区域级联', value: 'REGION_CASCADE' },
        { label: '状态调整', value: 'STATUS_UPDATE' },
        { label: '正式员工', value: 'EMPLOYEE_FLAG' },
        { label: '重置登录密码', value: 'PASSWORD_RESET' },
        { label: '删除账号', value: 'DELETE' }
      ],
      // 会员表单校验规则：
      // - username/realName：必填 + 长度上限（账号 32、姓名 32）
      // - phone：必填 + 11 位手机号正则
      // - roleType/level/jobStatus：必选（change 触发）
      // - parentId：新增门店可为空（用于尚未配置区域代理的区域），编辑已有账号时可暂不绑定上级
      // - status：账号状态必选（Boolean，true 停用 / false 启用，必须有值）
      memberRules: {
        username: [
          { required: true, message: '请输入账号名称', trigger: 'blur' },
          ...lengthRule('账号名称', 32)
        ],
        realName: [
          { required: true, message: '请输入真实姓名', trigger: 'blur' },
          ...lengthRule('真实姓名', 32)
        ],
        phone: phoneRule(),
        password: [
          {
            validator: (rule, value, callback) => {
              if (this.form.id) return callback()
              if (!value) return callback(new Error('请输入登录密码'))
              if (value.length < 6 || value.length > 20) return callback(new Error('密码长度必须在6到20位之间'))
              callback()
            },
            trigger: 'blur'
          }
        ],
        confirmPassword: [
          {
            validator: (rule, value, callback) => {
              if (this.form.id) return callback()
              if (!value) return callback(new Error('请再次输入登录密码'))
              if (value !== this.form.password) return callback(new Error('两次输入的密码不一致'))
              callback()
            },
            trigger: 'blur'
          }
        ],
        roleType: [{ required: true, message: '请选择角色类型', trigger: 'change' }],
        level: [{ required: true, message: '请选择组织层级', trigger: 'change' }],
        companyId: [{ validator: (rule, value, callback) => this.form.roleType === 'store' && !this.form.id ? callback() : value ? callback() : callback(new Error('请选择账号代表的公司主体')), trigger: 'change' }],
        storeId: [{ validator: (rule, value, callback) => (this.form.roleType === 'salesman' || (this.form.roleType === 'store' && this.form.id)) && !value ? callback(new Error('请选择所属门店')) : callback(), trigger: 'change' }],
        storeName: [{ validator: (rule, value, callback) => this.form.roleType === 'store' && !this.form.id && !value ? callback(new Error('请输入门店名称')) : callback(), trigger: 'blur' }],
        storeRegion: [{ validator: (rule, value, callback) => {
          if (this.form.roleType !== 'store' || this.form.id) return callback()
          if (!Array.isArray(value) || value.length < 2) return callback(new Error('请选择省份和城市'))
          callback()
        }, trigger: 'change' }],
        storeLocation: [{ validator: (rule, value, callback) => this.form.roleType === 'store' && !this.form.id && !String(this.form.storeLocationDetail || '').trim() ? callback(new Error('请输入详细门店地址')) : callback(), trigger: 'blur' }],
        jobStatus: [{ required: true, message: '请选择在岗状态', trigger: 'change' }],
        parentId: [
          {
            validator: (rule, value, callback) => {
              // 编辑档案不强制调整组织关系；上级绑定由独立的“绑定上下级”操作维护。
              if (this.form.id) {
                return callback()
              }
              // 总部和新增门店（允许暂未配置区域代理）无上级账号时均可通过校验。
              if (Number(this.form.level) === 6 || this.isUnassignedStore) {
                return callback()
              }
              // 非总部账号必须有上级，否则无法挂载到组织树
              if (value === undefined || value === null || value === '') {
                return callback(new Error('请选择上级账号'))
              }
              callback()
            },
            trigger: 'change'
          }
        ],
        status: [
          {
            required: true,
            validator: (rule, value, callback) => {
              // Boolean 字段：true 停用 / false 启用，仅 null/undefined 视为未选
              if (value === undefined || value === null) {
                return callback(new Error('请选择账号状态'))
              }
              callback()
            },
            trigger: 'change'
          }
        ]
      },
      passwordRules: {
        password: [
          { required: true, message: '请输入新密码', trigger: 'blur' },
          { min: 6, max: 20, message: '密码长度必须在6到20位之间', trigger: 'blur' }
        ],
        confirmPassword: [
          { required: true, message: '请再次输入新密码', trigger: 'blur' },
          {
            validator: (rule, value, callback) => {
              if (value !== this.passwordForm.password) return callback(new Error('两次输入的密码不一致'))
              callback()
            },
            trigger: 'blur'
          }
        ]
      },
      jobAuditRules: {
        decision: [{ required: true, message: '请选择审核结论', trigger: 'change' }],
        remark: [{
          validator: (rule, value, callback) => {
            if (this.jobAuditForm.decision === 'rejected' && !String(value || '').trim()) {
              return callback(new Error('请填写驳回原因'))
            }
            callback()
          },
          trigger: 'blur'
        }]
      }
    }
  },
  computed: {
    isUnassignedStore() {
      return this.form.roleType === 'store' && (!this.form.id || !this.form.parentId)
    },
    headquartersCount() {
      const total = Number(this.dashboard.totalCount || 0)
      const downstreamTotal =
        Number(this.dashboard.provinceCount || 0) +
        Number(this.dashboard.cityCount || 0) +
        Number(this.dashboard.districtCount || 0) +
        Number(this.dashboard.storeCount || 0) +
        Number(this.dashboard.salesmanCount || 0)
      return Math.max(total - downstreamTotal, 0)
    },
    levelInsightItems() {
      return [
        { name: '总部', value: this.headquartersCount, color: '#2f6df6' },
        { name: '省代', value: Number(this.dashboard.provinceCount || 0), color: '#4bbf8a' },
        { name: '市代', value: Number(this.dashboard.cityCount || 0), color: '#ffb648' },
        { name: '区县代', value: Number(this.dashboard.districtCount || 0), color: '#ff7d6b' },
        { name: '门店', value: Number(this.dashboard.storeCount || 0), color: '#7e8ba0' },
        { name: '业务员', value: Number(this.dashboard.salesmanCount || 0), color: '#8a6df4' }
      ]
    },
    levelSummaryItems() {
      return [
        { key: 'province', label: '省代', value: Number(this.dashboard.provinceCount || 0), color: '#4bbf8a' },
        { key: 'city', label: '市代', value: Number(this.dashboard.cityCount || 0), color: '#ffb648' },
        { key: 'district', label: '区县代', value: Number(this.dashboard.districtCount || 0), color: '#ff7d6b' },
        { key: 'store', label: '门店', value: Number(this.dashboard.storeCount || 0), color: '#7e8ba0' },
        { key: 'salesman', label: '业务员', value: Number(this.dashboard.salesmanCount || 0), color: '#8a6df4' }
      ]
    },
    levelChartData() {
      return this.levelInsightItems.filter(item => item.value > 0).map(item => ({
        name: item.name,
        value: item.value
      }))
    },
    staffingChartData() {
      const total = Number(this.dashboard.totalCount || 0)
      const active = Number(this.dashboard.activeCount || 0)
      const inactive = Math.max(total - active, 0)
      return [
        { name: '在岗', value: active },
        { name: '非在岗', value: inactive }
      ].filter(item => item.value > 0)
    },
    statusInsightItems() {
      const total = Number(this.dashboard.totalCount || 0)
      const active = Number(this.dashboard.activeCount || 0)
      return [
        { name: '启用', value: Number(this.dashboard.enabledCount || 0) },
        { name: '停用', value: Number(this.dashboard.disabledCount || 0) },
        { name: '在岗', value: active },
        { name: '非在岗', value: Math.max(total - active, 0) }
      ]
    },
    enabledRate() {
      return this.toPercent(this.dashboard.enabledCount, this.dashboard.totalCount)
    },
    activeRate() {
      return this.toPercent(this.dashboard.activeCount, this.dashboard.totalCount)
    },
    enabledRateText() {
      return `${this.enabledRate}%`
    },
    activeRateText() {
      return `${this.activeRate}%`
    },
    storeFullAddress() {
      const names = Array.isArray(this.form.storeRegion) ? this.form.storeRegion.map(code => codeToText[code]).filter(Boolean) : []
      const region = names.filter((name, index) => index === 0 || name !== names[index - 1])
      const detail = String(this.form.storeLocationDetail || '').trim()
      return [...region, detail].filter(Boolean).join('')
    },
    mapViewUrl() {
      if (!this.mapResult.location) return ''
      return `https://uri.amap.com/marker?position=${encodeURIComponent(this.mapResult.location)}&name=${encodeURIComponent(this.mapResult.fullAddress || this.storeFullAddress)}`
    },
    companyOptionsForForm() {
      const typeByLevel = { 1: 'store', 2: 'store', 3: 'district', 4: 'city', 5: 'province', 6: 'group' }
      const expectedType = typeByLevel[Number(this.form.level)]
      const parent = this.parentOptions.find(item => item.id === this.form.parentId)
      return this.companyOptions.filter(item => {
        if (item.companyType !== expectedType) return false
        if (Number(this.form.level) === 6) return !item.parentId
        if (!parent || !parent.companyId) return true
        if (Number(this.form.level) === 1) return item.id === parent.companyId
        return item.parentId === parent.companyId
      })
    },
    storeReferrerGroups() {
      const groupDefinitions = [
        { roleType: 'salesman', label: '业务员' },
        { roleType: 'store', label: '门店' },
        { roleType: 'owner', label: '车主' }
      ]
      const query = String(this.storeReferrerQuery || '').trim().toLowerCase()
      return groupDefinitions.map(group => {
        const options = this.storeReferrerOptions.filter(item => {
          if (this.getStoreReferrerRoleType(item) !== group.roleType) {
            return false
          }
          if (!query) {
            return true
          }
          const searchable = [
            item.realName,
            item.username,
            item.phone,
            item.label,
            this.getStoreReferrerRoleLabel(item)
          ].filter(Boolean).join(' ').toLowerCase()
          return searchable.includes(query)
        })
        return { ...group, options }
      }).filter(group => group.options.length > 0)
    }
  },
  created() {
    this.bootstrap()
    if (this.$route.query.action === 'add-store') {
      this.$nextTick(() => this.handleAdd('store'))
    } else if (this.$route.query.action === 'add-agent') {
      this.$nextTick(() => this.handleAddAgentFromRoute())
    }
  },
  methods: {
    bootstrap() {
      this.loadDashboard()
      this.loadTree()
      this.loadStoreOptions()
      this.loadCompanyOptions()
      this.getMemberList()
    },
    getOrgTreePanel() {
      const treePanel = this.$refs.orgTreeRef
      return treePanel && typeof treePanel.setCurrentKey === 'function' ? treePanel : null
    },
    getEmptyForm(withDefaultPassword = true) {
      return {
        id: undefined,
        username: undefined,
        realName: undefined,
        phone: undefined,
        email: undefined,
        password: withDefaultPassword ? '123456' : undefined,
        confirmPassword: withDefaultPassword ? '123456' : undefined,
        roleType: 'salesman',
        level: 1,
        parentId: undefined,
        storeId: undefined,
        storeName: undefined,
        storeLocation: undefined,
        storeLocationDetail: undefined,
        storeRegion: [],
        storeContractUrl: undefined,
        storeReferrerUserId: undefined,
        companyId: undefined,
        status: false,
        jobStatus: 'active',
        provinceName: undefined,
        cityName: undefined,
        districtName: undefined,
        isStoreEmployee: false,
        remark: undefined
      }
    },
    toBoolean(value) {
      return value === true || value === 1 || value === '1' || value === 'true'
    },
    toPercent(value, total) {
      const denominator = Number(total || 0)
      if (!denominator) {
        return 0
      }
      return Number(((Number(value || 0) / denominator) * 100).toFixed(1))
    },
    normalizeMemberRow(row) {
      return {
        ...row,
        level: row.level !== undefined && row.level !== null ? Number(row.level) : undefined,
        status: this.toBoolean(row.status),
        isStoreEmployee: this.toBoolean(row.isStoreEmployee)
      }
    },
    loadDashboard() {
      getDistUserDashboard().then(response => {
        this.dashboard = response.data || {}
      })
    },
    loadTree() {
      this.treeLoading = true
      getDistUserTreeEntry().then(response => {
        const result = response.data || {}
        this.treeMode = result.mode || 'FULL'
        this.treeExpandedKeys = result.expandedNodeIds || []
        this.treeSearchKeyword = ''
        this.treeData = result.nodes || []
        this.$nextTick(() => {
          const treePanel = this.getOrgTreePanel()
          if (treePanel) {
            treePanel.setCurrentKey(this.queryParams.treeNodeId || null)
          }
        })
      }).finally(() => {
        this.treeLoading = false
      })
    },
    treeFilterMethod(value, data) {
      if (this.treeMode === 'LAZY') {
        return true
      }
      if (!value) return true
      return data.label && data.label.indexOf(value) !== -1
    },
    loadTreeChildren(node, resolve) {
      const data = node && node.data
      if (!data || data.childrenLoaded || (data.placeholder && !data.hasChildren)) {
        resolve(data && data.children ? data.children : [])
        return
      }
      const params = data.placeholder
        ? {
            placeholder: true,
            placeholderType: data.placeholderType,
            provinceName: data.provinceName,
            cityName: data.cityName,
            districtName: data.districtName
          }
        : { parentId: data.id }
      getDistUserTreeChildren(params).then(response => {
        data.childrenLoaded = true
        data.children = response.data || []
        data.hasChildren = data.children.length > 0
        data.leaf = !data.hasChildren
        resolve(data.children)
      }).catch(() => {
        // Element UI 2.x 没有 reject 回调，重置 Node 状态后允许下一次展开重试。
        data.childrenLoaded = false
        data.leaf = false
        data.hasChildren = true
        if (node) {
          node.loaded = false
          node.loading = false
        }
        resolve([])
      })
    },
    handleTreeSearch(keyword) {
      const value = String(keyword || '').trim()
      this.treeSearchKeyword = value
      if (this.treeMode !== 'LAZY') {
        return
      }
      if (this.treeSearchTimer) {
        clearTimeout(this.treeSearchTimer)
        this.treeSearchTimer = null
      }
      if (value.length < 2) {
        if (!value) {
          this.loadTree()
        }
        return
      }
      this.treeSearchTimer = setTimeout(() => {
        searchDistUserTree({ keyword: value, pageNum: 1, pageSize: 50 }).then(response => {
          const result = response.data || {}
          this.treeData = result.nodes || []
          this.treeExpandedKeys = []
          if (result.truncated) {
            this.$message.warning('搜索结果超过50条，仅展示前50条')
          }
        }).catch(() => {
          this.$message.error('组织树搜索失败，请重试')
        }).finally(() => {
          this.treeSearchTimer = null
        })
      }, 300)
    },
    refreshOrganization() {
      this.treeLoading = true
      refreshDistUserOrganization().then(response => {
        const result = response.data || {}
        const unresolved = Number(result.unresolvedStoreCount || 0)
        const message = `组织关系已刷新，调整主体 ${result.companyChanges || 0} 个，代理 ${result.agentChanges || 0} 个，门店 ${result.storeChanges || 0} 个`
        this.$message.success(unresolved > 0 ? `${message}；${unresolved} 个门店因区域或绑定资料不完整未调整` : message)
        this.loadTree()
        this.loadDashboard()
        this.getMemberList()
      }).finally(() => {
        this.treeLoading = false
      })
    },
    loadStoreOptions() {
      listDistStoreAll().then(response => {
        this.storeOptions = response.data || []
      })
    },
    loadStoreReferrerOptions() {
      getDistUserStoreReferrerOptions().then(response => {
        this.storeReferrerOptions = response.data || []
      })
    },
    filterStoreReferrerOptions(query) {
      this.storeReferrerQuery = query || ''
      const matchedCount = this.storeReferrerGroups.reduce((count, group) => count + group.options.length, 0)
      if (this.$refs.storeReferrerSelect) {
        this.$refs.storeReferrerSelect.filteredOptionsCount = matchedCount
      }
    },
    handleStoreReferrerVisibleChange(visible) {
      if (!visible) {
        this.storeReferrerQuery = ''
      }
    },
    getStoreReferrerRoleType(item) {
      if (item && item.roleType) {
        return item.roleType
      }
      const levelRoleMap = { 0: 'owner', 1: 'salesman', 2: 'store' }
      return levelRoleMap[item && item.level] || ''
    },
    getStoreReferrerRoleLabel(item) {
      const roleLabels = { owner: '车主', salesman: '业务员', store: '门店' }
      return roleLabels[this.getStoreReferrerRoleType(item)] || ''
    },
    loadCompanyOptions() {
      listDistCompanyOptions().then(response => {
        this.companyOptions = response.data || []
      })
    },
    getMemberList() {
      this.loading = true
      listDistUser(this.queryParams).then(response => {
        const page = response.data || {}
        this.memberList = (page.records || []).map(this.normalizeMemberRow)
        this.memberTotal = page.total || 0
      }).finally(() => {
        this.loading = false
      })
    },
    getChangeLogList() {
      this.logLoading = true
      listDistUserChangeLog(this.logQueryParams).then(response => {
        const page = response.data || {}
        this.logList = page.records || []
        this.logTotal = page.total || 0
      }).finally(() => {
        this.logLoading = false
      })
    },
    handleTabChange() {
      if (this.activeTab === 'logs') {
        this.getChangeLogList()
      }
    },
    handleTreeNodeClick(data) {
      // 缺级节点只负责表达组织路径，不对应真实账号，也不能进入成员或日志作用域查询。
      if (data && data.placeholder) {
        return
      }
      this.selectedTreeLabel = data.label
      this.queryParams.treeNodeId = data.id
      this.queryParams.pageNum = 1
      this.logQueryParams.treeNodeId = data.id
      this.logQueryParams.pageNum = 1
      this.getMemberList()
      if (this.activeTab === 'logs') {
        this.getChangeLogList()
      }
    },
    resetTreeFilter() {
      this.selectedTreeLabel = '全部组织'
      this.queryParams.treeNodeId = undefined
      this.logQueryParams.treeNodeId = undefined
      this.queryParams.pageNum = 1
      this.logQueryParams.pageNum = 1
      const treePanel = this.getOrgTreePanel()
      if (treePanel) {
        treePanel.setCurrentKey(null)
      }
      this.getMemberList()
      if (this.activeTab === 'logs') {
        this.getChangeLogList()
      }
    },
    handleMemberQuery() {
      this.queryParams.pageNum = 1
      this.getMemberList()
    },
    resetMemberQuery() {
      this.resetForm('queryForm')
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        phone: undefined,
        level: undefined,
        status: undefined,
        jobStatus: undefined,
        treeNodeId: this.queryParams.treeNodeId
      }
      this.getMemberList()
    },
    handleLogQuery() {
      this.logQueryParams.pageNum = 1
      this.getChangeLogList()
    },
    resetLogQuery() {
      this.resetForm('logQueryForm')
      this.logQueryParams = {
        pageNum: 1,
        pageSize: 10,
        keyword: undefined,
        changeType: undefined,
        treeNodeId: this.logQueryParams.treeNodeId
      }
      this.getChangeLogList()
    },
    handleAdd(roleType) {
      this.agentContext = null
      this.form = this.getEmptyForm()
      // 新增时不继承浏览器或上一次弹窗残留值，角色与层级始终从受控选项中初始化。
      this.form.roleType = roleType === 'store' ? 'store' : 'salesman'
      this.handleRoleTypeChange(this.form.roleType)
      this.memberDialogTitle = '新增组织账号'
      this.memberDialogOpen = true
      this.loadParentOptions(this.form.level, this.form.id)
      this.loadStoreReferrerOptions()
      this.$nextTick(() => {
        this.resetForm('memberForm')
        this.resetStoreMap()
      })
    },
    handleAddAgentFromRoute() {
      const query = this.$route.query || {}
      const levelMap = { district: 3, city: 4, province: 5 }
      const roleMap = { district: 'district_agent', city: 'city_agent', province: 'province_agent' }
      const level = levelMap[query.targetLevel]
      const roleType = roleMap[query.targetLevel]
      if (!query.applicationId || !level || !roleType) {
        this.$modal.msgError('申请账号上下文不完整，请从门店升级代理审核页重新操作')
        return
      }
      this.agentContext = {
        applicationId: query.applicationId,
        companyId: query.companyId ? Number(query.companyId) : undefined,
        parentId: query.parentId ? Number(query.parentId) : undefined,
        targetLevel: query.targetLevel
      }
      this.form = this.getEmptyForm(false)
      this.form.username = query.applicantUsername || ''
      this.form.realName = query.applicantName || undefined
      this.form.phone = query.applicantPhone || undefined
      this.form.roleType = roleType
      this.form.level = level
      this.form.companyId = this.agentContext.companyId
      this.form.parentId = this.agentContext.parentId
      this.form.provinceName = query.provinceName || undefined
      this.form.cityName = query.cityName || undefined
      this.form.districtName = query.districtName || undefined
      this.form.password = '123456'
      this.form.confirmPassword = '123456'
      this.memberDialogTitle = '新增代理账号'
      this.memberDialogOpen = true
      this.loadParentOptions(level, undefined)
      this.$nextTick(() => this.resetForm('memberForm'))
    },
    handleEdit(row) {
      getDistUser(row.id).then(response => {
        this.form = this.normalizeMemberRow({ ...this.getEmptyForm(false), ...(response.data || {}) })
        this.form.parentId = this.form.parentId == null ? undefined : Number(this.form.parentId)
        this.form.storeRegion = []
        this.memberDialogTitle = '编辑组织档案'
        this.memberDialogOpen = true
        this.loadParentOptions(this.form.level, this.form.id, this.form.parentId, this.form.parentName)
      })
    },
    handleResetPassword(row) {
      this.passwordTargetName = row.realName || row.username
      this.passwordForm = {
        id: row.id,
        password: '',
        confirmPassword: ''
      }
      this.passwordDialogOpen = true
      this.$nextTick(() => {
        if (this.$refs.passwordForm) this.$refs.passwordForm.clearValidate()
      })
    },
    resetPasswordDialog() {
      this.passwordTargetName = ''
      this.passwordForm = { id: undefined, password: '', confirmPassword: '' }
      if (this.$refs.passwordForm) this.$refs.passwordForm.clearValidate()
    },
    handleJobAudit(row) {
      this.jobAuditTargetName = row.realName || row.username
      this.jobAuditForm = {
        id: row.id,
        // 审核只变更在岗资格，沿用当前账号启停状态，避免审核动作意外恢复已停用账号。
        status: row.status,
        decision: 'approved',
        remark: undefined
      }
      this.jobAuditDialogOpen = true
      this.$nextTick(() => {
        if (this.$refs.jobAuditForm) this.$refs.jobAuditForm.clearValidate()
      })
    },
    resetJobAuditDialog() {
      this.jobAuditTargetName = ''
      this.jobAuditSubmitting = false
      this.jobAuditForm = { id: undefined, status: false, decision: 'approved', remark: undefined }
      if (this.$refs.jobAuditForm) this.$refs.jobAuditForm.clearValidate()
    },
    submitJobAudit() {
      this.$refs.jobAuditForm.validate(valid => {
        if (!valid || this.jobAuditSubmitting) return
        this.jobAuditSubmitting = true
        updateDistUserStatus({
          id: this.jobAuditForm.id,
          status: this.jobAuditForm.status,
          jobStatus: this.jobAuditForm.decision === 'approved' ? 'active' : 'rejected',
          remark: this.jobAuditForm.remark
        }).then(() => {
          this.$modal.msgSuccess(this.jobAuditForm.decision === 'approved' ? '审核通过，业务员已恢复在岗' : '已驳回该业务员申请')
          this.jobAuditDialogOpen = false
          this.afterMutation()
        }).finally(() => {
          this.jobAuditSubmitting = false
        })
      })
    },
    submitPasswordForm() {
      this.$refs.passwordForm.validate(valid => {
        if (!valid) return
        const targetName = this.passwordTargetName
        this.$modal.confirm(`修改密码后，“${targetName}”当前 App 登录会话将立即失效，确认继续吗？`).then(() => {
          return resetDistUserPassword(this.passwordForm)
        }).then(() => {
          this.$modal.msgSuccess('密码修改成功')
          this.passwordDialogOpen = false
          this.getChangeLogList()
        }).catch(() => {})
      })
    },
    handleArchive(row) {
      this.archiveLoading = true
      this.archiveDialogOpen = true
      getDistUserArchive(row.id).then(response => {
        const data = response.data || {}
        this.archiveData = {
          profile: this.normalizeMemberRow(data.profile || {}),
          upline: data.upline || [],
          subordinates: data.subordinates || [],
          recentLogs: data.recentLogs || []
        }
      }).finally(() => {
        this.archiveLoading = false
      })
    },
    handleActionCommand(command, row) {
      if (command === 'parent') {
        this.handleParent(row)
        return
      }
      if (command === 'region') {
        this.handleRegion(row)
        return
      }
      if (command === 'status') {
        this.handleStatus(row)
        return
      }
      if (command === 'delete') {
        this.handleDelete(row)
      }
    },
    handleParent(row) {
      this.parentForm = {
        id: row.id,
        parentId: row.parentId,
        remark: undefined
      }
      this.loadParentOptions(row.level, row.id)
      this.parentDialogOpen = true
    },
    handleRegion(row) {
      this.regionForm = {
        id: row.id,
        provinceName: row.provinceName,
        cityName: row.cityName,
        districtName: row.districtName,
        cascadeToChildren: true,
        remark: undefined
      }
      this.regionDialogOpen = true
    },
    handleStatus(row) {
      this.statusForm = {
        id: row.id,
        status: row.status,
        jobStatus: row.jobStatus || 'active',
        remark: undefined
      }
      this.statusDialogOpen = true
    },    handleDelete(row) {
      this.$modal.confirm(`确认删除“${row.realName || row.username}”账号吗？`).then(() => {
        return deleteDistUser(row.id)
      }).then(() => {
        this.$modal.msgSuccess('删除成功')
        this.refreshCurrentTab()
      }).catch(() => {})
    },
    handleEmployeeSwitch(row) {
      const text = row.isStoreEmployee ? '标记为正式员工' : '取消正式员工标记'
      this.$modal.confirm(`确认要${text}“${row.realName || row.username}”吗？`).then(() => {
        return updateDistUserEmployee({ id: row.id, isStoreEmployee: row.isStoreEmployee })
      }).then(() => {
        this.$modal.msgSuccess('设置成功')
      }).catch(() => {
        row.isStoreEmployee = !row.isStoreEmployee
      })
    },
    handleRoleTypeChange(value) {
      const option = this.roleTypeOptions.find(item => item.value === value)
      if (option) {
        this.form.level = option.level
        this.handleLevelChange(option.level)
      }
      if (value !== 'store') {
        this.form.storeName = undefined
        this.form.storeLocation = undefined
        this.form.storeLocationDetail = undefined
        this.form.storeRegion = []
        this.form.provinceCode = undefined
        this.form.cityCode = undefined
        this.form.districtCode = undefined
        this.form.provinceName = undefined
        this.form.cityName = undefined
        this.form.districtName = undefined
        this.form.storeContractUrl = undefined
        this.form.storeReferrerUserId = undefined
        this.resetStoreMap()
      } else if (!this.form.id) {
        this.form.storeId = undefined
        this.form.companyId = undefined
        this.loadStoreReferrerOptions()
      }
    },
    handleStoreRegionChange(value, resetMap = true) {
      const region = Array.isArray(value) ? value : []
      this.form.provinceCode = region[0] || undefined
      this.form.cityCode = region[1] || undefined
      this.form.districtCode = region[2] || undefined
      this.form.provinceName = codeToText[region[0]] || undefined
      this.form.cityName = codeToText[region[1]] || undefined
      this.form.districtName = codeToText[region[2]] || undefined
      if (resetMap) {
        this.resetStoreMap()
      }
    },
    resetStoreMap() {
      this.mapLoading = false
      this.mapStatus = 'idle'
      this.mapMessage = ''
      this.mapResult = {}
    },
    resolveStoreAddress() {
      const address = this.storeFullAddress
      if (!address) {
        this.mapStatus = 'error'
        this.mapMessage = '请先选择省市并填写详细地址'
        return
      }
      this.mapLoading = true
      this.mapStatus = 'idle'
      geocodeAddress(address, this.form.cityName).then(response => {
        const result = response.data || {}
        if (!result.location) {
          this.mapStatus = 'error'
          this.mapMessage = '地图未找到匹配地址，请核对后重试'
          return
        }
        this.mapResult = result
        this.mapStatus = 'success'
        const correctedPath = this.findStoreRegionPath(result.province, result.city, result.district)
        const hasDistrict = Boolean(result.district)
        if (correctedPath.length >= 2 && (!hasDistrict || correctedPath.length === 3)) {
          this.form.storeRegion = correctedPath
          // 回填级联编码时保留刚刚得到的地图结果，避免 change 事件清空成功状态。
          this.handleStoreRegionChange(correctedPath, false)
        }
      }).catch(() => {
        this.mapStatus = 'error'
        this.mapMessage = '地图服务暂时不可用，请稍后重试'
      }).finally(() => {
        this.mapLoading = false
      })
    },
    findStoreRegionPath(province, city, district) {
      if (!province || !city || !Array.isArray(this.regionOptions)) return []
      const provinceNode = this.regionOptions.find(item => item.label === province)
      if (!provinceNode) return []
      const path = [provinceNode.value]
      const cityNode = (provinceNode.children || []).find(item => item.label === city)
        || (provinceNode.label === city
          ? (provinceNode.children || []).find(item => item.label === '市辖区')
          : null)
      if (!cityNode) return path
      path.push(cityNode.value)
      if (district) {
        const districtNode = (cityNode.children || []).find(item => item.label === district)
        if (districtNode) path.push(districtNode.value)
      }
      return path
    },
    handleLevelChange(level) {
      const option = this.levelOptions.find(item => item.value === level)
      if (option) {
        this.form.roleType = option.roleType
      }
      if (level !== 1 && level !== 2) {
        this.form.storeId = undefined
        this.form.isStoreEmployee = false
      }
      const typeByLevel = { 1: 'store', 2: 'store', 3: 'district', 4: 'city', 5: 'province', 6: 'group' }
      const expectedType = typeByLevel[Number(level)]
      if (this.form.companyId && !this.companyOptions.some(item => item.id === this.form.companyId && item.companyType === expectedType)) {
        this.form.companyId = undefined
      }
      if (level === 6) {
        this.form.parentId = undefined
        this.parentOptions = []
        return
      }
      this.loadParentOptions(level, this.form.id)
    },
    loadParentOptions(level, excludeUserId, selectedParentId, selectedParentName) {
      if (!level || level === 6) {
        this.parentOptions = []
        return
      }
      getDistUserParentOptions(level, excludeUserId).then(response => {
        const options = response.data || []
        if (selectedParentId != null && selectedParentName && !options.some(item => Number(item.id) === Number(selectedParentId))) {
          options.push({ id: Number(selectedParentId), label: selectedParentName })
        }
        this.parentOptions = options
      })
    },
    handlePhoneInput(value) {
      // maxlength 仅限制字符数量，粘贴内容仍可能包含空格、短横线或非数字字符；
      // 这里统一清理为最多 11 位数字，使输入体验与后端手机号格式校验一致。
      this.form.phone = String(value || '').replace(/\D/g, '').slice(0, 11)
    },
    normalizeNullableId(value) {
      // 部分旧版表单或组件清空选择项时会产生 false；ID 字段只能提交数字或 null，
      // 统一转换后避免 Jackson 将 Boolean 反序列化为 Long 时直接拒绝整个请求。
      if (value === false || value === '' || value === undefined || value === null) {
        return null
      }
      return value
    },
    submitMemberForm() {
      this.$refs.memberForm.validate(valid => {
        if (!valid) {
          return
        }
        if (this.form.roleType === 'salesman' && !this.form.storeId) {
          this.$modal.msgError('业务员账号必须绑定所属门店')
          return
        }
        if (this.form.roleType === 'store' && this.form.id && !this.form.storeId) {
          this.$modal.msgError('门店账号必须绑定所属门店')
          return
        }
        if (!(this.form.roleType === 'store' && !this.form.id) && !this.form.companyId) {
          this.$modal.msgError('请先选择账号代表的分公司主体')
          return
        }
        const payload = { ...this.form }
        if (payload.roleType === 'store' && !payload.id) {
          payload.storeLocation = this.storeFullAddress
          payload.provinceName = this.form.provinceName
          payload.cityName = this.form.cityName
          payload.districtName = this.form.districtName
          payload.provinceCode = this.form.provinceCode || null
          payload.cityCode = this.form.cityCode || null
          payload.districtCode = this.form.districtCode || null
        }
        const nullableIdFields = ['id', 'parentId', 'storeId', 'companyId', 'storeReferrerUserId', 'sysUserId']
        nullableIdFields.forEach(field => {
          payload[field] = this.normalizeNullableId(payload[field])
        })
        // 新建门店的主体由后端根据门店和区域代理自动创建，不能把表单残留值当作主体 ID。
        if (payload.roleType === 'store' && !payload.id) {
          payload.companyId = null
        }
        const request = this.agentContext
          ? createStoreAgentUpgradeAccount(this.agentContext.applicationId, {
            companyId: this.form.companyId,
            username: this.form.username,
            realName: this.form.realName,
            phone: this.form.phone,
            password: this.form.password
          })
          : (this.form.id ? updateDistUser(payload) : addDistUser(payload))
        request.then(response => {
          if (this.agentContext) {
            const context = this.agentContext
            const responseData = response && response.data ? response.data : {}
            this.$modal.msgSuccess('代理账号新增成功，即将返回审核页面')
            this.memberDialogOpen = false
            this.agentContext = null
            this.$router.push({ name: 'StoreAgentUpgrade', query: { applicationId: context.applicationId, companyId: context.companyId, agentUserId: responseData.userId } })
            return
          }
          this.$modal.msgSuccess(this.form.id ? '修改成功' : '新增成功')
          this.memberDialogOpen = false
          this.afterMutation()
        })
      })
    },
    submitParentForm() {
      updateDistUserParent(this.parentForm).then(() => {
        this.$modal.msgSuccess('上级绑定已更新')
        this.parentDialogOpen = false
        this.afterMutation()
      })
    },
    submitRegionForm() {
      updateDistUserRegion(this.regionForm).then(() => {
        this.$modal.msgSuccess('区域已调整')
        this.regionDialogOpen = false
        this.afterMutation()
      })
    },
    submitStatusForm() {
      updateDistUserStatus(this.statusForm).then(() => {
        this.$modal.msgSuccess('账号状态已更新')
        this.statusDialogOpen = false
        this.afterMutation()
      })
    },
    refreshCurrentTab() {
      if (this.activeTab === 'logs') {
        this.getChangeLogList()
      } else {
        this.getMemberList()
      }
    },
    afterMutation() {
      this.loadDashboard()
      this.loadTree()
      this.loadStoreOptions()
      this.loadCompanyOptions()
      this.getMemberList()
      this.getChangeLogList()
    },
    formatLevel(value) {
      const item = this.levelOptions.find(option => option.value === Number(value))
      return item ? item.label : '-'
    },
    formatRegion(row) {
      const parts = [row.provinceName, row.cityName, row.districtName].filter(Boolean)
      return parts.length ? parts.join(' / ') : '-'
    },
    formatJobStatus(value) {
      const item = this.jobStatusOptions.find(option => option.value === value)
      return item ? item.label : (value ? '未知状态' : '-')
    },
    jobStatusTagType(value) {
      if (value === 'active') {
        return 'success'
      }
      if (value === 'suspended') {
        return 'warning'
      }
      if (value === 'transferred') {
        return ''
      }
      if (value === 'left') {
        return 'info'
      }
      if (value === 'pending') {
        return 'warning'
      }
      if (value === 'rejected') {
        return 'danger'
      }
      if (value === 'pending_contract') {
        return ''
      }
      if (value === 'pending_password') {
        return 'warning'
      }
      return 'info'
    },
    formatChangeType(value) {
      const item = this.changeTypeOptions.find(option => option.value === value)
      return item ? item.label : value || '-'
    }
  }
}
</script>

<style lang="scss" scoped>
.member-dialog-form__item {
  // 预留校验提示空间，姓名为空时显示错误信息也不会改变后续字段的位置。
  min-height: 62px;
  margin-bottom: 0;
}

::v-deep .referrer-select-popper .el-select-dropdown__wrap {
  max-height: 320px;
}

::v-deep .referrer-select-popper .el-select-group__title {
  padding: 8px 12px 5px;
  color: #5f6b85;
  font-size: 12px;
  font-weight: 600;
  line-height: 20px;
  background: #f7f9fc;
}

.account-status-control {
  display: inline-flex;
  vertical-align: middle;
}

.agent-region-preview {
  display: inline-block;
  padding: 7px 12px;
  border-radius: 4px;
  color: #606266;
  background: #f5f7fa;
}

::v-deep .account-status-control .el-radio-button__inner {
  min-width: 72px;
  padding: 9px 18px;
  border-color: #d8dee9;
  box-shadow: none;
}

::v-deep .account-status-control .el-radio-button:first-child .el-radio-button__orig-radio:checked + .el-radio-button__inner {
  color: #ffffff;
  background: #169b68;
  border-color: #169b68;
  box-shadow: -1px 0 0 0 #169b68;
}

::v-deep .account-status-control .el-radio-button:last-child .el-radio-button__orig-radio:checked + .el-radio-button__inner {
  color: #ffffff;
  background: #d84a4a;
  border-color: #d84a4a;
  box-shadow: -1px 0 0 0 #d84a4a;
}

.org-manage-page {
  display: flex;
  gap: 16px;
  min-height: calc(100vh - 124px);
}

.org-sidebar {
  width: auto;
  flex-shrink: 0;
  display: flex;
}

.org-tree-shell {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 380px;
  max-width: 100%;
  min-height: calc(100vh - 164px);
}

.org-main {
  flex: 1;
  min-width: 0;
}

.main-card,
.level-card {
  border-radius: 16px;
}

.main-card {
  overflow: hidden;
}

.tree-selection-card {
  width: 100%;
  box-sizing: border-box;
  padding: 14px 16px 12px;
  border: 1px solid #dfe7f5;
  border-radius: 16px;
  background: linear-gradient(180deg, #f8fbff 0%, #ffffff 100%);
  box-shadow: 0 8px 24px rgba(21, 65, 145, 0.06);
}

.tree-selection-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tree-selection-card__head .el-button {
  padding: 0;
}

.tree-selection-card__title {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: #7f8aa3;
}

.tree-selection-card__value {
  margin-top: 8px;
  font-size: 14px;
  line-height: 1.5;
  font-weight: 600;
  color: #1f2a44;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.org-sidebar-guide {
  flex: 0 0 auto;
  min-height: 0;
  padding: 14px;
  border: 1px solid #e7eef8;
  border-radius: 18px;
  background:
    radial-gradient(circle at top right, rgba(47, 109, 246, 0.08), transparent 32%),
    linear-gradient(180deg, #fbfdff 0%, #f5f9ff 100%);
  box-shadow: 0 12px 30px rgba(18, 56, 120, 0.08);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.org-sidebar-guide__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.org-sidebar-guide__stat {
  padding: 12px 10px 10px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.86);
  border: 1px solid rgba(210, 223, 245, 0.95);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 8px;
}

.org-sidebar-guide__stat span {
  font-size: 12px;
  color: #7f8aa3;
}

.org-sidebar-guide__stat strong {
  font-size: 22px;
  line-height: 1;
  color: #1f2a44;
}

.org-sidebar-guide__chart-section {
  padding: 12px 12px 10px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid rgba(210, 223, 245, 0.9);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.6);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.org-sidebar-guide__chart-section.secondary {
  padding-top: 12px;
}

.org-sidebar-guide__chart-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 0;
}

.org-sidebar-guide__chart-head span {
  font-size: 14px;
  font-weight: 700;
  color: #1f2a44;
}

.org-sidebar-guide__chart-head em {
  font-style: normal;
  font-size: 11px;
  color: #8a94ab;
}

.org-sidebar-guide__legend {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-top: 0;
}

.org-sidebar-guide__legend-item {
  min-width: 0;
  padding: 9px 10px 8px;
  border-radius: 12px;
  border: 1px solid #e8eef8;
  background: rgba(248, 251, 255, 0.92);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.org-sidebar-guide__legend-item strong {
  font-size: 15px;
  color: #1f2a44;
}

.org-sidebar-guide__legend-meta {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #52627f;
}

.org-sidebar-guide__legend-meta span:last-child {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.org-sidebar-guide__legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.org-sidebar-guide__status-summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 0;
}

.org-sidebar-guide__status-pill {
  padding: 10px 12px;
  border-radius: 12px;
  border: 1px solid #e8eef8;
  background: rgba(248, 251, 255, 0.94);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.org-sidebar-guide__status-pill.success {
  background: rgba(236, 249, 242, 0.96);
  border-color: rgba(166, 225, 193, 0.9);
}

.org-sidebar-guide__status-pill span {
  font-size: 12px;
  color: #60708f;
}

.org-sidebar-guide__status-pill strong {
  font-size: 14px;
  color: #1f2a44;
}

.org-sidebar-guide__status-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 0;
}

.org-sidebar-guide__status-item {
  padding: 10px 10px 9px;
  border-radius: 12px;
  border: 1px solid #e8eef8;
  background: rgba(255, 255, 255, 0.95);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.org-sidebar-guide__status-item span {
  font-size: 12px;
  color: #60708f;
}

.org-sidebar-guide__status-item strong {
  font-size: 14px;
  color: #1f2a44;
}

::v-deep .sidebar-donut-chart {
  margin: -2px auto 2px;
}

.org-tree-node {
  width: 100%;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 10px;
}

.org-tree-node__label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #263859;
}

.org-tree-node__badge {
  flex-shrink: 0;
  min-width: 42px;
  height: 22px;
  padding: 0 8px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  color: #0f8f63;
  background: #e8fbf2;
  border: 1px solid #c7f2de;
}

.org-tree-node__badge.danger {
  color: #c45656;
  background: #fff1f0;
  border-color: #f3c7c3;
}

.org-tree-node__badge.placeholder {
  color: #a36b00;
  background: #fff7e6;
  border-color: #f2d29a;
}

::v-deep .org-tree-panel {
  border-radius: 16px;
  overflow: hidden;
  box-shadow: 0 10px 28px rgba(15, 44, 92, 0.08);
}

::v-deep .org-tree-panel .tree-header {
  padding: 14px 16px 10px;
  border-bottom: 1px solid #edf2fb;
}

::v-deep .org-tree-panel .tree-title {
  font-size: 18px;
  font-weight: 700;
  color: #1f2a44;
}

::v-deep .org-tree-panel .tree-actions {
  gap: 10px;
}

::v-deep .org-tree-panel .tree-search {
  padding: 12px 14px 8px;
}

::v-deep .org-tree-panel .tree-wrap {
  max-height: 620px;
  padding: 6px 10px 14px 8px;
}

::v-deep .org-tree-panel .el-tree-node__content {
  height: 36px;
  padding-right: 8px;
  border-radius: 10px;
  margin-bottom: 4px;
}

::v-deep .org-tree-panel .el-tree-node__content:hover {
  background: #f2f7ff;
}

::v-deep .org-tree-panel .el-tree-node.is-current > .el-tree-node__content {
  background: linear-gradient(90deg, #eaf3ff 0%, #f5f9ff 100%);
  color: #2f6df6;
  font-weight: 700;
}

::v-deep .org-tree-panel .el-tree-node.is-current > .el-tree-node__content .org-tree-node__label {
  color: #2f6df6;
}

::v-deep .org-tree-panel .el-tree-node.is-current > .el-tree-node__content .org-tree-node__badge {
  background: #dceaff;
  border-color: #bdd5ff;
  color: #2f6df6;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(220px, 1fr));
  gap: 16px;
  margin-bottom: 12px;
}

.summary-card {
  border-radius: 18px;
  overflow: hidden;
}

.summary-label {
  font-size: 13px;
  color: #5f6b86;
}

.summary-value {
  margin: 10px 0 6px;
  font-size: 30px;
  font-weight: 700;
  color: #1d2742;
}

.summary-foot {
  font-size: 12px;
  color: #7f8aa3;
}

.accent-blue {
  background: linear-gradient(135deg, #eef6ff, #ffffff);
}

.accent-green {
  background: linear-gradient(135deg, #eefbf4, #ffffff);
}

.accent-red {
  background: linear-gradient(135deg, #fff2f0, #ffffff);
}

.accent-orange {
  background: linear-gradient(135deg, #fff7ea, #ffffff);
}

.level-card {
  margin-bottom: 12px;
}

.level-card ::v-deep .el-card__body {
  padding: 10px 14px;
}

.level-strip {
  display: flex;
  align-items: center;
  gap: 16px;
}

.level-strip__intro {
  flex: 0 0 148px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.level-strip__intro span {
  font-size: 15px;
  font-weight: 700;
  color: #1f2a44;
}

.level-strip__intro em {
  font-style: normal;
  font-size: 12px;
  color: #8a94ab;
}

.level-pill-grid {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.level-pill {
  min-width: 0;
  min-height: 54px;
  padding: 10px 14px;
  border-radius: 14px;
  border: 1px solid #e7eef8;
  background: linear-gradient(180deg, #fafcff 0%, #f3f7fd 100%);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.75);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: #41506b;
}

.level-pill__label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
}

.level-pill__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--level-pill-accent, #4bbf8a);
  box-shadow: 0 0 0 4px rgba(255, 255, 255, 0.9);
  flex-shrink: 0;
}

.level-pill strong {
  font-size: 22px;
  line-height: 1;
  color: #1f2a44;
}

.mb12 {
  margin-bottom: 12px;
}

.main-card ::v-deep .el-table__fixed-right-patch {
  background-color: #fff;
}

.person-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.person-name {
  font-size: 14px;
  font-weight: 600;
  color: #1f2a44;
}

.person-meta {
  font-size: 12px;
  color: #8a94ab;
}

.action-link {
  font-size: 12px;
  color: #409eff;
  cursor: pointer;
}

.archive-section {
  margin-top: 18px;
}

.archive-title {
  margin-bottom: 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2a44;
}

.archive-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.archive-tag {
  margin-right: 0;
}

.empty-text {
  font-size: 12px;
  color: #909399;
}

.store-address-field {
  margin-top: 4px;
}

.store-region-picker {
  width: 100%;
}

.store-address-detail {
  // 详细地址包含预览和绝对定位的校验提示，需要为错误文本预留独立空间，避免压住地图区域。
  margin-top: 0;
  margin-bottom: 22px;
}

.store-address-preview {
  display: flex;
  gap: 8px;
  margin-top: 8px;
  padding: 8px 10px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
  background: #f8f9fb;
  font-size: 12px;
  line-height: 18px;
}

.store-address-preview__label {
  flex: 0 0 auto;
  color: #909399;
}

.store-address-preview__value {
  min-width: 0;
  color: #606266;
  word-break: break-all;
}

.store-map-panel {
  margin: 0 0 12px 100px;
  padding: 10px 12px;
  border: 1px solid #dfe6ec;
  border-radius: 4px;
  background: #fbfcfe;
}

.store-map-panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.store-map-panel__title {
  color: #303133;
  font-size: 13px;
  font-weight: 600;
}

.store-map-result {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  font-size: 12px;
  line-height: 18px;
}

.store-map-result--success {
  color: #267a52;
}

.store-map-result--error {
  color: #c45656;
}

.store-map-result--idle {
  color: #909399;
}

.store-map-result__coordinates {
  color: #606266;
  font-variant-numeric: tabular-nums;
}

.store-map-result__link {
  color: #409eff;
}

@media (max-width: 1200px) {
  .org-manage-page {
    flex-direction: column;
  }

  .org-sidebar {
    width: 100%;
  }

  .org-tree-shell {
    width: 100%;
    min-height: auto;
  }

  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  ::v-deep .org-tree-panel {
    width: 100% !important;
  }

  ::v-deep .org-tree-panel .tree-wrap {
    max-height: 360px;
  }

  .org-sidebar-guide__stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .org-sidebar-guide__legend,
  .org-sidebar-guide__status-grid,
  .level-pill-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .level-strip {
    flex-direction: column;
    align-items: stretch;
  }

  .level-strip__intro {
    flex-basis: auto;
  }
}

@media (max-width: 768px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }

  .org-sidebar-guide__stats {
    grid-template-columns: 1fr;
  }

  .org-sidebar-guide__legend {
    grid-template-columns: 1fr;
  }

  .org-sidebar-guide__status-summary,
  .org-sidebar-guide__status-grid {
    grid-template-columns: 1fr;
  }

  .level-pill-grid {
    grid-template-columns: 1fr;
  }

  .store-map-panel {
    margin-left: 0;
  }
}
</style>

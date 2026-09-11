<template>
  <div class="app-container">
    <div class="page-head">
      <div>
        <div class="page-title">服务订单中心</div>
        <div class="page-subtitle">统一查看配件、充电、维保和道路救援订单</div>
      </div>
    </div>
    <el-tabs v-model="queryParams.orderType" @tab-click="handleTypeChange"
      ><el-tab-pane
        v-for="item in types"
        :key="item.value"
        :label="item.label"
        :name="item.value"
    /></el-tabs>
    <el-form :model="queryParams" :inline="true" size="small">
      <el-form-item label="订单号"
        ><el-input
          v-model="queryParams.orderNo"
          clearable
          placeholder="请输入订单号"
          @keyup.enter.native="handleQuery"
      /></el-form-item>
      <el-form-item label="用户ID"
        ><el-input-number
          v-model="queryParams.userId"
          :min="1"
          controls-position="right"
      /></el-form-item>
      <el-form-item label="状态"
        ><el-input
          v-model="queryParams.orderStatus"
          clearable
          placeholder="状态编码"
          @keyup.enter.native="handleQuery"
      /></el-form-item>
      <el-form-item label="后台显示"><el-select v-model="queryParams.adminDeleted" clearable placeholder="请选择显示状态">
        <el-option label="正常订单" value="0" /><el-option label="已隐藏订单" value="1" />
      </el-select></el-form-item>
      <el-form-item
        ><el-button type="primary" icon="el-icon-search" @click="handleQuery"
          >搜索</el-button
        ><el-button icon="el-icon-refresh" @click="resetQuery"
          >重置</el-button
        ></el-form-item
      >
    </el-form>
    <el-table v-loading="loading" :data="list" border>
      <el-table-column
        prop="orderNo"
        label="订单号"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column prop="userId" label="用户ID" width="100" />
      <el-table-column label="订单状态" width="110"
        ><template slot-scope="scope"
          ><el-tag
            size="mini"
            :type="statusType(scope.row.orderType, scope.row.orderStatus)"
            >{{
              statusText(scope.row.orderType, scope.row.orderStatus, scope.row.technicianId)
            }}</el-tag
          ></template
        ></el-table-column
      >
      <el-table-column label="支付状态" width="110"
        ><template slot-scope="scope"
          ><el-tag size="mini" :type="payTagType(scope.row)">{{
            payText(scope.row)
          }}</el-tag></template
        ></el-table-column
      >
      <el-table-column label="订单金额" width="130"
        ><template slot-scope="scope"
          >¥{{ money(scope.row.totalAmount) }}</template
        ></el-table-column
      >
      <el-table-column label="联系人" width="130"
        ><template slot-scope="scope"
          ><div>{{ scope.row.contactName || "-" }}</div>
          <div class="table-secondary">
            {{ maskPhone(scope.row.contactPhone) }}
          </div></template
        ></el-table-column
      >
      <el-table-column label="服务信息" min-width="250" show-overflow-tooltip
        ><template slot-scope="scope"
          ><div class="service-summary">
            <el-tag
              v-if="scope.row.installationMethod"
              size="mini"
              effect="plain"
              >{{ installationText(scope.row.installationMethod) }}</el-tag
            ><span>{{ displaySummary(scope.row) }}</span>
          </div></template
        ></el-table-column
      ><el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="220" fixed="right"
        ><template slot-scope="scope"
          ><el-button
            type="text"
            size="mini"
            v-hasPermi="['dist:service-order:query']"
            @click="showDetail(scope.row)"
            >查看</el-button
          ><el-button
            v-if="canDispatch(scope.row)"
            type="text"
            size="mini"
            v-hasPermi="['dist:service-technician:dispatch']"
            @click="openDispatch(scope.row)"
            >派单</el-button
          ><el-button
            v-if="canAdvanceServiceStatus(scope.row)"
            type="text"
            size="mini"
            v-hasPermi="['dist:service-order:edit']"
            @click="handleAdvanceServiceStatus(scope.row)"
            >推进状态</el-button
          ><el-button
            v-if="scope.row.adminDeleted === '1'"
            type="text"
            size="mini"
            v-hasPermi="['dist:service-order:remove']"
            @click="handleRestore(scope.row)"
            >恢复显示</el-button
          ><el-button
            v-else
            type="text"
            size="mini"
            v-hasPermi="['dist:service-order:remove']"
            @click="handleDelete(scope.row)"
            >隐藏</el-button
          ></template
        ></el-table-column
      >
    </el-table>
    <pagination
      v-show="total > 0"
      :total="total"
      :page.sync="queryParams.pageNum"
      :limit.sync="queryParams.pageSize"
      @pagination="getList"
    />
    <el-dialog
      title="指派服务技师"
      :visible.sync="dispatchOpen"
      width="460px"
      append-to-body
    >
      <el-form label-width="92px"
        ><el-form-item label="服务订单"
          ><span>{{ dispatchRow.orderNo || "-" }}</span></el-form-item
        ><el-form-item label="可接单技师"
          ><el-select
            v-model="dispatchTechnicianId"
            filterable
            placeholder="请选择技师"
            style="width: 100%"
            ><el-option
              v-for="item in dispatchCandidates"
              :key="item.id"
              :label="`${item.name || '-'} ${item.phone || ''}`"
              :value="item.id" /></el-select></el-form-item
      ></el-form>
      <div slot="footer">
        <el-button
          type="primary"
          :loading="dispatchLoading"
          :disabled="!dispatchTechnicianId"
          @click="submitDispatch"
          >确认派单</el-button
        ><el-button @click="dispatchOpen = false">取消</el-button>
      </div>
    </el-dialog>
    <el-drawer
      :visible.sync="detailOpen"
      size="760px"
      title="订单详情"
      append-to-body
    >
      <div class="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="订单类型">{{
            typeLabel(detail.orderType)
          }}</el-descriptions-item
          ><el-descriptions-item label="订单号">{{
            detail.orderNo || "-"
          }}</el-descriptions-item>
          <el-descriptions-item label="用户ID">{{
            detail.userId || "-"
          }}</el-descriptions-item
          ><el-descriptions-item label="订单状态">{{
            statusText(detail.orderType, detail.orderStatus, detail.technicianId)
          }}</el-descriptions-item>
          <el-descriptions-item label="支付状态">{{
            payText(detail)
          }}</el-descriptions-item
          ><el-descriptions-item label="订单金额"
            >¥{{ money(detail.totalAmount) }}</el-descriptions-item
          >
          <el-descriptions-item label="联系人">{{
            detail.contactName || "-"
          }}</el-descriptions-item
          ><el-descriptions-item label="联系电话">{{
            detail.contactPhone || "-"
          }}</el-descriptions-item>
          <el-descriptions-item :span="2" label="服务信息">{{
            detail.summary || "-"
          }}</el-descriptions-item>
          <el-descriptions-item
            v-if="detail.cancelReason"
            :span="2"
            label="取消原因"
            >{{ detail.cancelReason }}</el-descriptions-item
          >
          <el-descriptions-item label="创建时间">{{
            detail.createTime || "-"
          }}</el-descriptions-item
          ><el-descriptions-item label="完成时间">{{
            detail.completedAt || detail.finishTime || "-"
          }}</el-descriptions-item>
        </el-descriptions>
        <template v-if="detail.orderType === 'accessory'">
          <el-divider content-position="left">配件履约与结算</el-divider>
          <el-descriptions :column="2" border size="small"
            ><el-descriptions-item label="门店ID">{{
              detail.storeId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="业务员ID">{{
              detail.salesmanId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师ID">{{
              detail.technicianId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="安装方式">{{
              installationText(detail.installationMethod)
            }}</el-descriptions-item
            ><el-descriptions-item label="配送方式">{{
              detail.deliveryMethod || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="实付金额"
              >¥{{ money(detail.payAmount) }}</el-descriptions-item
            ><el-descriptions-item label="优惠金额"
              >¥{{ money(detail.discountAmount) }}</el-descriptions-item
            ><el-descriptions-item label="支付时间">{{
              detail.paidAt || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="发货时间">{{
              detail.shippedAt || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="安装完成">{{
              detail.installedAt || "-"
            }}</el-descriptions-item></el-descriptions
          >
          <el-divider content-position="left">购买配件</el-divider
          ><el-table
            v-if="detail.accessoryItems && detail.accessoryItems.length"
            :data="detail.accessoryItems"
            border
            size="mini"
            ><el-table-column
              prop="accessoryName"
              label="配件名称"
              min-width="190"
              show-overflow-tooltip
            /><el-table-column
              prop="categoryName"
              label="分类"
              width="105"
              show-overflow-tooltip
            /><el-table-column label="单价" width="100"
              ><template slot-scope="scope"
                >¥{{ money(scope.row.price) }}</template
              ></el-table-column
            ><el-table-column
              prop="quantity"
              label="数量"
              width="70"
              align="center"
            /><el-table-column label="小计" width="105"
              ><template slot-scope="scope"
                >¥{{ money(scope.row.totalAmount) }}</template
              ></el-table-column
            ></el-table
          ><el-empty v-else description="该订单暂无配件明细" :image-size="64" />
        </template>
        <template v-else-if="detail.orderType === 'charging'"
          ><el-divider content-position="left">充电过程与结算</el-divider
          ><el-descriptions :column="2" border size="small"
            ><el-descriptions-item label="站点ID">{{
              detail.stationId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="充电桩ID">{{
              detail.pileId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="开始时间">{{
              detail.startTime || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="结束时间">{{
              detail.endTime || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="充电时长">{{
              detail.durationMin == null ? "-" : detail.durationMin + " 分钟"
            }}</el-descriptions-item
            ><el-descriptions-item label="充电电量">{{
              detail.electricityKwh == null
                ? "-"
                : detail.electricityKwh + " 度"
            }}</el-descriptions-item
            ><el-descriptions-item label="电费"
              >¥{{ money(detail.electricityFee) }}</el-descriptions-item
            ><el-descriptions-item label="服务费"
              >¥{{ money(detail.serviceFee) }}</el-descriptions-item
            ><el-descriptions-item label="停车费"
              >¥{{ money(detail.parkingFee) }}</el-descriptions-item
            ><el-descriptions-item label="支付方式">{{
              payWayText(detail.payWay)
            }}</el-descriptions-item></el-descriptions
          ></template
        >
        <template v-else-if="detail.orderType === 'maintenance'"
          ><el-divider content-position="left">维保服务信息</el-divider
          ><el-descriptions :column="2" border size="small"
            ><el-descriptions-item label="预约日期">{{
              detail.appointmentDate || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="预约时段">{{
              detail.appointmentTime || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="门店ID">{{
              detail.storeId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师ID">{{
              detail.technicianId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师姓名">{{
              detail.technicianName || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师电话">{{
              detail.technicianPhone || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="预计时长">{{
              detail.estimatedDuration == null
                ? "-"
                : detail.estimatedDuration + " 分钟"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务费用"
              >¥{{ money(detail.serviceFee) }}</el-descriptions-item
            ><el-descriptions-item :span="2" label="所需技能">{{
              skillText(detail.requiredSkillCodes)
            }}</el-descriptions-item></el-descriptions
          ><el-divider content-position="left">维保服务明细</el-divider
          ><el-table :data="detail.maintenanceItems || []" border size="mini" empty-text="暂无服务明细"
            ><el-table-column prop="serviceName" label="服务项目" min-width="150" show-overflow-tooltip
            /><el-table-column prop="serviceDesc" label="服务说明" min-width="190" show-overflow-tooltip
            /><el-table-column label="价格" width="100"
              ><template slot-scope="scope">¥{{ money(scope.row.price) }}</template></el-table-column
            ><el-table-column prop="estimatedDuration" label="工时(分钟)" width="110"
          /></el-table
          ><el-divider content-position="left">预约改期</el-divider
          ><el-alert
            v-if="detail.pendingAppointmentChange"
            :title="'待确认：' + roleText(detail.pendingAppointmentChange.proposerRole) + '发起'"
            type="warning"
            :closable="false"
            show-icon
            class="detail-alert"
          >
            <div>
              {{ detail.pendingAppointmentChange.originalAppointmentDate }}
              {{ detail.pendingAppointmentChange.originalAppointmentTime }} →
              {{ detail.pendingAppointmentChange.proposedAppointmentDate }}
              {{ detail.pendingAppointmentChange.proposedAppointmentTime }}，原因：{{
                detail.pendingAppointmentChange.reason || "-"
              }}
            </div>
          </el-alert
          ><el-table :data="detail.appointmentChanges || []" border size="mini" empty-text="暂无改期记录"
            ><el-table-column label="发起方" width="90"
              ><template slot-scope="scope">{{ roleText(scope.row.proposerRole) }}</template></el-table-column
            ><el-table-column label="原预约" min-width="145"
              ><template slot-scope="scope">{{ scope.row.originalAppointmentDate }} {{ scope.row.originalAppointmentTime }}</template></el-table-column
            ><el-table-column label="拟改预约" min-width="145"
              ><template slot-scope="scope">{{ scope.row.proposedAppointmentDate }} {{ scope.row.proposedAppointmentTime }}</template></el-table-column
            ><el-table-column prop="reason" label="原因" min-width="150" show-overflow-tooltip
            /><el-table-column label="状态" width="90"
              ><template slot-scope="scope">{{ changeStatusText(scope.row.status) }}</template></el-table-column
          /></el-table
          ></template
        >
        <template v-else-if="detail.orderType === 'rescue'"
          ><el-divider content-position="left">救援服务信息</el-divider
          ><el-descriptions :column="2" border size="small"
            ><el-descriptions-item label="救援服务">{{
              detail.serviceName || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务ID">{{
              detail.serviceId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="门店ID">{{
              detail.storeId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师ID">{{
              detail.technicianId || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师姓名">{{
              detail.technicianName || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="服务技师电话">{{
              detail.technicianPhone || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="预计到达">{{
              detail.estimatedArrivalMin == null
                ? "-"
                : detail.estimatedArrivalMin + " 分钟"
            }}</el-descriptions-item
            ><el-descriptions-item label="技师距离">{{
              detail.distance == null ? "-" : detail.distance + " km"
            }}</el-descriptions-item
            ><el-descriptions-item :span="2" label="故障描述">{{
              detail.faultDesc || "-"
            }}</el-descriptions-item
            ><el-descriptions-item :span="2" label="所需技能">{{
              detail.requiredSkillCodes || "-"
            }}</el-descriptions-item></el-descriptions
          ></template
        >
        <template v-if="detail.reviewScore || detail.reviewContent"
          ><el-divider content-position="left">用户评价</el-divider
          ><el-descriptions :column="1" border size="small"
            ><el-descriptions-item label="评分">{{
              detail.reviewScore ? detail.reviewScore + " 分" : "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="评价时间">{{
              detail.reviewTime || "-"
            }}</el-descriptions-item
            ><el-descriptions-item label="评价内容">{{
              detail.reviewContent || "-"
            }}</el-descriptions-item></el-descriptions
          ></template
        >
      </div>
    </el-drawer>
  </div>
</template>
<script>
import {
  advanceMaintenanceOrderStatus,
  advanceRescueOrderStatus,
  advanceAccessoryOrderStatus,
  hideServiceOrder,
  restoreServiceOrder,
  getServiceOrder,
  listServiceOrders,
} from "@/api/dist/serviceOrder";
import {
  assignServiceOrder,
  listDispatchCandidates,
} from "@/api/dist/serviceTechnician";
const TYPES = [
  ["maintenance", "维保订单"],
  ["accessory", "配件订单"],
  ["charging", "充电订单"],
  ["rescue", "救援订单"],
];
const SKILL_LABELS = {
  RESCUE_JUMP_START: "道路救援-搭电",
  RESCUE_TIRE_CHANGE: "道路救援-换备胎",
  RESCUE_TIRE_REPAIR: "道路救援-补胎",
  RESCUE_FUEL_DELIVERY: "道路救援-送燃油",
  RESCUE_BASIC_DIAGNOSIS: "道路救援-简单故障排查",
  RESCUE_TOWING: "道路救援-拖车与困境救援",
  RESCUE_ACCIDENT_SCENE: "道路救援-事故现场处置",
  MAINTENANCE_BASIC: "上门维保-常规保养",
  MAINTENANCE_TIRE: "上门维保-轮胎服务",
  MAINTENANCE_BATTERY: "上门维保-电气服务",
  MAINTENANCE_DIAGNOSIS: "上门维保-诊断检修",
  SPECIAL_NEW_ENERGY_HIGH_VOLTAGE: "专项能力-新能源高压与充电系统",
  SPECIAL_TOW_EQUIPMENT: "专项能力-拖车车辆及装备操作",
};
export default {
  name: "DistServiceOrder",
  data() {
    return {
      loading: false,
      total: 0,
      list: [],
      detail: {},
      detailOpen: false,
      dispatchOpen: false,
      dispatchLoading: false,
      dispatchRow: {},
      dispatchCandidates: [],
      dispatchTechnicianId: undefined,
      types: TYPES.map((x) => ({ value: x[0], label: x[1] })),
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        // 用户确认预约后生成的第一类待处理服务单是维保订单，
        // 服务订单中心默认落在此页，避免新预约被配件订单首屏遮蔽。
        orderType: "maintenance",
        orderNo: undefined,
        userId: undefined,
        orderStatus: undefined,
        adminDeleted: "0",
      },
    };
  },
  created() {
    const routeType = this.$route.query.orderType;
    const routeOrderId = Number(this.$route.query.orderId);
    if (TYPES.some((item) => item[0] === routeType)) {
      this.queryParams.orderType = routeType;
    }
    this.getList();
    if (Number.isSafeInteger(routeOrderId) && routeOrderId > 0) {
      this.openRouteOrder(this.queryParams.orderType, routeOrderId);
    }
  },
  methods: {
    roleText(role) {
      return role === "TECHNICIAN" ? "技师" : "车主";
    },
    changeStatusText(status) {
      return ({
        PENDING: "待确认",
        APPLIED: "已直接修改",
        APPROVED: "已同意",
        REJECTED: "已拒绝",
        WITHDRAWN: "已撤回",
        EXPIRED: "已失效",
      })[status] || status || "-";
    },
    openRouteOrder(orderType, orderId) {
      getServiceOrder(orderType, orderId).then((res) => {
        this.detail = res.data || {};
        this.detailOpen = true;
      });
    },
    getList() {
      this.loading = true;
      listServiceOrders(this.queryParams)
        .then((res) => {
          const page = res.data || {};
          this.list = page.records || [];
          this.total = page.total || 0;
        })
        .finally(() => {
          this.loading = false;
        });
    },
    handleTypeChange() {
      this.handleQuery();
    },
    handleQuery() {
      this.queryParams.pageNum = 1;
      this.getList();
    },
    resetQuery() {
      this.queryParams = {
        pageNum: 1,
        pageSize: 10,
        orderType: this.queryParams.orderType,
        orderNo: undefined,
        userId: undefined,
        orderStatus: undefined,
        adminDeleted: "0",
      };
      this.getList();
    },
    showDetail(row) {
      getServiceOrder(row.orderType, row.id).then((res) => {
        this.detail = res.data || {};
        this.detailOpen = true;
      });
    },
    canDispatch(row) {
      return (
        ["maintenance", "rescue"].includes(row.orderType) &&
        String(row.orderStatus) === "0" &&
        row.technicianId == null
      );
    },
    canAdvanceServiceStatus(row) {
      const status = String(row.orderStatus);
      if (row.orderType === "accessory") {
        return ["1", "2"].includes(status);
      }
      return (
        ["maintenance", "rescue"].includes(row.orderType) &&
        Boolean(row.technicianId) &&
        ["0", "1", "2"].includes(status)
      );
    },
    openDispatch(row) {
      this.dispatchRow = row;
      this.dispatchTechnicianId = undefined;
      this.dispatchCandidates = [];
      listDispatchCandidates(row.orderType, row.id).then((res) => {
        this.dispatchCandidates = res.data || [];
        this.dispatchOpen = true;
      }).catch(() => {
        // 自动派单可能在列表加载后抢先完成，候选查询失败时立即刷新旧快照。
        this.dispatchOpen = false;
        this.getList();
      });
    },
    submitDispatch() {
      if (!this.dispatchTechnicianId) return;
      this.dispatchLoading = true;
      assignServiceOrder(
        this.dispatchRow.orderType,
        this.dispatchRow.id,
        this.dispatchTechnicianId
      )
        .then(() => {
          this.$modal.msgSuccess("派单成功");
          this.dispatchOpen = false;
          this.getList();
        })
        .catch(() => {
          // 正式提交仍可能与自动派单并发；失败后关闭失效弹窗并展示数据库最新结果。
          this.dispatchOpen = false;
          this.getList();
        })
        .finally(() => {
          this.dispatchLoading = false;
        });
    },
    handleAdvanceServiceStatus(row) {
      const advanceRequest = row.orderType === "rescue"
        ? advanceRescueOrderStatus
        : row.orderType === "accessory"
        ? advanceAccessoryOrderStatus
        : advanceMaintenanceOrderStatus;
      this.$modal
        .confirm(
          `确认将${this.typeLabel(row.orderType)}“${row.orderNo}”推进至下一状态吗？该操作不可逆，请确认服务状态无误。`
        )
        .then(() => advanceRequest(row.id))
        .then(() => {
          this.$modal.msgSuccess("订单状态已推进");
          this.getList();
        })
        .catch(() => {});
    },
    handleDelete(row) {
      this.$modal
        .confirm(`确认隐藏订单“${row.orderNo}”吗？仅从后台默认列表移除，订单数据、用户端历史和分佣记录均会保留。`)
        .then(() => hideServiceOrder(row.orderType, row.id))
        .then(() => {
          this.$modal.msgSuccess("订单已隐藏");
          this.getList();
        })
        .catch(() => {});
    },
    handleRestore(row) {
      this.$modal
        .confirm(`确认恢复订单“${row.orderNo}”在后台订单中心显示吗？`)
        .then(() => restoreServiceOrder(row.orderType, row.id))
        .then(() => {
          this.$modal.msgSuccess("订单已恢复显示");
          this.getList();
        })
        .catch(() => {});
    },
    typeLabel(v) {
      const x = TYPES.find((x) => x[0] === v);
      return x ? x[1] : v;
    },
    money(v) {
      return Number(v || 0).toFixed(2);
    },
    skillText(skillCodes) {
      if (!skillCodes) return "-";
      return String(skillCodes)
        .split(",")
        .map((code) => {
          const normalized = code.trim();
          return SKILL_LABELS[normalized] || normalized;
        })
        .filter(Boolean)
        .join("、");
    },
    payText(row = {}) {
      const value = String(row.payStatus || "");
      if (value === "1" || value === "PAID") return "已支付";
      if (value === "0" || value === "UNPAID") return "未支付";
      if (value === "2" || value === "REFUNDING") return "退款中";
      if (value === "3" || value === "REFUNDED") return "已退款";
      if (row.orderType === "accessory") {
        return String(row.orderStatus) === "0"
          ? "待支付"
          : String(row.orderStatus) === "4"
          ? "未支付"
          : "已支付";
      }
      return "-";
    },
    payTagType(row) {
      const text = this.payText(row);
      return text === "已支付"
        ? "success"
        : text === "待支付" || text === "退款中"
        ? "warning"
        : "info";
    },
    payWayText(v) {
      const value = String(v || "");
      return value === "0" || value === "WECHAT" || value === "wechat"
        ? "微信"
        : value === "1" || value === "ALIPAY" || value === "alipay"
        ? "支付宝"
        : "-";
    },
    statusText(type, v, technicianId) {
      if (["maintenance", "rescue"].includes(type) && String(v) === "0") {
        return technicianId == null ? "待接单" : "待技师确认";
      }
      const map = {
        accessory: { 0: "待付款", 1: "已付款", 2: "已发货", 3: "已完成", 4: "已取消" },
        charging: {
          0: "待支付",
          1: "充电中",
          2: "已完成",
          3: "已取消",
          WAIT_PAY: "待支付",
          CHARGING: "充电中",
          COMPLETED: "已完成",
          CANCELED: "已取消",
        },
        maintenance: {
          0: "待接单",
          1: "待处理",
          2: "服务中",
          3: "已完成",
          4: "已取消",
        },
        rescue: {
          0: "待接单",
          1: "赶来中",
          2: "救援中",
          3: "已完成",
          4: "已取消",
        },
      };
      return (map[type] || {})[String(v)] || "-";
    },
    statusType(type, v) {
      const status = String(v);
      const cancelled =
        type === "accessory"
          ? status === "4"
          : type === "charging"
          ? ["3", "CANCELED"].includes(status)
          : status === "4";
      if (cancelled) return "info";
      const completed =
        type === "accessory"
          ? status === "3"
          : type === "charging"
          ? ["2", "COMPLETED"].includes(status)
          : status === "3";
      return completed ? "success" : "warning";
    },
    installationText(v) {
      return v === "HOME_INSTALL"
        ? "上门安装"
        : v === "STORE_INSTALL"
        ? "到店安装"
        : v || "-";
    },
    maskPhone(v) {
      const value = String(v || "");
      return /^1\d{10}$/.test(value)
        ? `${value.slice(0, 3)}****${value.slice(-4)}`
        : value || "-";
    },
    maskAddress(v) {
      const value = String(v || "");
      if (!value) return "-";
      return value.length > 10
        ? `${value.slice(0, 6)}****${value.slice(-4)}`
        : value;
    },
    displaySummary(row) {
      if (["accessory", "maintenance", "rescue"].includes(row.orderType))
        return this.maskAddress(row.summary);
      return row.summary || "-";
    },
  },
};
</script>
<style scoped>
.page-head {
  margin-bottom: 18px;
}
.page-title {
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}
.page-subtitle {
  margin-top: 7px;
  color: #909399;
  font-size: 13px;
}
.detail {
  padding: 20px;
}
.table-secondary {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}
.service-summary {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.service-summary span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

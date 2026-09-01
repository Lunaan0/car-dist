<template>
  <div class="app-container message-notify-page">
    <div class="hero-panel">
      <div class="hero-panel__main">
        <div class="hero-panel__eyebrow">Message Control Center</div>
        <h2 class="hero-panel__title">消息与通知全局配置</h2>
        <p class="hero-panel__desc">
          统一配置 19 类标准消息场景的触发时机、接收范围和三类渠道模板，确保全网触达规范一致。
        </p>
        <div class="hero-switches">
          <div class="hero-switch">
            <span>消息中心总开关</span>
            <el-switch v-model="form.configEnabled" />
          </div>
          <div class="hero-switch">
            <span>APP 推送</span>
            <el-switch v-model="form.appPushEnabled" />
          </div>
          <div class="hero-switch">
            <span>短信推送</span>
            <el-switch v-model="form.smsEnabled" />
          </div>
          <div class="hero-switch">
            <span>微信消息</span>
            <el-switch v-model="form.wechatEnabled" />
          </div>
        </div>
      </div>
      <div class="hero-panel__aside">
        <div class="hero-stat">
          <span>场景数量</span>
          <strong>{{ form.sceneConfigs.length }}</strong>
        </div>
        <div class="hero-stat">
          <span>启用场景</span>
          <strong>{{ enabledSceneCount }}</strong>
        </div>
        <div class="hero-stat">
          <span>短信模板</span>
          <strong>{{ (form.aliyunTemplateScenes || []).length }}</strong>
        </div>
        <div class="hero-stat">
          <span>微信模板</span>
          <strong>{{ (form.wechatTemplateScenes || []).length }}</strong>
        </div>
      </div>
    </div>

    <el-alert
      :title="form.configDescription || '统一规范消息触达内容、场景与触发时机'"
      type="info"
      :closable="false"
      class="page-alert"
    />

    <el-form ref="form" :model="form" label-width="120px">
      <div class="summary-grid">
        <el-card shadow="never" class="summary-card">
          <div slot="header" class="summary-card__header">
            <span>全局配置说明</span>
            <em>总部统一维护</em>
          </div>
          <el-form-item label="配置说明">
            <el-input
              v-model="form.configDescription"
              type="textarea"
              :rows="4"
              maxlength="200"
              show-word-limit
              placeholder="请输入消息中心的统一配置说明"
            />
          </el-form-item>
          <el-form-item label="公告栏文案">
            <el-input
              v-model="form.noticeBarText"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
              placeholder="请输入 App 首页公告栏滚动展示文案"
            />
          </el-form-item>
        </el-card>

        <el-card shadow="never" class="summary-card readiness-card">
          <div slot="header" class="summary-card__header">
            <span>渠道就绪状态</span>
            <em>配置完成情况</em>
          </div>
          <div class="readiness-list">
            <div class="readiness-item">
              <div>
                <strong>短信</strong>
                <p>已绑定模板场景 {{ (form.aliyunTemplateScenes || []).length }} 个</p>
              </div>
              <el-tag :type="form.aliyunConfigured ? 'success' : 'info'" effect="plain">
                {{ form.aliyunConfigured ? '已配置' : '未配置' }}
              </el-tag>
            </div>
            <div class="readiness-item">
              <div>
                <strong>微信订阅消息</strong>
                <p>已绑定模板场景 {{ (form.wechatTemplateScenes || []).length }} 个</p>
              </div>
              <el-tag :type="form.wechatConfigured ? 'success' : 'info'" effect="plain">
                {{ form.wechatConfigured ? '已配置' : '未配置' }}
              </el-tag>
            </div>
            <div class="readiness-item">
              <div>
                <strong>启用中的场景</strong>
                <p>当前共有 {{ enabledSceneCount }} 个场景处于运行状态</p>
              </div>
              <el-tag type="warning" effect="plain">{{ enabledSceneCount }}/{{ form.sceneConfigs.length }}</el-tag>
            </div>
          </div>
        </el-card>
      </div>

      <el-card shadow="never" class="scene-card">
        <div slot="header" class="scene-card__header">
          <div>
            <span>场景配置中心</span>
            <em>按业务场景逐项配置触达规则与模板内容</em>
          </div>
          <el-radio-group v-model="activeSceneCode" size="small" class="scene-switcher">
            <el-radio-button
              v-for="scene in form.sceneConfigs"
              :key="scene.sceneCode"
              :label="scene.sceneCode"
            >
              {{ scene.sceneName }}
            </el-radio-button>
          </el-radio-group>
        </div>

        <div v-if="activeScene" class="scene-editor">
          <div class="scene-overview">
            <div class="scene-overview__meta">
              <div class="scene-badge">{{ activeScene.businessTypeName }}</div>
              <h3>{{ activeScene.sceneName }}</h3>
              <p>{{ activeScene.sceneDescription }}</p>
            </div>
            <div class="scene-overview__status">
              <div class="scene-status">
                <span>启动开关</span>
                <el-switch v-model="activeScene.sceneEnabled" :disabled="isMandatoryInAppScene" />
              </div>
            </div>
          </div>

          <div class="scene-grid">
            <el-card shadow="hover" class="scene-section">
              <div slot="header" class="scene-section__header">
                <span>基础规则</span>
                <em>系统识别项只读，保留统一触达口径</em>
              </div>
              <el-form-item label="业务分类编码">
                <el-input v-model="activeScene.businessTypeCode" maxlength="60" readonly class="readonly-input" />
              </el-form-item>
              <el-form-item label="业务分类名称">
                <el-input v-model="activeScene.businessTypeName" maxlength="60" readonly class="readonly-input" />
              </el-form-item>
              <el-form-item label="触发时机编码">
                <el-input v-model="activeScene.triggerTimingCode" maxlength="80" readonly class="readonly-input" />
              </el-form-item>
              <el-form-item label="触发时机说明">
                <el-input v-model="activeScene.triggerTimingName" maxlength="80" readonly class="readonly-input" />
              </el-form-item>
              <el-form-item label="接收范围">
                <el-input
                  v-model="activeScene.receiverScope"
                  type="textarea"
                  :rows="3"
                  maxlength="120"
                  show-word-limit
                />
              </el-form-item>
              <el-form-item label="备注说明">
                <el-input
                  v-model="activeScene.remark"
                  type="textarea"
                  :rows="3"
                  maxlength="200"
                  show-word-limit
                />
              </el-form-item>
            </el-card>

            <el-card shadow="hover" class="scene-section">
              <div slot="header" class="scene-section__header">
                <span>APP 推送模板</span>
                <em>站内消息与跳转配置</em>
              </div>
              <div class="channel-toggle">
                <strong>{{ isMandatoryInAppScene ? '站内消息固定开启' : '启用 APP 推送' }}</strong>
                <el-switch v-model="activeScene.appPushEnabled" :disabled="isMandatoryInAppScene" />
              </div>
              <el-form-item label="标题模板">
                <el-input ref="appPushTitleTemplateInput" v-model="activeScene.appPushTitleTemplate" maxlength="60" />
                <div class="template-variable-control">
                  <el-select
                    v-model="selectedTemplateVariables.appPushTitleTemplate"
                    filterable
                    :filter-method="filterTemplateVariables"
                    :disabled="!hasTemplateVariables"
                    :placeholder="hasTemplateVariables ? '选择可插入信息' : '暂无可插入信息'"
                    @focus="setTemplateVariableField('appPushTitleTemplate')"
                  >
                    <el-option
                      v-for="variable in filteredTemplateVariables('appPushTitleTemplate')"
                      :key="`app-title-${variable.key}`"
                      :label="variable.label"
                      :value="variable.key"
                    >
                      <span>{{ variable.label }}</span>
                      <small>{{ '{' + variable.key + '}' }}</small>
                    </el-option>
                  </el-select>
                  <el-button
                    icon="el-icon-plus"
                    :disabled="!selectedTemplateVariables.appPushTitleTemplate"
                    @click="insertTemplateVariable('appPushTitleTemplate', 'appPushTitleTemplateInput')"
                  >插入</el-button>
                </div>
              </el-form-item>
              <el-form-item label="内容模板">
                <el-input
                  ref="appPushContentTemplateInput"
                  v-model="activeScene.appPushContentTemplate"
                  type="textarea"
                  :rows="4"
                  maxlength="300"
                  show-word-limit
                />
                <div class="template-variable-control">
                  <el-select
                    v-model="selectedTemplateVariables.appPushContentTemplate"
                    filterable
                    :filter-method="filterTemplateVariables"
                    :disabled="!hasTemplateVariables"
                    :placeholder="hasTemplateVariables ? '选择可插入信息' : '暂无可插入信息'"
                    @focus="setTemplateVariableField('appPushContentTemplate')"
                  >
                    <el-option
                      v-for="variable in filteredTemplateVariables('appPushContentTemplate')"
                      :key="`app-content-${variable.key}`"
                      :label="variable.label"
                      :value="variable.key"
                    >
                      <span>{{ variable.label }}</span>
                      <small>{{ '{' + variable.key + '}' }}</small>
                    </el-option>
                  </el-select>
                  <el-button
                    icon="el-icon-plus"
                    :disabled="!selectedTemplateVariables.appPushContentTemplate"
                    @click="insertTemplateVariable('appPushContentTemplate', 'appPushContentTemplateInput')"
                  >插入</el-button>
                </div>
              </el-form-item>
              <el-form-item label="跳转页面">
                <el-input v-model="activeScene.appPushRedirectPath" maxlength="120" />
              </el-form-item>
            </el-card>

            <el-card shadow="hover" class="scene-section">
              <div slot="header" class="scene-section__header">
                <span>短信模板</span>
                <em>阿里云短信配置内容</em>
              </div>
              <div class="channel-toggle">
                <strong>启用短信推送</strong>
                <el-switch v-model="activeScene.smsEnabled" />
              </div>
              <el-form-item label="短信签名">
                <el-input v-model="activeScene.smsSignName" maxlength="40" placeholder="可按场景单独维护显示签名" />
              </el-form-item>
              <el-form-item label="模板编码">
                <el-input v-model="activeScene.smsTemplateCode" maxlength="80" placeholder="如 SMS_123456789" />
              </el-form-item>
              <el-form-item label="示例文案">
                <el-input
                  ref="smsContentExampleInput"
                  v-model="activeScene.smsContentExample"
                  type="textarea"
                  :rows="4"
                  maxlength="300"
                  show-word-limit
                />
                <p class="template-field-hint">示例文案仅用于核对阿里云模板参数，不直接生成供应商短信正文。</p>
                <div class="template-variable-control">
                  <el-select
                    v-model="selectedTemplateVariables.smsContentExample"
                    filterable
                    :filter-method="filterTemplateVariables"
                    :disabled="!hasTemplateVariables"
                    :placeholder="hasTemplateVariables ? '选择可插入信息' : '暂无可插入信息'"
                    @focus="setTemplateVariableField('smsContentExample')"
                  >
                    <el-option
                      v-for="variable in filteredTemplateVariables('smsContentExample')"
                      :key="`sms-content-${variable.key}`"
                      :label="variable.label"
                      :value="variable.key"
                    >
                      <span>{{ variable.label }}</span>
                      <small>{{ '{' + variable.key + '}' }}</small>
                    </el-option>
                  </el-select>
                  <el-button
                    icon="el-icon-plus"
                    :disabled="!selectedTemplateVariables.smsContentExample"
                    @click="insertTemplateVariable('smsContentExample', 'smsContentExampleInput')"
                  >插入</el-button>
                </div>
              </el-form-item>
            </el-card>

            <el-card shadow="hover" class="scene-section">
              <div slot="header" class="scene-section__header">
                <span>微信消息模板</span>
                <em>订阅消息模板与页面配置</em>
              </div>
              <div class="channel-toggle">
                <strong>启用微信消息</strong>
                <el-switch v-model="activeScene.wechatEnabled" />
              </div>
              <el-form-item label="模板 ID">
                <el-input v-model="activeScene.wechatTemplateId" maxlength="120" />
              </el-form-item>
              <el-form-item label="跳转页面">
                <el-input v-model="activeScene.wechatPagePath" maxlength="120" />
              </el-form-item>
              <el-form-item label="关键词示例">
                <el-input
                  v-model="activeScene.wechatContentExample"
                  type="textarea"
                  :rows="4"
                  maxlength="300"
                  show-word-limit
                />
              </el-form-item>
            </el-card>
          </div>
        </div>
      </el-card>

    </el-form>

    <el-form ref="testFormRef" :model="testForm" :rules="testRules" label-width="120px" class="test-form">
      <el-card shadow="never" class="test-card">
        <div slot="header" class="summary-card__header">
          <span>短信测试</span>
          <em>用于验证模板编码与参数是否可用</em>
        </div>
        <div class="test-grid">
          <el-form-item label="测试场景" prop="sceneCode" class="test-grid__item">
            <el-select v-model="testForm.sceneCode" placeholder="请选择场景" clearable style="width: 100%">
              <el-option
                v-for="scene in form.sceneConfigs"
                :key="scene.sceneCode"
                :label="scene.sceneName"
                :value="scene.sceneCode"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="手机号码" prop="phoneNumber" class="test-grid__item">
            <el-input v-model="testForm.phoneNumber" maxlength="11" placeholder="请输入测试手机号" />
          </el-form-item>
          <el-form-item label="模板编码" prop="templateCode" class="test-grid__item">
            <el-input v-model="testForm.templateCode" maxlength="80" placeholder="留空则优先取当前场景模板编码" />
          </el-form-item>
          <el-form-item label="模板参数(JSON)" prop="templateParamsText" class="test-grid__item test-grid__item--wide">
            <el-input
              v-model="testForm.templateParamsText"
              type="textarea"
              :rows="3"
              placeholder='例如：{"orderNo":"D20260707001","customerName":"张三"}'
            />
          </el-form-item>
        </div>
        <div class="test-actions">
          <el-button type="primary" :loading="testLoading" @click="handleSmsTest" v-hasPermi="['dist:messageNotify:edit']">
            发送测试短信
          </el-button>
        </div>
      </el-card>
    </el-form>

    <div class="action-bar">
      <div class="action-bar__meta">
        <strong>{{ hasFormChanged ? '配置已修改' : '当前无未保存修改' }}</strong>
        <span>{{ hasFormChanged ? '可以直接保存当前通知规则与模板内容' : '修改任一场景配置后，这里会自动激活保存按钮' }}</span>
      </div>
      <div class="action-bar__buttons">
        <el-button
          type="primary"
          :loading="saveLoading"
          :disabled="saveButtonDisabled"
          @click="submitForm"
          v-hasPermi="['dist:messageNotify:edit']"
        >
          保存配置
        </el-button>
        <el-button @click="getConfig">重新加载</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { getMessageNotifyConfig, testMessageNotifySms, updateMessageNotifyConfig } from '@/api/dist/messageNotify'
import { requiredSelect, phoneRule, jsonStringRule } from '@/utils/dist-form-rules'

const buildDefaultScenes = () => ([
  {
    sceneCode: 'order',
    sceneName: '订单通知',
    businessTypeCode: 'trade_order',
    businessTypeName: '订单通知',
    sceneDescription: '用于订单提报、支付、交付等关键节点的提醒。',
    triggerTimingCode: 'order_paid',
    triggerTimingName: '订单支付后立即触发',
    receiverScope: '下单客户、归属业务员、直属上级',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '订单进度通知',
    appPushContentTemplate: '订单 {orderNo} 已完成支付，请及时跟进。',
    appPushRedirectPath: '/pages/order/detail/index',
    smsEnabled: true,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台通知】订单{orderNo}已支付成功，请及时跟进。',
    wechatEnabled: true,
    wechatTemplateId: '',
    wechatPagePath: '/pages/order/detail/index',
    wechatContentExample: '关键词建议：订单编号、客户姓名、支付状态、提醒时间',
    sortOrder: 1,
    remark: ''
  },
  {
    sceneCode: 'after_sale',
    sceneName: '售后通知',
    businessTypeCode: 'service_after_sale',
    businessTypeName: '售后通知',
    sceneDescription: '用于售后工单提交、处理、完结等节点提醒。',
    triggerTimingCode: 'after_sale_created',
    triggerTimingName: '售后单提交后立即触发',
    receiverScope: '提单客户、服务顾问、门店负责人',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '售后服务提醒',
    appPushContentTemplate: '售后单 {serviceNo} 已创建，请及时安排处理。',
    appPushRedirectPath: '/pages/afterSale/detail/index',
    smsEnabled: true,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台通知】售后单{serviceNo}已提交，请尽快安排处理。',
    wechatEnabled: true,
    wechatTemplateId: '',
    wechatPagePath: '/pages/afterSale/detail/index',
    wechatContentExample: '关键词建议：售后单号、服务类型、处理进度、客服提示',
    sortOrder: 2,
    remark: ''
  },
  {
    sceneCode: 'reward',
    sceneName: '奖励通知',
    businessTypeCode: 'benefit_reward',
    businessTypeName: '奖励通知',
    sceneDescription: '用于奖励发放、到账提醒、规则变更通知。',
    triggerTimingCode: 'reward_granted',
    triggerTimingName: '奖励发放后立即触发',
    receiverScope: '奖励获得人、直属上级、总部运营',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '奖励到账提醒',
    appPushContentTemplate: '您有一笔 {rewardType} 奖励已生成，金额 {amount} 元。',
    appPushRedirectPath: '/pages/reward/index',
    smsEnabled: true,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台通知】您的{rewardType}奖励已发放，金额{amount}元。',
    wechatEnabled: true,
    wechatTemplateId: '',
    wechatPagePath: '/pages/reward/index',
    wechatContentExample: '关键词建议：奖励名称、奖励金额、到账状态、到账时间',
    sortOrder: 3,
    remark: ''
  },
  {
    sceneCode: 'performance',
    sceneName: '业绩通知',
    businessTypeCode: 'performance_report',
    businessTypeName: '业绩通知',
    sceneDescription: '用于业绩生成、达成播报、结算通知。',
    triggerTimingCode: 'performance_generated',
    triggerTimingName: '业绩生成后触发',
    receiverScope: '业绩归属人、直属上级、总部管理',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '业绩播报通知',
    appPushContentTemplate: '您在 {period} 的业绩已生成，本期业绩金额 {amount} 元。',
    appPushRedirectPath: '/pages/performance/index',
    smsEnabled: true,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台通知】您在{period}的业绩已生成，金额{amount}元。',
    wechatEnabled: true,
    wechatTemplateId: '',
    wechatPagePath: '/pages/performance/index',
    wechatContentExample: '关键词建议：统计周期、业绩金额、达成率、生成时间',
    sortOrder: 4,
    remark: ''
  },
  {
    sceneCode: 'system_announcement',
    sceneName: '系统公告',
    businessTypeCode: 'system_notice',
    businessTypeName: '系统公告',
    sceneDescription: '用于总部公告、制度更新、活动通知等全局消息统一下发。',
    triggerTimingCode: 'manual_publish',
    triggerTimingName: '公告发布时手动触发',
    receiverScope: '按公告指定范围统一触达',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '总部公告通知',
    appPushContentTemplate: '{noticeTitle} 已发布，请及时查看公告详情。',
    appPushRedirectPath: '/pages/notice/detail/index',
    smsEnabled: true,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台公告】{noticeTitle}已发布，请登录系统查看公告详情。',
    wechatEnabled: true,
    wechatTemplateId: '',
    wechatPagePath: '/pages/notice/detail/index',
    wechatContentExample: '关键词建议：公告标题、公告摘要、发布部门、发布时间',
    sortOrder: 5,
    remark: ''
  },
  {
    sceneCode: 'maintenance_appointment_change',
    sceneName: '维保预约改期',
    businessTypeCode: 'maintenance_appointment',
    businessTypeName: '维保预约',
    sceneDescription: '车主或技师发起、确认、拒绝、撤回及系统失效维保预约改期时通知相关双方。',
    triggerTimingCode: 'appointment_change_status',
    triggerTimingName: '改期状态发生变化后立即触发',
    receiverScope: '维保订单车主及承接技师',
    sceneEnabled: true,
    appPushEnabled: true,
    appPushTitleTemplate: '维保预约时间变更',
    appPushContentTemplate: '维保订单 {orderNo} 的预约改期状态为 {changeStatus}，请及时查看。',
    appPushRedirectPath: '/pages/owner/maintenance-order-detail',
    smsEnabled: false,
    smsSignName: '',
    smsTemplateCode: '',
    smsContentExample: '【平台通知】维保订单{orderNo}预约改期状态为{changeStatus}，请登录 App 查看。',
    wechatEnabled: false,
    wechatTemplateId: '',
    wechatPagePath: '',
    wechatContentExample: '',
    sortOrder: 11,
    remark: '站内消息固定生成，仅短信开关和模板允许调整'
  }
])

const buildDefaultForm = () => ({
  configEnabled: true,
  appPushEnabled: true,
  smsEnabled: true,
  wechatEnabled: true,
  noticeBarText: '',
  configDescription: '统一维护 19 类标准消息场景的触达规则、文案模板与推送时机',
  aliyunConfigured: false,
  aliyunTemplateScenes: [],
  wechatConfigured: false,
  wechatTemplateScenes: [],
  sceneConfigs: buildDefaultScenes()
})

const buildDefaultTestForm = () => ({
  sceneCode: '',
  phoneNumber: '',
  templateCode: '',
  templateParamsText: ''
})

export default {
  name: 'DistMessageNotifyConfig',
  data() {
    return {
      form: buildDefaultForm(),
      activeSceneCode: 'order',
      configLoaded: false,
      saveLoading: false,
      testLoading: false,
      originalPayloadSnapshot: '',
      testForm: buildDefaultTestForm(),
      selectedTemplateVariables: {
        appPushTitleTemplate: '',
        appPushContentTemplate: '',
        smsContentExample: ''
      },
      templateVariableSearch: {
        appPushTitleTemplate: '',
        appPushContentTemplate: '',
        smsContentExample: ''
      },
      activeTemplateVariableField: 'appPushTitleTemplate',
      // 短信测试表单校验规则：
      // - sceneCode：必选（测试时需要明确场景，避免误用默认场景）
      // - phoneNumber：手机号正则（11 位、1 开头、第二位 3-9）
      // - templateCode：可选（留空时后端取当前场景模板编码）
      // - templateParamsText：可选，但填写时必须为合法 JSON
      testRules: {
        sceneCode: requiredSelect('测试场景'),
        phoneNumber: phoneRule(),
        templateParamsText: jsonStringRule('模板参数')
      }
    }
  },
  computed: {
    activeScene() {
      return this.form.sceneConfigs.find(item => item.sceneCode === this.activeSceneCode) || this.form.sceneConfigs[0] || null
    },
    enabledSceneCount() {
      return this.form.sceneConfigs.filter(item => item.sceneEnabled).length
    },
    isMandatoryInAppScene() {
      return this.activeScene && this.activeScene.sceneCode === 'maintenance_appointment_change'
    },
    hasTemplateVariables() {
      return !!(this.activeScene && this.activeScene.templateVariables && this.activeScene.templateVariables.length)
    },
    hasFormChanged() {
      return this.configLoaded && this.serializePayload(this.buildPayload()) !== this.originalPayloadSnapshot
    },
    saveButtonDisabled() {
      return !this.configLoaded || this.saveLoading || !this.hasFormChanged
    }
  },
  created() {
    this.getConfig()
  },
  watch: {
    activeSceneCode() {
      this.resetTemplateVariableControls()
    }
  },
  methods: {
    getConfig() {
      this.configLoaded = false
      getMessageNotifyConfig().then(response => {
        this.form = this.normalizeForm(response.data || {})
        this.activeSceneCode = this.form.sceneConfigs[0] ? this.form.sceneConfigs[0].sceneCode : ''
        this.originalPayloadSnapshot = this.serializePayload(this.buildPayload())
        this.configLoaded = true
      })
    },
    normalizeForm(data) {
      const base = buildDefaultForm()
      const incomingMap = {}
      ;(data.sceneConfigs || []).forEach(item => {
        incomingMap[item.sceneCode] = item
      })
      const baseMap = {}
      base.sceneConfigs.forEach(item => {
        baseMap[item.sceneCode] = item
      })
      const sceneCodes = [
        ...base.sceneConfigs.map(item => item.sceneCode),
        ...Object.keys(incomingMap).filter(sceneCode => !baseMap[sceneCode])
      ]
      const sceneConfigs = sceneCodes.map(sceneCode => {
        const scene = Object.assign({}, baseMap[sceneCode] || {}, incomingMap[sceneCode] || {})
        if (sceneCode === 'maintenance_appointment_change') {
          scene.sceneEnabled = true
          scene.appPushEnabled = true
          scene.wechatEnabled = false
        }
        return scene
      })
      return Object.assign({}, base, data, {
        configEnabled: data.configEnabled !== undefined ? !!data.configEnabled : base.configEnabled,
        appPushEnabled: data.appPushEnabled !== undefined ? !!data.appPushEnabled : base.appPushEnabled,
        smsEnabled: data.smsEnabled !== undefined ? !!data.smsEnabled : base.smsEnabled,
        wechatEnabled: data.wechatEnabled !== undefined ? !!data.wechatEnabled : base.wechatEnabled,
        configDescription: data.configDescription || base.configDescription,
        noticeBarText: data.noticeBarText !== undefined ? data.noticeBarText : base.noticeBarText,
        aliyunConfigured: !!data.aliyunConfigured,
        aliyunTemplateScenes: data.aliyunTemplateScenes || [],
        wechatConfigured: !!data.wechatConfigured,
        wechatTemplateScenes: data.wechatTemplateScenes || [],
        sceneConfigs: sceneConfigs
      })
    },
    buildPayload() {
      return {
        configEnabled: this.form.configEnabled,
        appPushEnabled: this.form.appPushEnabled,
        smsEnabled: this.form.smsEnabled,
        wechatEnabled: this.form.wechatEnabled,
        configDescription: this.form.configDescription,
        noticeBarText: this.form.noticeBarText,
        sceneConfigs: this.form.sceneConfigs.map(item => ({
          sceneCode: item.sceneCode,
          sceneName: item.sceneName,
          businessTypeCode: item.businessTypeCode,
          businessTypeName: item.businessTypeName,
          sceneDescription: item.sceneDescription,
          triggerTimingCode: item.triggerTimingCode,
          triggerTimingName: item.triggerTimingName,
          receiverScope: item.receiverScope,
          sceneEnabled: item.sceneEnabled,
          appPushEnabled: item.appPushEnabled,
          appPushTitleTemplate: item.appPushTitleTemplate,
          appPushContentTemplate: item.appPushContentTemplate,
          appPushRedirectPath: item.appPushRedirectPath,
          smsEnabled: item.smsEnabled,
          smsSignName: item.smsSignName,
          smsTemplateCode: item.smsTemplateCode,
          smsContentExample: item.smsContentExample,
          wechatEnabled: item.wechatEnabled,
          wechatTemplateId: item.wechatTemplateId,
          wechatPagePath: item.wechatPagePath,
          wechatContentExample: item.wechatContentExample,
          sortOrder: item.sortOrder,
          remark: item.remark
        }))
      }
    },
    submitForm() {
      if (this.saveButtonDisabled) {
        return
      }
      // 场景配置的手动校验：
      // Element UI 对 v-model="activeScene.xxx" 这种动态切换的深层字段难以通过 prop+rules 触发，
      // 这里在保存前对"启用渠道→对应模板必填"做一次业务级校验，避免保存出无效配置。
      const sceneError = this.validateSceneConfigs()
      if (sceneError) {
        this.$modal.msgError(sceneError)
        // 自动切换到出错场景，便于用户定位
        const match = this.form.sceneConfigs.find(s => sceneError.indexOf(s.sceneName) >= 0)
        if (match) this.activeSceneCode = match.sceneCode
        return
      }
      this.saveLoading = true
      updateMessageNotifyConfig(this.buildPayload()).then(() => {
        this.$modal.msgSuccess('保存成功')
        this.getConfig()
      }).finally(() => {
        this.saveLoading = false
      })
    },
    /**
     * 校验场景配置：启用渠道时对应模板内容必填
     * 返回值：null 表示通过；字符串表示错误信息
     */
    validateSceneConfigs() {
      for (const scene of this.form.sceneConfigs) {
        const placeholderError = this.validateTemplatePlaceholders(scene, 'APP 标题模板', scene.appPushTitleTemplate)
          || this.validateTemplatePlaceholders(scene, 'APP 内容模板', scene.appPushContentTemplate)
          || this.validateTemplatePlaceholders(scene, '短信示例文案', scene.smsContentExample)
        if (placeholderError) {
          return placeholderError
        }
        if (!scene.sceneEnabled) continue
        if (scene.appPushEnabled) {
          if (!scene.appPushTitleTemplate || !scene.appPushTitleTemplate.trim()) {
            return `场景「${scene.sceneName}」已启用 APP 推送，请填写标题模板`
          }
          if (!scene.appPushContentTemplate || !scene.appPushContentTemplate.trim()) {
            return `场景「${scene.sceneName}」已启用 APP 推送，请填写内容模板`
          }
        }
        if (scene.smsEnabled) {
          if (!scene.smsSignName || !scene.smsSignName.trim()) {
            return `场景「${scene.sceneName}」已启用短信推送，请填写短信签名`
          }
          if (!scene.smsTemplateCode || !scene.smsTemplateCode.trim()) {
            return `场景「${scene.sceneName}」已启用短信推送，请填写模板编码`
          }
        }
        if (scene.wechatEnabled) {
          if (!scene.wechatTemplateId || !scene.wechatTemplateId.trim()) {
            return `场景「${scene.sceneName}」已启用微信消息，请填写模板 ID`
          }
        }
      }
      return null
    },
    setTemplateVariableField(field) {
      this.activeTemplateVariableField = field
    },
    filterTemplateVariables(query) {
      this.templateVariableSearch[this.activeTemplateVariableField] = query || ''
    },
    filteredTemplateVariables(field) {
      const variables = this.activeScene && this.activeScene.templateVariables ? this.activeScene.templateVariables : []
      const keyword = (this.templateVariableSearch[field] || '').trim().toLowerCase()
      if (!keyword) return variables
      return variables.filter(variable => `${variable.label || ''} ${variable.key || ''}`.toLowerCase().includes(keyword))
    },
    insertTemplateVariable(field, refName) {
      const key = this.selectedTemplateVariables[field]
      if (!this.activeScene || !key) return
      const token = `{${key}}`
      const component = this.$refs[refName]
      const input = component && (component.$refs.input || component.$refs.textarea)
      const currentValue = this.activeScene[field] || ''
      const start = input && Number.isInteger(input.selectionStart) ? input.selectionStart : currentValue.length
      const end = input && Number.isInteger(input.selectionEnd) ? input.selectionEnd : currentValue.length
      this.$set(this.activeScene, field, `${currentValue.slice(0, start)}${token}${currentValue.slice(end)}`)
      this.selectedTemplateVariables[field] = ''
      this.templateVariableSearch[field] = ''
      this.$nextTick(() => {
        const latestComponent = this.$refs[refName]
        const latestInput = latestComponent && (latestComponent.$refs.input || latestComponent.$refs.textarea)
        if (!latestInput) return
        const caret = start + token.length
        latestInput.focus()
        latestInput.setSelectionRange(caret, caret)
      })
    },
    resetTemplateVariableControls() {
      Object.keys(this.selectedTemplateVariables).forEach(field => {
        this.selectedTemplateVariables[field] = ''
        this.templateVariableSearch[field] = ''
      })
      this.activeTemplateVariableField = 'appPushTitleTemplate'
    },
    validateTemplatePlaceholders(scene, fieldName, template) {
      if (!template) return null
      const allowedKeys = new Set((scene.templateVariables || []).map(variable => variable.key))
      for (let index = 0; index < template.length; index += 1) {
        if (template[index] === '}') {
          return `场景「${scene.sceneName}」的${fieldName}占位符格式错误，不允许空变量、未闭合括号、嵌套括号或孤立右括号`
        }
        if (template[index] !== '{') continue
        const closingIndex = template.indexOf('}', index + 1)
        if (closingIndex < 0) {
          return `场景「${scene.sceneName}」的${fieldName}占位符格式错误，不允许空变量、未闭合括号、嵌套括号或孤立右括号`
        }
        const key = template.slice(index + 1, closingIndex)
        if (!key || key.includes('{') || key.includes('}')) {
          return `场景「${scene.sceneName}」的${fieldName}占位符格式错误，不允许空变量、未闭合括号、嵌套括号或孤立右括号`
        }
        if (!allowedKeys.has(key)) {
          return `场景「${scene.sceneName}」的${fieldName}包含不支持的变量 {${key}}`
        }
        index = closingIndex
      }
      return null
    },
    handleSmsTest() {
      // 先走 Element UI 表单校验（手机号正则、JSON 格式、sceneCode 必选）
      this.$refs.testFormRef.validate(valid => {
        if (!valid) return
        // templateParamsText 在校验阶段已确保是合法 JSON，这里直接 parse
        let templateParams = {}
        if (this.testForm.templateParamsText) {
          templateParams = JSON.parse(this.testForm.templateParamsText)
        }
        this.testLoading = true
        testMessageNotifySms({
          phoneNumber: this.testForm.phoneNumber,
          sceneCode: this.testForm.sceneCode || undefined,
          templateCode: this.testForm.templateCode || undefined,
          templateParams: templateParams
        }).then(() => {
          this.$modal.msgSuccess('测试短信已提交，请检查接收结果')
        }).finally(() => {
          this.testLoading = false
        })
      })
    },
    serializePayload(payload) {
      return JSON.stringify(payload)
    }
  }
}
</script>

<style scoped>
.message-notify-page {
  padding-bottom: 112px;
}

.hero-panel {
  display: grid;
  grid-template-columns: minmax(0, 1.8fr) minmax(280px, 0.9fr);
  gap: 18px;
  padding: 24px 28px;
  margin-bottom: 16px;
  border-radius: 24px;
  background:
    radial-gradient(circle at top left, rgba(255, 255, 255, 0.18), transparent 32%),
    linear-gradient(135deg, #0e335f 0%, #16528f 48%, #2ca58d 100%);
  color: #fff;
}

.hero-panel__eyebrow {
  font-size: 12px;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  opacity: 0.7;
}

.hero-panel__title {
  margin: 8px 0 10px;
  font-size: 30px;
  line-height: 1.3;
}

.hero-panel__desc {
  max-width: 720px;
  margin: 0;
  line-height: 1.75;
  color: rgba(255, 255, 255, 0.86);
}

.hero-switches {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 18px;
}

.hero-switch {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-width: 180px;
  padding: 12px 16px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.12);
  backdrop-filter: blur(6px);
}

.hero-switch span {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.92);
}

.hero-panel__aside {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.hero-stat {
  padding: 18px 16px;
  border-radius: 18px;
  background: rgba(7, 20, 38, 0.24);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.08);
}

.hero-stat span {
  display: block;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.72);
}

.hero-stat strong {
  display: block;
  margin-top: 10px;
  font-size: 28px;
  line-height: 1;
}

.page-alert {
  margin-bottom: 16px;
  border-radius: 14px;
}

.summary-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(320px, 0.85fr);
  gap: 16px;
  margin-bottom: 16px;
}

.summary-card,
.scene-card,
.test-card {
  border: none;
  border-radius: 20px;
  box-shadow: 0 10px 30px rgba(16, 53, 91, 0.08);
}

.summary-card__header,
.scene-card__header,
.scene-section__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.summary-card__header span,
.scene-card__header span,
.scene-section__header span {
  font-size: 16px;
  font-weight: 700;
  color: #17324d;
}

.summary-card__header em,
.scene-card__header em,
.scene-section__header em {
  font-style: normal;
  font-size: 12px;
  color: #7e93a8;
}

.readiness-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.readiness-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 16px;
  border-radius: 16px;
  background: #f6f9fc;
}

.readiness-item strong {
  display: block;
  margin-bottom: 4px;
  color: #1d3b58;
}

.readiness-item p {
  margin: 0;
  font-size: 12px;
  color: #7c90a4;
}

.scene-switcher {
  display: flex;
  flex-wrap: wrap;
}

.scene-editor {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.scene-overview {
  display: flex;
  align-items: stretch;
  justify-content: space-between;
  gap: 16px;
  padding: 20px;
  border-radius: 20px;
  background: linear-gradient(135deg, #f4f9ff 0%, #eef7f3 100%);
}

.scene-badge {
  display: inline-flex;
  align-items: center;
  height: 28px;
  padding: 0 12px;
  border-radius: 999px;
  background: rgba(22, 82, 143, 0.12);
  color: #16528f;
  font-size: 12px;
  font-weight: 600;
}

.scene-overview__meta h3 {
  margin: 12px 0 8px;
  font-size: 24px;
  color: #17324d;
}

.scene-overview__meta p {
  margin: 0;
  max-width: 720px;
  line-height: 1.75;
  color: #5f748a;
}

.scene-overview__status {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 180px;
  max-width: 200px;
}

.scene-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 16px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.9);
}

.scene-status span {
  color: #36516d;
  font-weight: 600;
}

.scene-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.scene-section {
  border-radius: 18px;
  border: 1px solid #edf2f7;
}

.channel-toggle {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 18px;
  border-radius: 14px;
  background: #f7fafc;
}

.channel-toggle strong {
  color: #294866;
}

.readonly-input ::v-deep .el-input__inner,
.readonly-input ::v-deep .el-textarea__inner {
  color: #51667c;
  background: linear-gradient(135deg, #f7fafe 0%, #f2f6fb 100%);
  border-color: #dbe6f1;
  box-shadow: none;
}

.readonly-input ::v-deep .el-input__inner:focus,
.readonly-input ::v-deep .el-textarea__inner:focus {
  border-color: #dbe6f1;
}

.template-variable-control {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
}

.template-variable-control ::v-deep .el-select {
  min-width: 0;
  flex: 1;
}

.template-variable-control ::v-deep .el-button {
  flex: 0 0 auto;
}

.template-variable-control ::v-deep .el-select-dropdown__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.template-variable-control ::v-deep .el-select-dropdown__item small {
  color: #7c90a4;
  font-family: Consolas, Monaco, monospace;
}

.template-field-hint {
  margin: 8px 0 0;
  color: #7c90a4;
  font-size: 12px;
  line-height: 1.5;
}

.test-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.test-grid__item {
  margin-bottom: 0;
}

.test-grid__item--wide {
  grid-column: 1 / -1;
}

.test-actions {
  margin-top: 16px;
}

.action-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  position: fixed;
  left: 50%;
  bottom: 24px;
  width: min(900px, calc(100vw - 56px));
  transform: translateX(-50%);
  z-index: 30;
  padding: 16px 18px;
  margin-top: 16px;
  border: 1px solid rgba(168, 195, 220, 0.72);
  border-radius: 20px;
  background: linear-gradient(135deg, rgba(255, 255, 255, 0.98) 0%, rgba(245, 250, 255, 0.94) 100%);
  box-shadow: 0 18px 40px rgba(15, 48, 84, 0.14), 0 3px 10px rgba(15, 48, 84, 0.08);
  backdrop-filter: blur(12px);
}

.action-bar__meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.action-bar__meta strong {
  color: #17324d;
  font-size: 15px;
  font-weight: 700;
}

.action-bar__meta span {
  color: #6f859b;
  font-size: 12px;
  line-height: 1.5;
}

.action-bar__buttons {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.action-bar__buttons .el-button {
  min-width: 126px;
  height: 42px;
  border-radius: 12px;
}

::v-deep .el-card__header {
  border-bottom: none;
  padding-bottom: 8px;
}

::v-deep .el-card__body {
  padding-top: 8px;
}

::v-deep .el-radio-button__inner {
  border-radius: 12px !important;
}

@media (max-width: 1280px) {
  .hero-panel,
  .summary-grid,
  .scene-grid,
  .test-grid {
    grid-template-columns: 1fr;
  }

  .hero-panel__aside {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 992px) {
  .hero-panel {
    padding: 20px;
  }

  .hero-panel__aside {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .scene-overview {
    flex-direction: column;
  }

  .scene-overview__status {
    min-width: 0;
  }
}

@media (max-width: 768px) {
  .hero-panel__title {
    font-size: 24px;
  }

  .message-notify-page {
    padding-bottom: 144px;
  }

  .hero-switches,
  .action-bar {
    flex-direction: column;
  }

  .action-bar {
    align-items: stretch;
    left: 16px;
    bottom: 16px;
    width: auto;
    transform: none;
    padding: 12px;
  }

  .action-bar__buttons {
    width: 100%;
    flex-direction: column;
  }

  .hero-switch,
  .action-bar .el-button {
    width: 100%;
  }

  .hero-panel__aside {
    grid-template-columns: 1fr;
  }

  .template-variable-control {
    align-items: stretch;
    flex-direction: column;
  }

  .template-variable-control ::v-deep .el-button {
    width: 100%;
  }
}
</style>

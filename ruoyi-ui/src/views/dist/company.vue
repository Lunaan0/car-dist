<template>
  <div class="company-page">
    <el-card shadow="never" class="toolbar-card">
      <el-form :inline="true" size="small" :model="queryParams">
        <el-form-item label="关键词"><el-input v-model="queryParams.keyword" clearable placeholder="主体名称 / 社会信用代码 / 企宗主体 ID" @keyup.enter.native="loadList" /></el-form-item>
        <el-form-item label="主体层级"><el-select v-model="queryParams.companyType" clearable placeholder="全部层级"><el-option v-for="item in companyTypes" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="queryParams.status" clearable placeholder="全部状态"><el-option label="正常" value="0" /><el-option label="停用" value="1" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" icon="el-icon-search" @click="loadList">查询</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never" class="main-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="主体资料" name="companies">
          <div class="table-head"><el-button type="primary" icon="el-icon-plus" size="small" @click="handleAdd" v-hasPermi="['dist:company:add']">新增主体</el-button><span class="table-tip">企业身份和印章配置完成后，合同才允许正式发起签署</span></div>
          <el-table v-loading="loading" :data="list" border>
            <el-table-column label="主体名称" prop="companyName" min-width="190" fixed="left" />
            <el-table-column label="层级" width="92"><template slot-scope="scope"><el-tag size="mini">{{ typeLabel(scope.row.companyType) }}</el-tag></template></el-table-column>
            <el-table-column label="上级主体" prop="parentName" min-width="150" show-overflow-tooltip />
            <el-table-column label="统一社会信用代码" prop="unifiedSocialCreditCode" min-width="170" />
            <el-table-column label="企宗企业身份" min-width="180"><template slot-scope="scope"><div>{{ scope.row.qizongOrganizationName || scope.row.qizongOrganizationOpenId || '未配置' }}</div><el-tag size="mini" :type="scope.row.qizongStatus === 'ready' ? 'success' : (scope.row.qizongStatus === 'suspended' ? 'danger' : 'warning')">{{ qizongStatusLabel(scope.row.qizongStatus) }}</el-tag></template></el-table-column>
            <el-table-column label="证照" width="100"><template slot-scope="scope"><span :class="scope.row.businessLicenseObjectKey ? 'has-file' : 'muted'">{{ scope.row.businessLicenseObjectKey ? '已上传' : '待上传' }}</span></template></el-table-column>
            <el-table-column label="状态" width="80"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '正常' : '停用' }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="245" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" icon="el-icon-connection" :loading="verifyingCompanyId === scope.row.id" @click="verifyQizong(scope.row)" v-hasPermi="['dist:company:edit']">联机校验</el-button><el-button type="text" size="mini" @click="handleEdit(scope.row)">编辑</el-button><el-button type="text" size="mini" @click="handleDelete(scope.row)" v-hasPermi="['dist:company:remove']">删除</el-button></template></el-table-column>
          </el-table>
          <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="loadList" />
        </el-tab-pane>
        <el-tab-pane label="电子合同模板" name="templates">
          <el-alert title="请先在企宗控制台维护并启用模板，再在此关联唯一的集团总公司。新合同不读取旧电子签流程配置或渠道配置；每种合同类型只能保留一个启用关联。" type="info" :closable="false" show-icon class="validation-tip" />
          <div class="table-head"><span class="table-tip">签署流程由企宗模板维护；本页只维护合同类型、签约主体、模板参数和字段映射。当前电子合同统一由集团总公司作为甲方发起。</span></div>
          <el-table v-loading="templateLoading" :data="templates" border>
            <el-table-column label="模板类型" prop="templateName" min-width="180" /><el-table-column label="类型编码" prop="templateKey" width="160" />
            <el-table-column label="企宗模板 ID" min-width="220"><template slot-scope="scope"><el-input v-model="scope.row.templateCode" size="small" placeholder="请输入企宗电子签模板 ID" /></template></el-table-column>
            <el-table-column label="版本" width="150"><template slot-scope="scope"><el-input v-model="scope.row.templateVersion" size="small" /></template></el-table-column>
            <el-table-column label="企业角色键" min-width="210"><template slot-scope="scope"><el-input v-model="scope.row.organizationRoleKey" size="small" placeholder="企业角色键" /></template></el-table-column>
            <el-table-column label="个人角色键" min-width="210"><template slot-scope="scope"><el-input v-model="scope.row.personRoleKey" size="small" placeholder="个人角色键" /></template></el-table-column>
            <el-table-column label="签约主体（甲方）" min-width="220"><template slot-scope="scope"><el-select v-model="scope.row.signingCompanyIds" multiple collapse-tags size="small" placeholder="选择集团总公司"><el-option v-for="item in headquartersOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></template></el-table-column>
            <el-table-column label="状态" width="100"><template slot-scope="scope"><el-switch v-model="scope.row.enabled" active-value="1" inactive-value="0" /></template></el-table-column>
            <el-table-column label="操作" width="220"><template slot-scope="scope"><el-button type="text" size="mini" @click="openRemoteTemplates(scope.row)">从企宗选择</el-button><el-button type="text" size="mini" @click="openFieldMappings(scope.row)">字段映射</el-button><el-button type="text" size="mini" @click="saveTemplate(scope.row)">保存</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="合同固定值" name="fixedValues">
          <div class="table-head"><span class="table-tip">固定值按合同模板类型集中维护；字段映射时只能选择对应类型的已配置项。</span></div>
          <el-table v-loading="fixedValueSummaryLoading" :data="contractTypeOptions" border>
            <el-table-column label="模板类型" min-width="250" prop="label" />
            <el-table-column label="类型编码" min-width="220" prop="value" />
            <el-table-column label="已配置固定值" width="150"><template slot-scope="scope"><el-tag size="mini" type="info">{{ fixedValueCount(scope.row.value) }} 项</el-tag></template></el-table-column>
            <el-table-column label="操作" width="150"><template slot-scope="scope"><el-button v-hasPermi="['dist:company:list']" type="text" size="mini" @click="openFixedValueManager(scope.row)">管理固定值</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>
    <el-dialog title="企宗电子签联机校验" :visible.sync="validationDialogOpen" width="920px" append-to-body>
      <div v-if="validationCompany" class="validation-summary">
        <div><span class="summary-label">校验主体：</span>{{ validationCompany.companyName }}（{{ typeLabel(validationCompany.companyType) }}）</div>
        <el-tag size="mini" :type="validationCompany.qizongStatus === 'ready' ? 'success' : 'warning'">主体：{{ qizongStatusLabel(validationCompany.qizongStatus) }}</el-tag>
        <el-button type="primary" size="small" :loading="subjectVerifying" @click="verifySubject">校验主体身份、经办人和印章</el-button>
      </div>
      <el-alert title="主体校验只检查企业身份、操作员和印章；下表按合同模板分别校验，停用模板不会阻塞其他合同。" type="info" :closable="false" show-icon class="validation-tip" />
      <el-table v-loading="validationLoading" :data="validations" border>
        <el-table-column label="合同类型" prop="templateName" min-width="180" />
        <el-table-column label="企宗模板" prop="templateCode" min-width="190" show-overflow-tooltip />
        <el-table-column label="版本" prop="templateVersion" width="130" />
        <el-table-column label="校验状态" width="110"><template slot-scope="scope"><el-tag size="mini" :type="validationTagType(scope.row.validationStatus)">{{ validationStatusLabel(scope.row.validationStatus) }}</el-tag></template></el-table-column>
        <el-table-column label="结果" min-width="230" show-overflow-tooltip><template slot-scope="scope">{{ scope.row.validationMessage || '尚未校验' }}</template></el-table-column>
        <el-table-column label="操作" width="100"><template slot-scope="scope"><el-button type="text" size="mini" :loading="verifyingTemplateId === scope.row.templateId" @click="verifyTemplateOnline(scope.row)">校验</el-button></template></el-table-column>
      </el-table>
    </el-dialog>
    <el-dialog title="从企宗查询合同模板" :visible.sync="remoteTemplateDialogOpen" width="1100px" append-to-body>
      <el-alert title="这里直接调用 DescribeTemplates。模板内容、签署顺序和签署区只在企宗维护；选择后只回填模板 ID、版本和参与方角色。" type="info" :closable="false" show-icon class="validation-tip" />
      <el-form :inline="true" size="small">
        <el-form-item label="总部主体"><el-select v-model="remoteTemplateCompanyId" filterable placeholder="选择集团总公司"><el-option v-for="item in headquartersOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="模板 ID"><el-input v-model="remoteTemplateId" clearable placeholder="留空查询模板列表" /></el-form-item>
        <el-form-item><el-button type="primary" :loading="remoteTemplateLoading" @click="queryRemoteTemplates">查询企宗模板</el-button></el-form-item>
      </el-form>
      <el-table v-loading="remoteTemplateLoading" :data="remoteTemplates" border size="mini">
        <el-table-column label="模板名称" prop="templateName" min-width="180" /><el-table-column label="模板 ID" prop="templateId" min-width="210" /><el-table-column label="版本" prop="templateVersion" width="130" /><el-table-column label="状态" width="88"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.enabled ? 'success' : 'info'">{{ scope.row.enabled ? '已启用' : '未启用' }}</el-tag></template></el-table-column><el-table-column label="签署角色" min-width="260"><template slot-scope="scope"><span v-for="item in scope.row.recipients || []" :key="item.recipientId" class="remote-role">{{ item.roleName || item.recipientId }}（{{ item.recipientType }}）</span></template></el-table-column><el-table-column label="普通控件" min-width="220"><template slot-scope="scope"><span v-for="item in scope.row.components || []" :key="item.componentId" class="remote-role">{{ item.componentName || item.componentId }}</span></template></el-table-column><el-table-column label="操作" width="100"><template slot-scope="scope"><el-button type="text" size="mini" :disabled="!scope.row.enabled" @click="useRemoteTemplate(scope.row)">使用模板</el-button></template></el-table-column>
      </el-table>
    </el-dialog>
    <el-dialog :title="`${fixedValueManageTemplate.label || '合同'}固定值配置`" :visible.sync="fixedValueManageDialogOpen" width="920px" append-to-body>
      <el-alert title="固定值只对当前合同模板类型生效；字段映射中将显示为“中文说明（固定值）”。" type="info" :closable="false" show-icon class="validation-tip" />
      <div class="table-head"><el-button v-hasPermi="['dist:company:edit']" type="primary" icon="el-icon-plus" size="small" @click="openFixedValueDialog()">新增固定值</el-button></div>
      <el-table v-loading="fixedValueLoading" :data="fixedValues" border>
        <el-table-column label="中文说明" prop="description" min-width="220" />
        <el-table-column label="固定值" prop="fixedValue" min-width="330" show-overflow-tooltip />
        <el-table-column label="更新时间" prop="updateTime" width="165" />
        <el-table-column label="操作" width="150"><template slot-scope="scope"><el-button v-hasPermi="['dist:company:edit']" type="text" size="mini" @click="openFixedValueDialog(scope.row)">编辑</el-button><el-button v-hasPermi="['dist:company:remove']" type="text" size="mini" @click="removeFixedValue(scope.row)">删除</el-button></template></el-table-column>
      </el-table>
      <el-empty v-if="!fixedValueLoading && !fixedValues.length" description="当前类型尚未配置固定值，请先新增" />
      <div slot="footer"><el-button @click="fixedValueManageDialogOpen = false">关闭</el-button></div>
    </el-dialog>
    <el-dialog :title="fixedValueForm.id ? '编辑合同固定值' : '新增合同固定值'" :visible.sync="fixedValueDialogOpen" width="560px" append-to-body>
      <el-form :model="fixedValueForm" label-width="110px" size="small">
        <el-form-item label="合同模板类型" required><el-select v-model="fixedValueForm.templateKey" filterable placeholder="选择合同模板类型" :disabled="!!fixedValueForm.id || !!fixedValueManageTemplate.value"><el-option v-for="item in contractTypeOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
        <el-form-item label="中文说明" required><el-input v-model="fixedValueForm.description" maxlength="128" show-word-limit placeholder="例如：甲方公司名称" /></el-form-item>
        <el-form-item label="固定值" required><el-input v-model="fixedValueForm.fixedValue" type="textarea" :rows="3" maxlength="512" show-word-limit placeholder="实际发送给企宗的文本内容" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="fixedValueForm.remark" type="textarea" :rows="2" maxlength="500" /></el-form-item>
      </el-form>
      <div slot="footer"><el-button @click="fixedValueDialogOpen = false">取消</el-button><el-button v-hasPermi="['dist:company:edit']" type="primary" :loading="fixedValueSaving" @click="saveFixedValue">保存</el-button></div>
    </el-dialog>
    <el-dialog title="模板业务字段映射" :visible.sync="mappingDialogOpen" width="96%" top="5vh" append-to-body>
      <el-alert title="单选选项仅用于企宗 SELECTOR：一个控件选择一个选项名称。全款和贷款是两个独立 CHECK_BOX 控件，请分别绑定布尔业务字段；签署方控件不能在发起时填写。" type="info" :closable="false" show-icon class="validation-tip" />
      <el-table v-loading="mappingSourcesLoading" :data="fieldMappings" border class="mapping-table">
        <el-table-column label="模板控件 ID" min-width="210"><template slot-scope="scope"><el-input v-model="scope.row.componentId" size="small" placeholder="完整 ID，例如 ComponentId_6" /></template></el-table-column>
        <el-table-column label="取值方式" width="330"><template slot-scope="scope"><el-radio-group v-model="scope.row.sourceMode" size="mini" @change="handleMappingModeChange(scope.row)"><el-radio-button label="dynamic">业务字段</el-radio-button><el-radio-button label="fixed">固定值</el-radio-button><el-radio-button label="date">相对日期</el-radio-button><el-radio-button label="options">单选选项</el-radio-button></el-radio-group></template></el-table-column>
        <el-table-column label="字段或固定值" min-width="280">
          <template slot-scope="scope">
            <el-select v-if="scope.row.sourceMode === 'dynamic'" v-model="scope.row.sourceKey" filterable size="small" placeholder="选择业务字段" @change="handleMappingSourceChange(scope.row)">
              <el-option v-for="item in mappingSources" :key="item.key" :label="`${item.label} (${item.key})`" :value="item.key">
                <span>{{ item.label }}</span><span class="mapping-option-key">{{ item.key }}</span>
              </el-option>
            </el-select>
            <el-select v-else-if="scope.row.sourceMode === 'fixed'" v-model="scope.row.fixedValueId" filterable size="small" placeholder="选择已配置固定值" @change="handleFixedValueChange(scope.row)">
              <el-option v-for="item in mappingFixedValues" :key="item.id" :label="`${item.description}（${item.fixedValue}）`" :value="item.id" />
            </el-select>
            <div v-else-if="scope.row.sourceMode === 'date'"><el-select v-model="scope.row.dateRuleId" filterable size="small" placeholder="选择日期规则"><el-option v-for="item in mappingDateRules" :key="item.id" :label="`${item.description}（${formatDateRule(item)}）`" :value="item.id" /></el-select><el-select v-model="scope.row.datePart" size="small" placeholder="填充部分"><el-option label="年" value="YEAR" /><el-option label="月" value="MONTH" /><el-option label="日" value="DAY" /><el-option label="完整日期" value="FULL_DATE" /></el-select></div>
            <div v-else-if="scope.row.sourceMode === 'options'" class="option-mapping-list">
              <el-select v-model="scope.row.sourceKey" filterable size="small" placeholder="选择业务字段" @change="handleMappingSourceChange(scope.row)">
                <el-option v-for="item in mappingSources.filter(source => source.transformType === 'TEXT')" :key="item.key" :label="`${item.label} (${item.key})`" :value="item.key">
                  <span>{{ item.label }}</span><span class="mapping-option-key">{{ item.key }}</span>
                </el-option>
              </el-select>
              <div v-for="(option, optionIndex) in scope.row.optionMappings" :key="optionIndex" class="option-mapping-row"><el-input v-model="option.sourceValue" size="mini" placeholder="业务值，如 full" /><span>→</span><el-input v-model="option.optionName" size="mini" placeholder="企宗选项名称，如 全款" /><el-button type="text" size="mini" @click="scope.row.optionMappings.splice(optionIndex, 1)">删除</el-button></div>
              <el-button type="text" size="mini" icon="el-icon-plus" @click="scope.row.optionMappings.push({ sourceValue: '', optionName: '' })">添加选项映射</el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="当前示例" min-width="190" show-overflow-tooltip><template slot-scope="scope"><span :class="{ muted: !mappingPreview(scope.row).available }">{{ mappingPreview(scope.row).text }}</span></template></el-table-column>
        <el-table-column label="转换" width="135"><template slot-scope="scope"><el-select v-model="scope.row.transformType" :disabled="scope.row.sourceMode === 'fixed' || scope.row.sourceMode === 'options' || isBooleanSource(scope.row) || (scope.row.sourceMode === 'date' && scope.row.datePart !== 'FULL_DATE')" size="small"><el-option label="文本" value="TEXT" /><el-option label="金额(分→元)" value="MONEY_CENTS" /><el-option label="布尔" value="BOOLEAN" /><el-option label="日期" value="DATE" /></el-select></template></el-table-column>
        <el-table-column label="必填" width="70"><template slot-scope="scope"><el-switch v-model="scope.row.required" /></template></el-table-column>
        <el-table-column label="启用" width="70"><template slot-scope="scope"><el-switch v-model="scope.row.enabled" active-value="1" inactive-value="0" /></template></el-table-column>
        <el-table-column label="操作" width="70"><template slot-scope="scope"><el-button type="text" size="mini" @click="removeFieldMapping(scope.$index)">删除</el-button></template></el-table-column>
      </el-table>
      <el-alert v-if="!mappingSourcesLoading && !mappingFixedValues.length" type="warning" :closable="false" show-icon class="validation-tip"><template slot="default"><span>当前模板类型尚未配置固定值；如需使用固定值，请先到“合同固定值”页签新增。</span><el-button type="text" size="mini" @click="goFixedValueManagement">前往管理</el-button></template></el-alert>
      <el-button type="text" icon="el-icon-plus" @click="addFieldMapping">新增映射</el-button>
      <el-button v-if="mappingTemplate && mappingTemplate.templateKey === 'car_purchase'" type="text" icon="el-icon-plus" @click="addPaymentCheckboxMappings">添加全款/按揭两个勾选框</el-button>
      <el-button type="text" @click="openDateRuleManager">管理相对日期规则</el-button>
      <div slot="footer"><el-button @click="mappingDialogOpen = false">取消</el-button><el-button type="primary" :loading="mappingSaving" @click="saveFieldMappings">保存映射</el-button></div>
    </el-dialog>
    <el-dialog title="合同相对日期规则" :visible.sync="dateRuleDialogOpen" width="760px" append-to-body>
      <el-alert title="以首次发起电子签流程尝试当天（北京时间）为基准；日期在调用企宗前冻结，失败重试也不会顺延。零偏移表示当天。" type="info" :closable="false" show-icon />
      <el-table :data="mappingDateRules" border size="mini"><el-table-column prop="description" label="规则名称" /><el-table-column prop="yearOffset" label="年偏移" /><el-table-column prop="monthOffset" label="月偏移" /><el-table-column prop="dayOffset" label="日偏移" /><el-table-column label="操作" width="130"><template slot-scope="scope"><el-button type="text" @click="editDateRule(scope.row)">编辑</el-button><el-button type="text" @click="removeDateRule(scope.row)">删除</el-button></template></el-table-column></el-table>
      <el-form :inline="true" :model="dateRuleForm" size="small" class="date-rule-form"><el-form-item label="规则名称"><el-input v-model="dateRuleForm.description" placeholder="例如：尾款截止日" /></el-form-item><el-form-item label="年偏移"><el-input-number v-model="dateRuleForm.yearOffset" :min="-2147483648" :max="2147483647" :precision="0" /></el-form-item><el-form-item label="月偏移"><el-input-number v-model="dateRuleForm.monthOffset" :min="-2147483648" :max="2147483647" :precision="0" /></el-form-item><el-form-item label="日偏移"><el-input-number v-model="dateRuleForm.dayOffset" :min="-2147483648" :max="2147483647" :precision="0" /></el-form-item><el-form-item><el-button type="primary" :loading="dateRuleSaving" @click="saveDateRule">保存规则</el-button></el-form-item></el-form>
      <div slot="footer"><el-button @click="dateRuleDialogOpen = false">关闭</el-button></div>
    </el-dialog>
    <el-dialog :title="dialogTitle" :visible.sync="dialogOpen" width="900px" append-to-body>
      <el-form ref="form" :model="form" :rules="rules" label-width="115px" size="small">
        <el-alert v-if="applicationContext" title="此主体由门店升级代理申请带入，层级和申请区域已锁定；如暂时没有上级主体，也可以先保存，后续再完善组织链。" type="info" :closable="false" show-icon class="application-context-alert" />
        <el-divider content-position="left">主体和工商信息</el-divider>
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="主体层级" prop="companyType"><el-select v-model="form.companyType" :disabled="!!applicationContext" placeholder="请选择层级" @change="handleTypeChange"><el-option v-for="item in companyTypes" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item></el-col>
          <el-col :span="16"><el-form-item label="主体全称" prop="companyName"><el-input v-model="form.companyName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="主体简称"><el-input v-model="form.shortName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="上级主体"><el-select v-model="form.parentId" clearable filterable placeholder="请选择上级主体"><el-option v-for="item in parentCompanyOptions" :key="item.id" :label="item.label" :value="item.id" /></el-select></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="统一社会信用代码"><el-input v-model="form.unifiedSocialCreditCode" /></el-form-item></el-col><el-col :span="12"><el-form-item label="成立日期"><el-date-picker v-model="form.establishedDate" value-format="yyyy-MM-dd" type="date" placeholder="选择日期" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="注册地址"><el-input v-model="form.registeredAddress" /></el-form-item></el-col><el-col :span="8"><el-form-item label="注册资本"><el-input v-model="form.registeredCapital" /></el-form-item></el-col><el-col :span="8"><el-form-item label="省份"><el-input v-model="form.provinceName" :disabled="!!applicationContext" /></el-form-item></el-col><el-col :span="8"><el-form-item label="城市 / 区县"><el-input v-model="form.cityName" :disabled="!!applicationContext" placeholder="城市" /><el-input v-model="form.districtName" :disabled="!!applicationContext" class="district-input" placeholder="区县" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="法定代表人"><el-input v-model="form.legalPersonName" /></el-form-item></el-col><el-col :span="8"><el-form-item label="法人身份证号"><el-input v-model="form.legalPersonIdCardNo" placeholder="编辑时留空表示保持原值" /></el-form-item></el-col><el-col :span="8"><el-form-item label="法人手机号"><el-input v-model="form.legalPersonPhone" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="经营范围"><el-input v-model="form.businessScope" type="textarea" :rows="2" /></el-form-item></el-col><el-col :span="8"><el-form-item label="关联门店"><el-select v-model="form.storeId" clearable filterable :disabled="form.companyType !== 'store'" placeholder="门店主体必选"><el-option v-for="item in stores" :key="item.id" :label="item.storeName" :value="item.id" /></el-select></el-form-item></el-col><el-col :span="8"><el-form-item label="主体状态"><el-select v-model="form.status"><el-option label="正常" value="0" /><el-option label="停用" value="1" /></el-select></el-form-item></el-col>
        </el-row>
        <el-divider content-position="left">企宗电子签企业身份</el-divider>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="企业身份 ID（选填）"><el-input v-model="form.qizongOrganizationOpenId" placeholder="仅子公司或非默认企业签署时填写" /></el-form-item></el-col><el-col :span="12"><el-form-item label="企宗企业名称"><el-input v-model="form.qizongOrganizationName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="经办人 ID"><el-input v-model="form.qizongOperatorOpenId" placeholder="企宗企业经办人 OpenId，必填" /></el-form-item></el-col><el-col :span="12"><el-form-item label="企业印章 ID"><el-input v-model="form.qizongSealId" /></el-form-item></el-col><el-col :span="12"><el-form-item label="企业签署人"><el-input v-model="form.qizongSignerName" /></el-form-item></el-col><el-col :span="12"><el-form-item label="签署人手机号"><el-input v-model="form.qizongSignerMobile" /></el-form-item></el-col></el-row>
        <el-divider content-position="left">文件和备注</el-divider>
        <el-row :gutter="16"><el-col :span="12"><el-form-item label="营业执照"><el-upload action="#" :show-file-list="false" :http-request="uploadLicense"><el-button size="small" icon="el-icon-upload2">上传营业执照</el-button></el-upload><span class="file-name">{{ form.businessLicenseFileName || '未上传' }}</span></el-form-item></el-col><el-col :span="12"><el-form-item label="电子公章"><el-upload action="#" :show-file-list="false" :http-request="uploadSeal"><el-button size="small" icon="el-icon-upload2">上传电子公章</el-button></el-upload><span class="file-name">{{ form.sealFileName || '未上传' }}</span></el-form-item></el-col><el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item></el-col></el-row>
      </el-form>
      <div slot="footer"><el-button @click="dialogOpen = false">取消</el-button><el-button type="primary" :loading="companySaving" @click="submitForm">保存</el-button></div>
    </el-dialog>
  </div>
</template>

<script>
import { addContractTemplateDateRule, addContractTemplateFixedValue, addDistCompany, deleteContractTemplateDateRule, deleteContractTemplateFixedValue, deleteDistCompany, getDistCompany, listContractTemplateDateRules, listContractTemplateFixedValues, listDistCompany, listDistCompanyOptions, listDistCompanyQizongValidations, listDistContractTemplateFieldSources, listDistContractTemplates, listRemoteQizongTemplates, updateContractTemplateDateRule, updateContractTemplateFixedValue, updateDistCompany, updateDistContractTemplate, uploadDistCompanyFile, verifyDistCompanyQizong, verifyDistCompanyQizongTemplate } from '@/api/dist/company'
import { listDistStoreAll } from '@/api/dist/store'

const emptyForm = () => ({ id: undefined, parentId: undefined, companyType: 'store', companyName: '', shortName: '', unifiedSocialCreditCode: '', registeredAddress: '', businessScope: '', registeredCapital: '', establishedDate: undefined, provinceName: '', cityName: '', districtName: '', legalPersonName: '', legalPersonIdCardNo: '', legalPersonPhone: '', businessLicenseObjectKey: '', businessLicenseFileName: '', sealObjectKey: '', sealFileName: '', qizongOrganizationOpenId: '', qizongOrganizationName: '', qizongOperatorOpenId: '', qizongSignerName: '', qizongSignerMobile: '', qizongSealId: '', qizongStatus: 'unconfigured', storeId: undefined, status: '0', remark: '' })

export default {
  name: 'DistCompanyAdmin',
  data() { return { activeTab: 'companies', loading: false, companySaving: false, templateLoading: false, fixedValueLoading: false, fixedValueSummaryLoading: false, fixedValueSaving: false, fixedValueCounts: {}, fixedValues: [], fixedValueManageDialogOpen: false, fixedValueManageTemplate: {}, fixedValueDialogOpen: false, fixedValueForm: { id: undefined, templateKey: '', fixedValue: '', description: '', remark: '' }, verifyingCompanyId: undefined, subjectVerifying: false, verifyingTemplateId: undefined, validationDialogOpen: false, validationLoading: false, validationCompany: null, validations: [], mappingDialogOpen: false, mappingSaving: false, mappingSourcesLoading: false, mappingTemplate: null, mappingSources: [], mappingFixedValues: [], mappingDateRules: [], dateRuleDialogOpen: false, dateRuleSaving: false, dateRuleForm: { id: undefined, templateKey: "", description: "", yearOffset: 0, monthOffset: 1, dayOffset: 0 }, fieldMappings: [], remoteTemplateDialogOpen: false, remoteTemplateLoading: false, remoteTemplateCompanyId: undefined, remoteTemplateId: '', remoteTemplates: [], remoteTemplateTarget: null, dialogOpen: false, dialogTitle: '', applicationContext: null, list: [], total: 0, templates: [], stores: [], companyOptions: [], queryParams: { pageNum: 1, pageSize: 10, keyword: undefined, companyType: undefined, status: undefined }, form: emptyForm(), companyTypes: [{ label: '集团（总公司）', value: 'group' }, { label: '省级分公司', value: 'province' }, { label: '市级分公司', value: 'city' }, { label: '区县分公司', value: 'district' }, { label: '门店主体', value: 'store' }], contractTypeOptions: [{ label: '购车合同', value: 'car_purchase' }, { label: '分销商授权及转介绍奖励合同', value: 'distributor_authorization' }, { label: '营销经理协议', value: 'marketing_manager' }, { label: '城市标准门店合作服务协议', value: 'store_cooperation' }, { label: '区域授权书', value: 'area_authorization' }, { label: '区域运营协议', value: 'region_operation' }, { label: '省级事业合伙人服务协议', value: 'province_operation' }, { label: '市级事业合伙人服务协议', value: 'city_operation' }, { label: '区县级事业合伙人服务协议', value: 'district_operation' }], rules: { companyType: [{ required: true, message: '请选择主体层级', trigger: 'change' }], companyName: [{ required: true, message: '请输入主体全称', trigger: 'blur' }] } } },
  computed: { parentCompanyOptions() { const parentType = { province: 'group', city: 'province', district: 'city', store: 'district' }[this.form.companyType]; return this.companyOptions.filter(item => item.companyType === parentType && item.id !== this.form.id) }, headquartersOptions() { return this.companyOptions.filter(item => item.companyType === 'group' && !item.parentId) } },
  watch: { activeTab(value) { if (value === 'templates' && !this.templates.length) this.loadTemplates(); if (value === 'fixedValues') this.loadFixedValueSummary() } },
  created() { this.activeTab = ['templates', 'fixedValues'].includes(this.$route.query.tab) ? this.$route.query.tab : 'companies'; this.loadList(); this.loadCompanyOptions().then(() => { if (this.$route.query.action === 'add-agent-company') this.handleAddCompanyFromRoute(); if (this.$route.query.action === 'edit-agent-company') this.handleEditCompanyFromRoute() }); this.loadStores() },
  methods: {
    typeLabel(value) { const item = this.companyTypes.find(item => item.value === value); return item ? item.label : value || '-' },
    qizongStatusLabel(value) { return value === 'ready' ? '可签署' : (value === 'suspended' ? '已停用' : (value === 'pending_verification' ? '待校验' : '未配置')) },
    loadList() { this.loading = true; listDistCompany(this.queryParams).then(res => { const data = res.data || {}; this.list = data.records || []; this.total = data.total || 0 }).finally(() => { this.loading = false }) },
    loadCompanyOptions() { return listDistCompanyOptions().then(res => { this.companyOptions = res.data || []; return this.companyOptions }) }, loadStores() { listDistStoreAll().then(res => { this.stores = res.data || [] }) },
    loadTemplates() { this.templateLoading = true; listDistContractTemplates({ providerCode: 'qizong' }).then(res => { const defaultHeadquartersId = this.headquartersOptions[0] && this.headquartersOptions[0].id; this.templates = (res.data || []).map(item => ({ ...item, signingCompanyIds: Array.isArray(item.signingCompanyIds) && item.signingCompanyIds.length ? item.signingCompanyIds : (defaultHeadquartersId ? [defaultHeadquartersId] : []) })) }).finally(() => { this.templateLoading = false }) },
    loadFixedValueSummary() { this.fixedValueSummaryLoading = true; return listContractTemplateFixedValues().then(res => { this.fixedValueCounts = (res.data || []).reduce((counts, item) => { counts[item.templateKey] = (counts[item.templateKey] || 0) + 1; return counts }, {}) }).finally(() => { this.fixedValueSummaryLoading = false }) },
    fixedValueCount(templateKey) { return this.fixedValueCounts[templateKey] || 0 },
    loadFixedValues(templateKey) { const key = templateKey || this.fixedValueManageTemplate.value; if (!key) { this.fixedValues = []; return Promise.resolve() } this.fixedValueLoading = true; return listContractTemplateFixedValues(key).then(res => { this.fixedValues = res.data || [] }).finally(() => { this.fixedValueLoading = false }) },
    templateTypeLabel(value) { const item = this.contractTypeOptions.find(item => item.value === value); return item ? item.label : value || '-' },
    openFixedValueManager(template) { this.fixedValueManageTemplate = template || {}; this.fixedValueManageDialogOpen = true; return this.loadFixedValues(template && template.value) },
    openFixedValueDialog(row) { this.fixedValueForm = row ? { id: row.id, templateKey: row.templateKey, fixedValue: row.fixedValue, description: row.description, remark: row.remark || '' } : { id: undefined, templateKey: this.fixedValueManageTemplate.value || this.contractTypeOptions[0].value, fixedValue: '', description: '', remark: '' }; this.fixedValueDialogOpen = true },
    saveFixedValue() { const form = this.fixedValueForm; if (!form.templateKey) return this.$modal.msgError('请选择合同模板类型'); if (!String(form.fixedValue || '').trim()) return this.$modal.msgError('请输入固定值'); if (!String(form.description || '').trim()) return this.$modal.msgError('请输入固定值中文说明'); this.fixedValueSaving = true; const request = form.id ? updateContractTemplateFixedValue(form) : addContractTemplateFixedValue(form); request.then(() => { this.$modal.msgSuccess('固定值配置已保存'); this.fixedValueDialogOpen = false; return Promise.all([this.loadFixedValues(), this.loadFixedValueSummary()]) }).finally(() => { this.fixedValueSaving = false }) },
    removeFixedValue(row) { this.$modal.confirm(`确认删除固定值“${row.description}”吗？已被字段映射使用的固定值不能删除。`).then(() => deleteContractTemplateFixedValue(row.id)).then(() => { this.$modal.msgSuccess('固定值已删除'); return Promise.all([this.loadFixedValues(), this.loadFixedValueSummary()]) }).catch(() => {}) },
    resetQuery() { this.queryParams = { pageNum: 1, pageSize: 10, keyword: undefined, companyType: undefined, status: undefined }; this.loadList() },
    handleAdd() { this.applicationContext = null; this.form = emptyForm(); this.dialogTitle = '新增分公司主体'; this.dialogOpen = true },
    handleAddCompanyFromRoute() {
      const query = this.$route.query || {}
      const companyType = ['province', 'city', 'district'].includes(query.targetLevel) ? query.targetLevel : null
      if (!query.applicationId || !companyType || (query.returnRoute && query.returnRoute !== 'StoreAgentUpgrade')) {
        this.$modal.msgError('申请主体上下文不完整，请从门店升级代理审核页重新操作')
        return
      }
      // 申请上下文只允许由升级审核页带入，避免通过手工 URL 创建不属于当前申请区域的主体。
      this.applicationContext = { applicationId: query.applicationId, targetLevel: companyType, returnRoute: 'StoreAgentUpgrade', reason: query.reason || '' }
      const region = [query.provinceName, query.cityName, query.districtName].filter(Boolean)
      const regionLabel = region.join('')
      this.form = { ...emptyForm(), companyType, companyName: `${regionLabel || '申请区域'}${this.typeLabel(companyType)}`, provinceName: query.provinceName || '', cityName: query.cityName || '', districtName: query.districtName || '', status: '0' }
      const existing = this.companyOptions.find(item => item.companyType === companyType
        && item.companyName === this.form.companyName && item.provinceName === this.form.provinceName
        && (companyType === 'province' || item.cityName === this.form.cityName)
        && (companyType !== 'district' || item.districtName === this.form.districtName))
      if (existing) {
        this.$modal.msgInfo(`同区域主体已存在（ID ${existing.id}），请直接绑定现有主体`)
        this.$router.replace({ name: 'StoreAgentUpgrade', query: { applicationId: query.applicationId, companyId: existing.id, reason: query.reason || '' } }).catch(() => {})
        return
      }
      this.form.parentId = this.findParentCompanyId(companyType, this.form)
      this.dialogTitle = '新增匹配分公司主体'
      this.dialogOpen = true
      this.$nextTick(() => { if (this.$refs.form) this.$refs.form.clearValidate() })
    },
    handleEditCompanyFromRoute() {
      const query = this.$route.query || {}
      if (!query.companyId) return this.$modal.msgError('主体编号缺失，请从审核申请重新进入')
      getDistCompany(query.companyId).then(res => {
        const company = res.data || {}
        this.applicationContext = query.applicationId && query.returnRoute
          ? { applicationId: query.applicationId, targetLevel: company.companyType, returnRoute: query.returnRoute, reason: query.reason || '' }
          : null
        this.form = { ...emptyForm(), ...company }
        this.dialogTitle = '维护申请匹配主体'
        this.dialogOpen = true
      }).catch(() => { this.$modal.msgError('匹配主体加载失败，请刷新后重试') })
    },
    findParentCompanyId(companyType, form) { const parentType = { province: 'group', city: 'province', district: 'city' }[companyType]; const candidates = this.companyOptions.filter(item => item.companyType === parentType); if (companyType === 'province') return candidates.find(item => !item.parentId)?.id; if (companyType === 'city') return candidates.find(item => item.provinceName === form.provinceName)?.id; return candidates.find(item => item.provinceName === form.provinceName && item.cityName === form.cityName)?.id },
    handleEdit(row) { this.applicationContext = null; getDistCompany(row.id).then(res => { this.form = { ...emptyForm(), ...(res.data || {}) }; this.dialogTitle = '编辑分公司主体'; this.dialogOpen = true }) },
    handleTypeChange() { this.form.parentId = undefined; if (this.form.companyType !== 'store') this.form.storeId = undefined },
    submitForm() {
      if (this.companySaving) return
      this.$refs.form.validate(valid => {
        if (!valid || this.companySaving) return
        if (this.form.companyType === 'store' && !this.form.storeId) return this.$modal.msgError('门店主体必须关联门店')
        if (this.applicationContext && this.form.companyType !== this.applicationContext.targetLevel) return this.$modal.msgError('主体层级不能偏离当前升级申请')
        const context = this.applicationContext
        // 申请导入主体允许暂时无上级公司；普通主体维护仍由后端强制校验直属上级。
        const payload = context ? { ...this.form, allowUnboundParent: true } : this.form
        this.companySaving = true
        const request = this.form.id ? updateDistCompany(payload) : addDistCompany(payload)
        request.then(res => {
          const savedId = this.form.id || (res && res.data)
          if (!savedId) return this.$modal.msgError('主体保存成功但未返回主体编号，请刷新后重试')
          this.$modal.msgSuccess('主体资料已保存')
          this.dialogOpen = false
          this.applicationContext = null
          if (context) {
            this.$router.push({ name: context.returnRoute, query: { applicationId: context.applicationId, companyId: savedId, reason: context.reason } }).catch(() => { this.$modal.msgError('审核页面打开失败，请从菜单重新进入门店升级代理') })
            return
          }
          this.loadList()
          this.loadCompanyOptions()
        }).finally(() => { this.companySaving = false })
      })
    },
    uploadLicense(option) { this.uploadFile('businessLicense', option) }, uploadSeal(option) { this.uploadFile('seal', option) },
    uploadFile(type, option) { if (!this.form.id) return this.$modal.msgError('请先保存主体资料，再上传文件'); uploadDistCompanyFile(this.form.id, type, option.file).then(() => { this.$modal.msgSuccess('文件上传成功'); return getDistCompany(this.form.id) }).then(res => { this.form = { ...this.form, ...(res.data || {}) } }) },
    saveTemplate(row) {
      if (!row.signingCompanyIds || !row.signingCompanyIds.length) return this.$modal.msgError('请为合同模板选择集团总公司签约主体')
      return updateDistContractTemplate({ ...row, applicableCompanyType: 'group', counterpartyOrganizationRoleKey: null, signingCompanyIds: row.signingCompanyIds }).then(() => {
        this.$modal.msgSuccess('总部合同模板配置已保存，相关联机校验已失效，请重新校验')
        const refreshes = [this.loadTemplates()]
        if (this.validationDialogOpen && this.validationCompany) {
          refreshes.push(this.loadValidations(this.validationCompany.id))
        }
        return Promise.all(refreshes)
      })
    },
    openRemoteTemplates(row) { this.remoteTemplateTarget = row; this.remoteTemplateId = row.templateCode || ''; this.remoteTemplates = []; this.remoteTemplateCompanyId = this.headquartersOptions[0] && this.headquartersOptions[0].id; this.remoteTemplateDialogOpen = true },
    queryRemoteTemplates() { if (!this.remoteTemplateCompanyId) return this.$modal.msgError('请先维护并选择启用的集团类型总公司'); this.remoteTemplateLoading = true; listRemoteQizongTemplates(this.remoteTemplateCompanyId, { templateId: this.remoteTemplateId || undefined, offset: 0, limit: 100 }).then(res => { this.remoteTemplates = (res.data || {}).templates || []; if (!this.remoteTemplates.length) this.$modal.msgInfo('企宗未返回可用模板') }).finally(() => { this.remoteTemplateLoading = false }) },
    useRemoteTemplate(template) {
      if (!this.remoteTemplateTarget) return
      const recipients = template.recipients || []
      const enterpriseTypes = ['ENTERPRISE', 'ORGANIZATION']
      const personTypes = ['INDIVIDUAL', 'PERSON']
      const recipientType = item => String(item.recipientType || '').toUpperCase()
      const organization = recipients.find(item => item.isPromoter && enterpriseTypes.includes(recipientType(item))) || recipients.find(item => enterpriseTypes.includes(recipientType(item)))
      const person = recipients.find(item => personTypes.includes(recipientType(item)))
      if (!organization || !person) return this.$modal.msgError('该企宗模板必须包含总部企业和个人签署角色')
      const target = this.remoteTemplateTarget
      Object.assign(target, { templateCode: template.templateId, templateVersion: template.templateVersion || '', organizationRoleKey: organization.recipientId, personRoleKey: person.recipientId, counterpartyOrganizationRoleKey: null, applicableCompanyType: 'group', signingCompanyIds: this.remoteTemplateCompanyId ? [this.remoteTemplateCompanyId] : [] })
      this.saveTemplate(target).then(() => {
        this.remoteTemplateDialogOpen = false
        this.$modal.msgSuccess('已获取并保存企宗模板配置，联机校验已同步为新版本')
      })
    },
    verifyQizong(row) { this.verifyingCompanyId = row.id; this.validationCompany = row; this.validationDialogOpen = true; this.loadValidations(row.id).finally(() => { this.verifyingCompanyId = undefined }) },
    loadValidations(companyId) { this.validationLoading = true; return listDistCompanyQizongValidations(companyId).then(res => { this.validations = res.data || [] }).finally(() => { this.validationLoading = false }) },
    verifySubject() { if (!this.validationCompany) return; this.subjectVerifying = true; verifyDistCompanyQizong(this.validationCompany.id).then(() => { this.$modal.msgSuccess('企宗电子签主体校验通过'); return getDistCompany(this.validationCompany.id) }).then(res => { this.validationCompany = { ...this.validationCompany, ...(res.data || {}) }; this.loadList(); return this.loadValidations(this.validationCompany.id) }).finally(() => { this.subjectVerifying = false }) },
    validationStatusLabel(value) { return value === 'PASSED' ? '已通过' : (value === 'FAILED' ? '失败' : (value === 'STALE' ? '需重校验' : '未校验')) },
    validationTagType(value) { return value === 'PASSED' ? 'success' : (value === 'FAILED' ? 'danger' : 'warning') },
    verifyTemplateOnline(row) { if (!this.validationCompany) return; this.verifyingTemplateId = row.templateId; verifyDistCompanyQizongTemplate(this.validationCompany.id, row.templateId).then(res => { const result = res.data || {}; this.$modal[result.validationStatus === 'PASSED' ? 'msgSuccess' : 'msgError'](result.validationMessage || '模板联机校验完成'); return this.loadValidations(this.validationCompany.id) }).finally(() => { this.verifyingTemplateId = undefined }) },
    openFieldMappings(row) {
      this.mappingTemplate = row
      this.fieldMappings = JSON.parse(JSON.stringify(row.fieldMappings || [])).map(item => ({
        ...item,
        // 旧配置可能把金额字段误存为单选；展示和下次保存时恢复为业务字段及分转元转换。
        sourceMode: item.optionMappings && !String(item.sourceKey || '').endsWith('Cents') ? 'options' : (item.dateRuleId ? 'date' : (item.sourceKey ? 'dynamic' : 'fixed')),
        optionMappings: String(item.sourceKey || '').endsWith('Cents') ? [] : this.parseOptionMappings(item.optionMappings),
        fixedValueId: item.fixedValueId || null,
        transformType: item.optionMappings && String(item.sourceKey || '').endsWith('Cents') ? 'MONEY_CENTS' : (item.transformType || 'TEXT')
      }))
      this.mappingDialogOpen = true
      this.mappingSourcesLoading = true
      this.mappingFixedValues = []
      Promise.all([listDistContractTemplateFieldSources(row.id), listContractTemplateFixedValues(row.templateKey), listContractTemplateDateRules(row.templateKey)]).then(([sources, fixedValues, dateRules]) => {
        this.mappingSources = sources.data || []
        this.mappingFixedValues = fixedValues.data || []
        this.mappingDateRules = dateRules.data || []
        // 旧页面曾把 CHECK_BOX 的布尔来源保存为 TEXT/TEXT；加载时按来源类型恢复。
        this.fieldMappings.filter(item => item.sourceMode === 'dynamic' && this.isBooleanSource(item))
          .forEach(item => { item.valueType = 'BOOLEAN'; item.transformType = 'BOOLEAN' })
      }).finally(() => { this.mappingSourcesLoading = false })
    },
    addFieldMapping() { this.fieldMappings.push({ componentId: '', sourceMode: 'dynamic', sourceKey: '', fixedValueId: null, defaultValue: '', transformType: 'TEXT', required: false, enabled: '1' }) },
    addPaymentCheckboxMappings() {
      // 两个企宗 CHECK_BOX 分别填写各自的 ComponentId；业务快照保证两项互斥。
      for (const sourceKey of ['fullPaymentSelected', 'loanSelected']) {
        if (this.fieldMappings.some(item => item.sourceKey === sourceKey && item.enabled !== '0')) continue
        this.fieldMappings.push({ componentId: '', sourceMode: 'dynamic', sourceKey, valueType: 'BOOLEAN', transformType: 'BOOLEAN', required: false, enabled: '1' })
      }
    },
    parseOptionMappings(value) { if (Array.isArray(value)) return value; if (!value) return []; try { const parsed = JSON.parse(value); return Array.isArray(parsed) ? parsed : [] } catch (error) { return [] } },
    isBooleanSource(row) { const source = this.mappingSources.find(item => item.key === row.sourceKey); return row.sourceMode === 'dynamic' && source && source.transformType === 'BOOLEAN' },
    openDateRuleManager() { this.dateRuleForm = { id: undefined, templateKey: this.mappingTemplate.templateKey, description: '', yearOffset: 0, monthOffset: 1, dayOffset: 0 }; this.dateRuleDialogOpen = true },
    editDateRule(row) { this.dateRuleForm = { id: row.id, templateKey: row.templateKey, description: row.description, yearOffset: row.yearOffset, monthOffset: row.monthOffset, dayOffset: row.dayOffset, remark: row.remark || '' } },
    formatDateRule(rule) { return `年 ${rule.yearOffset >= 0 ? '+' : ''}${rule.yearOffset}、月 ${rule.monthOffset >= 0 ? '+' : ''}${rule.monthOffset}、日 ${rule.dayOffset >= 0 ? '+' : ''}${rule.dayOffset}` },
    loadMappingDateRules() { return listContractTemplateDateRules(this.mappingTemplate.templateKey).then(res => { this.mappingDateRules = res.data || [] }) },
    saveDateRule() {
      const form = this.dateRuleForm
      if (!String(form.description || '').trim()) return this.$modal.msgError('请输入日期规则名称')
      if (![form.yearOffset, form.monthOffset, form.dayOffset].every(Number.isInteger)) return this.$modal.msgError('年、月、日偏移必须是整数')
      this.dateRuleSaving = true
      const request = form.id ? updateContractTemplateDateRule(form) : addContractTemplateDateRule(form)
      request.then(() => { this.$modal.msgSuccess('日期规则已保存'); this.dateRuleForm = { id: undefined, templateKey: this.mappingTemplate.templateKey, description: '', yearOffset: 0, monthOffset: 1, dayOffset: 0 }; return this.loadMappingDateRules() }).finally(() => { this.dateRuleSaving = false })
    },
    removeDateRule(row) { this.$modal.confirm(`确认删除日期规则“${row.description}”吗？`).then(() => deleteContractTemplateDateRule(row.id)).then(() => { this.$modal.msgSuccess('日期规则已删除'); return this.loadMappingDateRules() }).catch(() => {}) },
    removeFieldMapping(index) { this.fieldMappings.splice(index, 1) },
    handleMappingModeChange(row) {
      if (row.sourceMode === 'fixed') {
        row.sourceKey = ''
        row.fixedValueId = null
        row.dateRuleId = null
        row.datePart = null
        row.defaultValue = ''
        row.valueType = 'TEXT'
        row.transformType = 'TEXT'
        row.optionMappings = []
      } else {
        row.fixedValueId = null
        row.defaultValue = ''
        if (row.sourceMode === 'date') { row.sourceKey = ''; row.valueType = 'TEXT'; row.transformType = 'TEXT' } else { row.dateRuleId = null; row.datePart = null }
        if (row.sourceMode === 'options') { row.sourceKey = ''; row.optionMappings = [{ sourceValue: '', optionName: '' }]; row.valueType = 'TEXT'; row.transformType = 'TEXT' } else { row.optionMappings = []; this.handleMappingSourceChange(row) }
      }
    },
    handleMappingSourceChange(row) {
      if (row.sourceMode === 'options') { row.valueType = 'TEXT'; row.transformType = 'TEXT'; return }
      const source = this.mappingSources.find(item => item.key === row.sourceKey)
      if (source) { row.transformType = source.transformType || 'TEXT'; row.valueType = row.transformType === 'BOOLEAN' ? 'BOOLEAN' : 'TEXT' }
    },
    handleFixedValueChange(row) { const fixed = this.mappingFixedValues.find(item => item.id === row.fixedValueId); row.defaultValue = fixed ? fixed.fixedValue : '' },
    goFixedValueManagement() { const templateKey = this.mappingTemplate && this.mappingTemplate.templateKey; const template = this.contractTypeOptions.find(item => item.value === templateKey); this.mappingDialogOpen = false; this.activeTab = 'fixedValues'; this.$nextTick(() => this.openFixedValueManager(template || {})) },
    mappingPreview(row) {
      if (row.sourceMode === 'fixed') return { text: row.defaultValue || '尚未填写', available: !!row.defaultValue }
      if (row.sourceMode === 'date') {
        const rule = this.mappingDateRules.find(item => item.id === row.dateRuleId)
        if (!rule || !row.datePart) return { text: '请选择日期规则和填充部分', available: false }
        const today = new Intl.DateTimeFormat('en-US', { timeZone: 'Asia/Shanghai', year: 'numeric', month: 'numeric', day: 'numeric' }).formatToParts(new Date())
        const number = type => Number(today.find(item => item.type === type).value)
        const date = new Date(number('year'), number('month') - 1, number('day'), 12)
        const originalDay = date.getDate()
        date.setDate(1)
        date.setFullYear(date.getFullYear() + rule.yearOffset)
        date.setMonth(date.getMonth() + rule.monthOffset)
        const last = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate()
        date.setDate(Math.min(originalDay, last))
        date.setDate(date.getDate() + rule.dayOffset)
        const parts = { YEAR: String(date.getFullYear()), MONTH: String(date.getMonth() + 1).padStart(2, '0'), DAY: String(date.getDate()).padStart(2, '0') }
        parts.FULL_DATE = `${parts.YEAR}-${parts.MONTH}-${parts.DAY}`
        return { text: `今日预览：${parts[row.datePart]}`, available: true }
      }
      const source = this.mappingSources.find(item => item.key === row.sourceKey)
      if (!source) return { text: '请选择业务字段', available: false }
      if (row.sourceMode === 'options') {
        if (!source.previewAvailable) return { text: '生成合同时读取选项', available: false }
        const option = (row.optionMappings || []).find(item => String(item.sourceValue).trim() === String(source.previewValue))
        return option && String(option.optionName).trim()
          ? { text: `${source.previewValue} → ${option.optionName}`, available: true }
          : { text: `业务值 ${source.previewValue} 未配置企宗选项`, available: false }
      }
      if (row.sourceKey === 'fullPaymentSelected' || row.sourceKey === 'loanSelected') {
        return { text: `${row.sourceKey === 'fullPaymentSelected' ? '全款购车' : '按揭购车'}：选中 true，未选中 false；两项互斥`, available: true }
      }
      if (source.previewAvailable && row.transformType === 'MONEY_CENTS' && /^-?\d+$/.test(String(source.previewValue))) {
        const cents = Number(source.previewValue)
        if (Number.isSafeInteger(cents)) return { text: `${(cents / 100).toFixed(2)} 元（原始 ${cents} 分）`, available: true }
      }
      return source.previewAvailable
        ? { text: source.previewValue, available: true }
        : { text: '生成合同时读取', available: false }
    },
    saveFieldMappings() {
      if (!this.mappingTemplate) return
      const seen = new Set()
      for (let index = 0; index < this.fieldMappings.length; index++) {
        const row = this.fieldMappings[index]
        const position = `第 ${index + 1} 行`
        if (!String(row.componentId || '').trim()) return this.$modal.msgError(`${position}未填写模板控件 ID`)
        const componentId = String(row.componentId).trim()
        if (seen.has(componentId)) return this.$modal.msgError(`${position}的模板控件 ID 与其他行重复`)
        seen.add(componentId)
        if (row.sourceMode === 'dynamic' && !row.sourceKey) return this.$modal.msgError(`${position}未选择业务字段`)
        if (this.isBooleanSource(row)) { row.valueType = 'BOOLEAN'; row.transformType = 'BOOLEAN' }
        if (row.sourceMode === 'fixed' && !row.fixedValueId) return this.$modal.msgError(`${position}未选择已配置固定值`)
        if (row.sourceMode === 'date' && (!row.dateRuleId || !row.datePart)) return this.$modal.msgError(`${position}未选择日期规则及填充部分`)
        if (row.sourceMode === 'options') {
          if (!row.sourceKey) return this.$modal.msgError(`${position}未选择业务字段`)
          const source = this.mappingSources.find(item => item.key === row.sourceKey)
          if (source && source.transformType !== 'TEXT') return this.$modal.msgError(`${position}仅文本业务字段可配置单选选项；金额和布尔字段请选择业务字段`)
          const optionValues = new Set()
          for (const option of row.optionMappings || []) {
            const sourceValue = String(option.sourceValue || '').trim()
            if (!sourceValue || !String(option.optionName || '').trim()) return this.$modal.msgError(`${position}的业务值和企宗选项名称不能为空`)
            if (optionValues.has(sourceValue)) return this.$modal.msgError(`${position}的业务值不能重复：${sourceValue}`)
            optionValues.add(sourceValue)
          }
          if (!optionValues.size) return this.$modal.msgError(`${position}至少需要一条单选选项映射`)
        }
      }
      const mappings = this.fieldMappings.map(row => ({
        ...row,
        componentId: String(row.componentId).trim(),
        sourceKey: row.sourceMode === 'dynamic' || row.sourceMode === 'options' ? row.sourceKey : null,
        fixedValueId: row.sourceMode === 'fixed' ? row.fixedValueId : null,
        dateRuleId: row.sourceMode === 'date' ? row.dateRuleId : null,
        datePart: row.sourceMode === 'date' ? row.datePart : null,
        optionMappings: row.sourceMode === 'options' ? row.optionMappings.map(item => ({ sourceValue: String(item.sourceValue).trim(), optionName: String(item.optionName).trim() })) : [],
        defaultValue: row.sourceMode === 'fixed' ? String(row.defaultValue || '') : null,
        transformType: row.sourceMode === 'fixed' || (row.sourceMode === 'date' && row.datePart !== 'FULL_DATE') ? 'TEXT' : row.transformType
      }))
      this.mappingSaving = true
      updateDistContractTemplate({ ...this.mappingTemplate, fieldMappings: mappings }).then(() => {
        this.mappingTemplate.fieldMappings = JSON.parse(JSON.stringify(mappings))
        this.$modal.msgSuccess('模板字段映射已保存')
      }).finally(() => { this.mappingSaving = false })
    },
    handleDelete(row) { this.$modal.confirm(`确认删除主体“${row.companyName}”吗？`).then(() => deleteDistCompany(row.id)).then(() => { this.$modal.msgSuccess('删除成功'); this.loadList(); this.loadCompanyOptions() }).catch(() => {}) }
  }
}
</script>

<style lang="scss" scoped>
.company-page { padding: 16px; background: #f5f7fa; min-height: calc(100vh - 84px); }
.application-context-alert { margin-bottom: 18px; }
.toolbar-card, .main-card { margin-bottom: 14px; }
.table-head { display: flex; align-items: center; min-height: 36px; margin-bottom: 12px; }
.table-tip { margin-left: 14px; color: #909399; font-size: 12px; }
.validation-summary { display: flex; align-items: center; gap: 14px; margin-bottom: 14px; }
.summary-label { color: #909399; }
.validation-tip { margin-bottom: 14px; }
.mapping-table { margin-bottom: 8px; }
.option-mapping-list { min-width: 300px; }.option-mapping-row { display: flex; align-items: center; gap: 6px; margin-bottom: 4px; }.option-mapping-row .el-input { flex: 1; min-width: 90px; }
.mapping-option-key { float: right; margin-left: 24px; color: #909399; font-size: 12px; }
.has-file { color: #67c23a; }.muted, .file-name { color: #909399; }.file-name { margin-left: 10px; font-size: 12px; }.district-input { margin-top: 6px; }
.el-select, .el-input, .el-date-editor { width: 100%; }.el-divider { margin: 6px 0 20px; }
</style>

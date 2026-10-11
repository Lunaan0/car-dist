<template>
  <div class="app-container">
    <el-row :gutter="12" class="summary-row"><el-col v-for="item in summaryCards" :key="item.key" :xs="12" :sm="8" :lg="4"><div class="summary-card" :class="item.className"><span>{{ item.label }}</span><strong>{{ statistics[item.key] || 0 }}</strong></div></el-col></el-row>
    <el-card v-loading="licenseFeeConfigLoading" class="license-fee-card" shadow="never">
      <div class="license-fee-card__copy">
        <strong>新车报价上牌服务费</strong>
        <span>保存后用于新的购车试算和新订单；已下单订单继续使用原报价快照。</span>
        <el-alert v-if="!licenseServiceFeeConfigured" title="尚未配置：新车试算和下单已暂停，请明确填写费用；填写0元表示免收。" type="error" :closable="false" show-icon />
        <el-tag v-else size="small" type="success">{{ licenseServiceFeeYuan === 0 ? '已明确配置为免费' : '已配置' }}</el-tag>
      </div>
      <div class="license-fee-card__action">
        <el-input-number v-model="licenseServiceFeeYuan" :min="0" :max="10000000" :precision="2" :step="100" controls-position="right" />
        <span>元</span>
        <el-button v-hasPermi="['dist:car-order-license:config']" type="primary" :loading="licenseFeeSaving" @click="saveLicenseFeeConfig">保存费用</el-button>
      </div>
    </el-card>
    <el-form ref="queryForm" :model="queryParams" :inline="true" size="small">
      <el-form-item label="办理状态" prop="licenseStatus"><el-select v-model="queryParams.licenseStatus" clearable placeholder="全部状态" style="width:132px"><el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item label="订单号" prop="orderNo"><el-input v-model="queryParams.orderNo" clearable @keyup.enter.native="handleQuery" /></el-form-item><el-form-item label="客户/VIN" prop="keyword"><el-input v-model="queryParams.keyword" clearable @keyup.enter.native="handleQuery" /></el-form-item>
      <el-form-item><el-button type="primary" icon="el-icon-search" @click="handleQuery">查询</el-button><el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button></el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="rows" border>
      <el-table-column label="购车订单" prop="orderNo" min-width="160" /><el-table-column label="客户" min-width="145"><template slot-scope="scope"><div>{{ scope.row.customerName || '-' }}</div><small>{{ scope.row.customerPhone || '-' }}</small></template></el-table-column><el-table-column label="VIN" prop="vin" min-width="145" show-overflow-tooltip />
      <el-table-column label="上牌状态" width="135" align="center"><template slot-scope="scope"><el-tag size="small" :type="statusType(scope.row.licenseStatus)">{{ statusText(scope.row.licenseStatus) }}</el-tag></template></el-table-column><el-table-column label="资料状态" width="105"><template slot-scope="scope">{{ materialText(scope.row.materialStatus) }}</template></el-table-column><el-table-column label="临牌审核" width="110" align="center"><template slot-scope="scope"><el-tag v-if="scope.row.tempPlateReviewStatus" size="mini" :type="ownerSelectionTagType(scope.row.tempPlateReviewStatus)">{{ ownerSelectionReviewText(scope.row.tempPlateReviewStatus) }}</el-tag><span v-else>-</span></template></el-table-column><el-table-column label="临牌/正式牌" width="140"><template slot-scope="scope">{{ scope.row.tempPlateNo || scope.row.plateNo || '-' }}</template></el-table-column><el-table-column label="经办人" prop="handlerName" width="110" />
      <el-table-column label="操作" width="135" fixed="right"><template slot-scope="scope"><el-button type="text" size="mini" @click="openDetail(scope.row)">办理</el-button><el-button v-if="((['ARCHIVED', 'FORMAL_DOC_COMPLETED'].includes(scope.row.licenseStatus) && scope.row.paymentType !== 'loan') || scope.row.licenseStatus === 'MORTGAGE_COMPLETED')" type="text" size="mini" @click="handleComplete(scope.row)">完成</el-button></template></el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNum" :limit.sync="queryParams.pageSize" @pagination="getList" />
    <el-drawer title="牌证办理详情" :visible.sync="detailOpen" size="760px" append-to-body @closed="stopDeliveryPolling"><div class="drawer-content">
      <el-descriptions :column="2" border size="small"><el-descriptions-item label="购车订单">{{ detail.orderNo || '-' }}</el-descriptions-item><el-descriptions-item label="客户">{{ contactText(detail.customerName, detail.customerPhone) }}</el-descriptions-item><el-descriptions-item label="VIN">{{ detail.vin || '-' }}</el-descriptions-item><el-descriptions-item label="当前状态">{{ statusText(detail.licenseStatus) }}</el-descriptions-item><el-descriptions-item label="客户选择临牌方式">{{ handlingModeText(detail.ownerHandlingMode) }}</el-descriptions-item><el-descriptions-item label="登记城市">{{ detail.registrationCity || '-' }}</el-descriptions-item><el-descriptions-item label="临牌号码">{{ detail.tempPlateNo || '-' }}</el-descriptions-item><el-descriptions-item label="正式车牌（选填）">{{ detail.plateNo || '-' }}</el-descriptions-item></el-descriptions>
      <el-tabs v-model="activeTab" class="mt16">
        <el-tab-pane label="订单实额" name="fees">
          <el-alert title="这里登记的是当前订单最终实额，不会修改全局报价，也不会追溯其他订单。五项最终费用齐全并经后台复核、车主确认后，系统才允许支付尾款。" type="info" :closable="false" show-icon class="actual-fee-hint" />
          <el-descriptions :column="2" border size="small" class="actual-fee-snapshot">
            <el-descriptions-item label="购置税报价">{{ moneyYuan(detail.quotedPurchaseTaxCents) }}</el-descriptions-item>
            <el-descriptions-item label="上牌费报价">{{ moneyYuan(detail.quotedLicenseFeeCents) }}</el-descriptions-item>
            <el-descriptions-item label="费用确认状态">{{ feeStatusText(detail.feeAdjustmentStatus) }}</el-descriptions-item>
            <el-descriptions-item label="尾款状态">{{ detail.finalPaymentPaidTime ? '已支付，禁止修改' : '未支付' }}</el-descriptions-item>
          </el-descriptions>
          <el-form :model="actualFeeForm" size="small" class="actual-fee-form">
            <div class="actual-fee-form__grid">
              <div class="actual-fee-field">
                <div class="actual-fee-field__label">购置税最终实额</div>
                <div class="actual-fee-field__control">
                  <el-input v-model.number="actualFeeForm.purchaseTaxYuan" type="number" min="0" max="10000000" step="0.01" placeholder="请输入实际金额" :disabled="Boolean(detail.finalPaymentPaidTime)"><template slot="append">元</template></el-input>
                </div>
              </div>
              <div class="actual-fee-field">
                <div class="actual-fee-field__label">上牌服务费最终实额</div>
                <div class="actual-fee-field__control">
                  <el-input v-model.number="actualFeeForm.licenseFeeYuan" type="number" min="0" max="10000000" step="0.01" placeholder="请输入实际金额" :disabled="Boolean(detail.finalPaymentPaidTime)"><template slot="append">元</template></el-input>
                  <span class="fee-field-note">填 0 表示本订单明确免收</span>
                </div>
              </div>
            </div>
            <div class="actual-fee-form__action">
              <el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="actualFeeSaving" :disabled="Boolean(detail.finalPaymentPaidTime)" @click="submitActualFees">保存订单实额</el-button>
              <span v-if="detail.finalPaymentPaidTime" class="actual-fee-form__locked">尾款已支付，金额不可修改</span>
            </div>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="资料中心" name="materials">
          <section class="material-section">
            <h3>上牌资料审核</h3>
            <el-alert title="购车发票由金融部在“车辆档案”中按付款/放款流程上传；本页负责查看、审核及补充其他上牌资料。" type="info" :closable="false" class="material-upload-hint" />
            <el-form :model="materialForm" inline size="small"><el-form-item label="资料类型"><el-select v-model="materialForm.materialType" placeholder="请选择"><el-option label="身份证明" value="IDENTITY_PROOF" /><el-option label="车辆合格证" value="VEHICLE_CERTIFICATE" /><el-option label="环保清单" value="ENVIRONMENTAL_LIST" /><el-option label="交强险凭证" value="COMPULSORY_INSURANCE" /><el-option label="商业险凭证" value="COMMERCIAL_INSURANCE" /><el-option label="人身意外险凭证" value="PERSONAL_ACCIDENT_INSURANCE" /><el-option label="进口报关单" value="IMPORT_CUSTOMS_DECLARATION" /></el-select></el-form-item><el-form-item><el-upload action="" :show-file-list="false" :http-request="uploadMaterial"><el-button type="primary" icon="el-icon-upload">上传资料</el-button></el-upload></el-form-item></el-form>
            <el-table :data="detail.materials || []" size="small" border><el-table-column label="类型" width="135"><template slot-scope="scope">{{ materialTypeText(scope.row.materialType) }}</template></el-table-column><el-table-column label="来源" width="85" align="center"><template slot-scope="scope"><el-tag size="mini" :type="scope.row.materialSource === 'CUSTOMER' ? 'success' : 'info'">{{ materialSourceText(scope.row.materialSource) }}</el-tag></template></el-table-column><el-table-column label="文件名" prop="fileName" min-width="135" show-overflow-tooltip /><el-table-column label="审核" width="80"><template slot-scope="scope"><el-tag size="mini" :type="reviewType(scope.row.reviewStatus)">{{ reviewText(scope.row.reviewStatus) }}</el-tag></template></el-table-column><el-table-column label="说明" prop="reviewRemark" min-width="105" show-overflow-tooltip /><el-table-column label="操作" width="195"><template slot-scope="scope"><el-button type="text" size="mini" @click="previewObject(scope.row.objectKey)">查看</el-button><el-button type="text" size="mini" icon="el-icon-download" @click="downloadObject(scope.row.objectKey)">下载</el-button><el-button v-if="scope.row.reviewStatus === 'PENDING'" type="text" size="mini" @click="reviewDisplayedMaterial(scope.row, 'APPROVED')">通过</el-button><el-button v-if="scope.row.reviewStatus === 'PENDING'" type="text" size="mini" @click="reviewDisplayedMaterial(scope.row, 'REJECTED')">驳回</el-button></template></el-table-column></el-table>
          </section>
          <el-divider />
          <section class="material-section delivery-evidence">
            <h3>交车资料</h3>
            <template v-if="detail.deliveryRecord">
              <delivery-revision-summary :record="detail.deliveryRecord" />
              <delivery-material-table :materials="detail.deliveryRecord.materials || []" @preview="previewDeliveryMaterial" @download="downloadDeliveryMaterial" />
              <el-collapse v-if="deliveryHistory.length" class="delivery-history">
                <el-collapse-item v-for="record in deliveryHistory" :key="record.id || record.revisionNo" :name="record.revisionNo">
                  <template slot="title"><span class="history-title">第 {{ record.revisionNo }} 轮 · {{ deliveryStatusText(record.status) }}</span></template>
                  <delivery-revision-summary :record="record" compact />
                  <delivery-material-table :materials="record.materials || []" @preview="previewDeliveryMaterial" @download="downloadDeliveryMaterial" />
                </el-collapse-item>
              </el-collapse>
            </template>
            <el-empty v-else :image-size="72" description="暂无交车资料记录" />
          </section>
        </el-tab-pane>
        <el-tab-pane label="临牌与交付" name="tempPlate">
          <el-alert :type="tempPlateStep.type" :closable="false" show-icon class="workflow-guidance">
            <template slot="title">
              <span>{{ tempPlateStep.message }}</span>
              <el-button v-if="tempPlateStep.targetTab" type="text" size="mini" @click="activeTab = tempPlateStep.targetTab">{{ tempPlateStep.actionText }}</el-button>
              <el-button v-if="tempPlateStep.targetRoute === 'order'" type="text" size="mini" @click="goToOrderDelivery">{{ tempPlateStep.actionText }}</el-button>
              <el-button v-if="tempPlateStep.targetRoute === 'orderFees'" type="text" size="mini" @click="goToOrderFees">{{ tempPlateStep.actionText }}</el-button>
              <el-button v-if="tempPlateStep.targetRoute === 'finance'" type="text" size="mini" @click="goToDepartmentFlow('dist-finance-case', '金融办理')">{{ tempPlateStep.actionText }}</el-button>
              <el-button v-if="tempPlateStep.targetRoute === 'insurance'" type="text" size="mini" @click="goToDepartmentFlow('dist-insurance', '保险办理')">{{ tempPlateStep.actionText }}</el-button>
              <el-button v-if="tempPlateStep.targetRoute === 'vehicleArchive'" type="text" size="mini" @click="goToDepartmentFlow('vehicleArchive', '车辆档案')">{{ tempPlateStep.routeActionText }}</el-button>
            </template>
          </el-alert>
          <el-descriptions :column="2" border size="small" class="temp-plate-status">
            <el-descriptions-item label="临牌审核">
              <el-tag size="mini" :type="reviewType(detail.tempPlateReviewStatus)">{{ tempPlateReviewText(detail.tempPlateReviewStatus) }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="正式交付">
              <el-tag size="mini" :type="detail.deliveredTime ? 'success' : 'info'">{{ detail.deliveredTime ? '已交付' : '待交付' }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="临牌办理方式">{{ tempPlateModeText(detail.tempPlateMode) }}</el-descriptions-item>
            <el-descriptions-item label="交付时间">{{ detail.deliveredTime || '-' }}</el-descriptions-item>
            <el-descriptions-item v-if="detail.forcedDeliveryReason" label="强制放行原因" :span="2">{{ detail.forcedDeliveryReason }}</el-descriptions-item>
          </el-descriptions>
          <el-form ref="tempPlateFormRef" :model="tempPlateForm" :rules="tempPlateRules" label-width="110px" size="small" class="temp-plate-form">
            <el-form-item label="办理方式" prop="tempPlateMode">
              <span>{{ handlingModeText(detail.ownerHandlingMode) }}</span>
            </el-form-item>
            <el-form-item label="临牌号码"><el-input v-model="tempPlateForm.tempPlateNo" :disabled="!canSaveTempPlate" placeholder="可选填" maxlength="32" /></el-form-item>
            <el-form-item label="临牌凭证" prop="objectKey">
              <el-upload action="" :show-file-list="false" :disabled="!canSaveTempPlate || tempPlateUploading" :http-request="uploadTempPlate">
                <el-button icon="el-icon-upload" :loading="tempPlateUploading" :disabled="!canSaveTempPlate">{{ tempPlateForm.objectKey ? '重新上传' : '上传临牌凭证' }}</el-button>
              </el-upload>
              <span v-if="tempPlateForm.objectKey" class="file-key">{{ tempPlateForm.fileName || '已上传' }} <el-button type="text" size="mini" @click="previewObject(tempPlateForm.objectKey)">查看</el-button></span>
            </el-form-item>
            <div class="workflow-actions">
              <el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="tempPlateSaving" :disabled="!canSaveTempPlate" @click="submitTempPlate">提交临牌审核</el-button>
              <el-button v-if="canReviewTempPlate" v-hasPermi="['dist:car-order-license:edit']" type="success" icon="el-icon-check" :loading="tempPlateReviewing" @click="reviewTempPlate('APPROVED')">审核放行</el-button>
              <el-button v-if="canReviewTempPlate" v-hasPermi="['dist:car-order-license:edit']" type="danger" plain icon="el-icon-close" :disabled="tempPlateReviewing" @click="reviewTempPlate('REJECTED')">驳回</el-button>
              <el-button v-if="canForceDelivery" v-hasPermi="['dist:car-order-license:edit']" type="warning" plain :loading="forceDeliverySaving" @click="forceDelivery">强制交车放行</el-button>
            </div>
          </el-form>
        </el-tab-pane>
        <el-tab-pane v-if="false" label="受理与凭证（历史）" name="progress">
          <el-alert :type="acceptanceStep.type" :closable="false" show-icon class="workflow-guidance">
            <template slot="title">
              <span>{{ acceptanceStep.message }}</span>
              <el-button v-if="acceptanceStep.targetTab" type="text" size="mini" @click="activeTab = acceptanceStep.targetTab">{{ acceptanceStep.actionText }}</el-button>
              <el-button v-if="acceptanceStep.targetRoute === 'order'" type="text" size="mini" @click="goToOrderDelivery">{{ acceptanceStep.actionText }}</el-button>
              <el-button v-if="acceptanceStep.targetRoute === 'orderFees'" type="text" size="mini" @click="goToOrderFees">{{ acceptanceStep.actionText }}</el-button>
              <el-button v-if="acceptanceStep.targetRoute === 'finance'" type="text" size="mini" @click="goToDepartmentFlow('dist-finance-case', '金融办理')">{{ acceptanceStep.actionText }}</el-button>
              <el-button v-if="acceptanceStep.targetRoute === 'insurance'" type="text" size="mini" @click="goToDepartmentFlow('dist-insurance', '保险办理')">{{ acceptanceStep.actionText }}</el-button>
              <el-button v-if="acceptanceStep.targetRoute === 'vehicleArchive'" type="text" size="mini" @click="goToDepartmentFlow('vehicleArchive', '车辆档案')">{{ acceptanceStep.routeActionText }}</el-button>
            </template>
          </el-alert>
          <el-form ref="progressFormRef" :model="progressForm" :rules="progressRules" label-width="110px" size="small">
            <el-form-item label="车管所受理号" prop="acceptanceNo">
              <el-input v-model="progressForm.acceptanceNo" :disabled="!canRegisterAcceptance" placeholder="请输入车管所受理号" maxlength="64" />
            </el-form-item>
            <el-form-item label="受理凭证" prop="acceptanceVoucherObjectKey">
              <el-upload action="" :show-file-list="false" :disabled="!canRegisterAcceptance" :http-request="uploadVoucher">
                <el-button size="small" icon="el-icon-upload" :disabled="!canRegisterAcceptance">上传受理凭证</el-button>
              </el-upload>
              <span v-if="progressForm.acceptanceVoucherObjectKey" class="file-key">已上传 <el-button type="text" size="mini" @click="previewObject(progressForm.acceptanceVoucherObjectKey)">查看</el-button></span>
            </el-form-item>
            <el-form-item label="预计办结" prop="expectedFinishTime">
              <el-date-picker v-model="progressForm.expectedFinishTime" :disabled="!canRegisterAcceptance" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择预计办结时间" style="width:100%" />
            </el-form-item>
            <el-form-item label="节点说明" prop="remark">
              <el-input v-model="progressForm.remark" :disabled="!canRegisterAcceptance" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="可填写节点处理说明" />
            </el-form-item>
            <el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" size="small" :loading="progressSaving" :disabled="!canRegisterAcceptance" @click="submitProgress">登记受理并进入办理中</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="正式双证归档" name="archive">
          <el-alert title="客户确认交车后，在 App 上传行驶证和机动车登记证书（绿本）；两份资料齐全并审核通过后才能完成归档，正式车牌号为可选资料。" type="info" :closable="false" show-icon class="selection-guidance" />
          <el-alert v-if="false && detail.ownerHandlingMode === 'SELF'" :type="ownerSelectionAlertType(detail.ownerSelectionReviewStatus)" :closable="false" class="owner-selection-alert"><template slot="title"><span>历史车主选号资料</span></template></el-alert>
          <el-alert v-if="false && selectionGuidance" :type="selectionGuidance.type" :closable="false" show-icon class="selection-guidance">
            <template slot="title">
              <span>{{ selectionGuidance.message }}</span>
              <el-button v-if="selectionGuidance.targetTab" type="text" size="mini" @click="activeTab = selectionGuidance.targetTab">{{ selectionGuidance.actionText }}</el-button>
              <el-button v-if="selectionGuidance.targetRoute === 'order'" type="text" size="mini" @click="goToOrderDelivery">{{ selectionGuidance.actionText }}</el-button>
              <el-button v-if="selectionGuidance.targetRoute === 'orderFees'" type="text" size="mini" @click="goToOrderFees">{{ selectionGuidance.actionText }}</el-button>
              <el-button v-if="selectionGuidance.targetRoute === 'finance'" type="text" size="mini" @click="goToDepartmentFlow('dist-finance-case', '金融办理')">{{ selectionGuidance.actionText }}</el-button>
              <el-button v-if="selectionGuidance.targetRoute === 'insurance'" type="text" size="mini" @click="goToDepartmentFlow('dist-insurance', '保险办理')">{{ selectionGuidance.actionText }}</el-button>
            </template>
          </el-alert>
          <el-form v-if="false" ref="selectionFormRef" :model="selectionForm" :rules="selectionRules" label-width="110px" size="small">
            <el-form-item label="最终车牌" prop="plateNo">
              <el-input v-model="selectionForm.plateNo" :disabled="!canRegisterSelection" placeholder="如：京A12345" maxlength="8" />
            </el-form-item>
            <el-form-item label="实际选号方式" prop="selectionMode">
              <el-input v-model="selectionForm.selectionMode" :disabled="!canRegisterSelection" placeholder="如：车管所随机选号" maxlength="32" />
            </el-form-item>
            <el-form-item label="选号时间" prop="selectionTime">
              <el-date-picker v-model="selectionForm.selectionTime" :disabled="!canRegisterSelection" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="请选择选号时间" style="width:100%" />
            </el-form-item>
            <el-button type="primary" size="small" :disabled="!canRegisterSelection" @click="submitSelection">登记最终车牌</el-button>
          </el-form>
          <el-divider />
          <el-form ref="archiveFormRef" :model="archiveForm" :rules="archiveRules" label-width="140px" size="small" class="archive-form">
            <el-form-item label="行驶证编号" prop="drivingLicenseNo">
              <el-input v-model="archiveForm.drivingLicenseNo" disabled placeholder="待客户在 App 提交" maxlength="32" />
            </el-form-item>
            <el-form-item label="行驶证文件" prop="drivingLicenseObjectKey">
              <div class="formal-document-review-row">
                <el-tag size="mini" :type="formalDocumentStatusType('DRIVING_LICENSE')">{{ formalDocumentStatusText('DRIVING_LICENSE') }}</el-tag>
                <span v-if="formalDocumentRemark('DRIVING_LICENSE')" class="formal-document-review-row__remark">{{ formalDocumentRemark('DRIVING_LICENSE') }}</span>
                <el-button v-if="archiveForm.drivingLicenseObjectKey" type="text" size="mini" @click="previewObject(archiveForm.drivingLicenseObjectKey)">查看</el-button>
                <el-button v-if="formalDocumentCanReview('DRIVING_LICENSE')" type="text" size="mini" @click="reviewFormalDocument('DRIVING_LICENSE', 'APPROVED')">通过</el-button>
                <el-button v-if="formalDocumentCanReview('DRIVING_LICENSE')" type="text" size="mini" class="danger-text" @click="reviewFormalDocument('DRIVING_LICENSE', 'REJECTED')">驳回</el-button>
              </div>
            </el-form-item>
            <el-form-item label="机动车登记证书（绿本）" prop="registrationArchiveObjectKey">
              <div class="formal-document-review-row">
                <el-tag size="mini" :type="formalDocumentStatusType('REGISTRATION_CERTIFICATE')">{{ formalDocumentStatusText('REGISTRATION_CERTIFICATE') }}</el-tag>
                <span v-if="formalDocumentRemark('REGISTRATION_CERTIFICATE')" class="formal-document-review-row__remark">{{ formalDocumentRemark('REGISTRATION_CERTIFICATE') }}</span>
                <el-button v-if="archiveForm.registrationArchiveObjectKey" type="text" size="mini" @click="previewObject(archiveForm.registrationArchiveObjectKey)">查看</el-button>
                <el-button v-if="formalDocumentCanReview('REGISTRATION_CERTIFICATE')" type="text" size="mini" @click="reviewFormalDocument('REGISTRATION_CERTIFICATE', 'APPROVED')">通过</el-button>
                <el-button v-if="formalDocumentCanReview('REGISTRATION_CERTIFICATE')" type="text" size="mini" class="danger-text" @click="reviewFormalDocument('REGISTRATION_CERTIFICATE', 'REJECTED')">驳回</el-button>
              </div>
            </el-form-item>
            <el-form-item label="正式车牌号（选填）"><el-input v-model="archiveForm.formalPlateNo" maxlength="16" placeholder="可留空" /></el-form-item>
            <el-button type="primary" size="small" :disabled="!canArchiveFormalDocuments" @click="submitArchive">审核通过并归档双证</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane v-if="isLoanOrder" label="抵押办理" name="mortgage">
          <el-alert :title="mortgageGuidance" :type="mortgageGuidanceType" :closable="false" show-icon class="workflow-guidance" />
          <el-descriptions :column="2" border size="small" class="mortgage-summary">
            <el-descriptions-item label="抵押状态"><el-tag size="mini" :type="mortgageStatusType(detail.mortgageStatus)">{{ mortgageStatusText(detail.mortgageStatus) }}</el-tag></el-descriptions-item>
            <el-descriptions-item label="完成时间">{{ detail.mortgageCompletedTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="抵押凭证"><span>{{ (detail.mortgageCertificateObjectKey || mortgageForm.mortgageCertificateObjectKey) ? '已上传' : '未上传' }}</span><el-button v-if="detail.mortgageCertificateObjectKey" type="text" size="mini" @click="previewObject(detail.mortgageCertificateObjectKey)">查看</el-button><el-button v-if="detail.mortgageCertificateObjectKey" type="text" size="mini" icon="el-icon-download" @click="downloadObject(detail.mortgageCertificateObjectKey)">下载</el-button></el-descriptions-item>
            <el-descriptions-item label="绿本提交银行">{{ detail.greenBookSubmittedToBank ? '已确认' : '未确认' }}</el-descriptions-item>
          </el-descriptions>
          <div v-if="detail.licenseStatus === 'MORTGAGE_PENDING'" class="mortgage-actions">
            <el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="mortgageSaving" @click="startMortgage">开始办理抵押</el-button>
          </div>
          <el-form v-else-if="detail.licenseStatus === 'MORTGAGE_PROCESSING'" :model="mortgageForm" label-width="120px" size="small" class="mortgage-form">
            <el-form-item label="抵押凭证" required>
              <el-upload action="" :show-file-list="false" :disabled="mortgageUploading || mortgageSaving" :http-request="uploadMortgageCertificate"><el-button icon="el-icon-upload" :loading="mortgageUploading">{{ mortgageForm.mortgageCertificateObjectKey ? '重新上传抵押凭证' : '上传抵押凭证' }}</el-button></el-upload>
              <span v-if="mortgageForm.mortgageCertificateObjectKey" class="uploaded-file"><span class="uploaded-file__name">{{ mortgageForm.fileName || '抵押凭证已上传' }}</span><el-button type="text" size="mini" @click="previewMortgageDraft">查看</el-button><el-button type="text" size="mini" icon="el-icon-download" @click="downloadMortgageDraft">下载</el-button></span>
            </el-form-item>
            <el-form-item label="绿本交银行" required><el-checkbox v-model="mortgageForm.greenBookSubmittedToBank">确认绿本已提交银行</el-checkbox></el-form-item>
            <el-form-item label="办理备注"><el-input v-model="mortgageForm.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="可填写抵押办理情况" /></el-form-item>
            <div class="mortgage-actions"><el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="mortgageSaving" :disabled="!canCompleteMortgage" @click="completeMortgage">确认抵押完成</el-button></div>
          </el-form>
          <div v-else-if="detail.licenseStatus === 'MORTGAGE_COMPLETED'" class="mortgage-actions"><el-button v-hasPermi="['dist:car-order-license:edit']" type="primary" :loading="completeSaving" @click="handleComplete(detail)">完成牌证办理</el-button></div>
        </el-tab-pane>
        <el-tab-pane label="过程追溯" name="trace"><el-timeline><el-timeline-item v-for="item in detail.events || []" :key="item.id" :timestamp="parseTime(item.createTime)" placement="top"><p>{{ item.eventContent }}</p><small>{{ item.operatorName || '-' }}</small></el-timeline-item></el-timeline></el-tab-pane>
      </el-tabs>
    </div></el-drawer>
  </div>
</template>
<script>
import { addCarOrderLicenseMaterial, archiveCarOrderLicense, completeCarOrderLicense, downloadCarOrderDeliveryMaterial, downloadCarOrderLicenseFile, forceCarOrderLicenseDelivery, getCarOrderLicense, getCarOrderLicenseStatistics, getLicenseServiceFeeConfig, listCarOrderLicense, previewCarOrderDeliveryMaterial, previewCarOrderLicenseFile, reviewCarOrderLicenseFormalDocument, reviewCarOrderLicenseMaterial, reviewCarOrderLicenseTempPlate, reviewOwnerLicenseSelection, saveCarOrderLicenseSelection, saveCarOrderLicenseTempPlate, updateCarOrderLicenseActualFees, updateCarOrderLicenseMortgage, updateCarOrderLicenseProgress, updateLicenseServiceFeeConfig, uploadCarOrderLicenseFile } from '@/api/dist/carOrderLicense'
import { requiredString, requiredUpload, plateNoRule, lengthRule } from '@/utils/dist-form-rules'
import { acceptanceGuidance, canRegisterAcceptance, tempPlateGuidance } from './licenseFlow'
import DeliveryMaterialTable from './DeliveryMaterialTable.vue'
import DeliveryRevisionSummary from './DeliveryRevisionSummary.vue'
  export default { name: 'CarOrderLicense', components: { DeliveryMaterialTable, DeliveryRevisionSummary }, data() { return { loading: false, licenseFeeConfigLoading: false, licenseFeeSaving: false, actualFeeSaving: false, tempPlateUploading: false, tempPlateSaving: false, tempPlateReviewing: false, forceDeliverySaving: false, progressSaving: false, mortgageUploading: false, mortgageSaving: false, completeSaving: false, detailPollTimer: null, routeActionHandled: '', licenseServiceFeeYuan: null, licenseServiceFeeConfigured: false, detailOpen: false, activeTab: 'materials', total: 0, rows: [], detail: {}, statistics: {}, queryParams: { pageNum: 1, pageSize: 10, licenseStatus: this.$route.query.licenseStatus || undefined, orderNo: this.$route.query.orderNo || undefined, keyword: undefined }, statusOptions: [{ label: '待资料', value: 'PENDING_MATERIAL' }, { label: '资料审核', value: 'MATERIAL_REVIEW' }, { label: '待补件', value: 'MATERIAL_REJECTED' }, { label: '待补临牌', value: 'TEMP_PLATE_PENDING' }, { label: '临牌审核', value: 'TEMP_PLATE_REVIEW' }, { label: '临牌已放行', value: 'TEMP_PLATE_COMPLETED' }, { label: '待确认交付', value: 'READY_FOR_DELIVERY' }, { label: '办理中', value: 'PROCESSING' }, { label: '已选号', value: 'SELECTED' }, { label: '已归档', value: 'ARCHIVED' }, { label: '待抵押', value: 'MORTGAGE_PENDING' }, { label: '抵押办理中', value: 'MORTGAGE_PROCESSING' }, { label: '抵押已完成', value: 'MORTGAGE_COMPLETED' }, { label: '已完成', value: 'COMPLETED' }], summaryCards: [{ key: 'totalCount', label: '全部工单', className: 'blue' }, { key: 'pendingMaterialCount', label: '待补资料', className: 'orange' }, { key: 'processingCount', label: '办理中', className: 'cyan' }, { key: 'completedCount', label: '已完成', className: 'green' }, { key: 'overdueCount', label: '已超期', className: 'red' }], materialForm: { materialType: '' }, tempPlateForm: { licenseId: null, tempPlateMode: '', objectKey: '', fileName: '' }, actualFeeForm: { licenseId: null, purchaseTaxYuan: null, licenseFeeYuan: null }, progressForm: {}, selectionForm: {}, archiveForm: {}, mortgageForm: { licenseId: null, mortgageStatus: '', mortgageCertificateObjectKey: '', greenBookSubmittedToBank: false, remark: '', fileName: '', previewUrl: '' },
        tempPlateRules: { objectKey: requiredUpload('临牌凭证') },
        // 受理与凭证表单校验：
        // - acceptanceNo：必填，最大 64 字符（车管所受理号是关键业务字段）
        // - acceptanceVoucherObjectKey：必填（受理凭证必须上传）
        // - expectedFinishTime：必填，且必须晚于当前时间（预计办结应在未来）
        // - remark：非必填，最大 500 字
        progressRules: {
          acceptanceNo: requiredString('车管所受理号', 64),
          acceptanceVoucherObjectKey: requiredUpload('受理凭证'),
          expectedFinishTime: [
            { required: true, message: '请选择预计办结时间', trigger: 'change' },
            {
              validator: (rule, value, callback) => {
                if (!value) return callback()
                if (new Date(value).getTime() <= Date.now()) {
                  return callback(new Error('预计办结时间必须晚于当前时间'))
                }
                callback()
              },
              trigger: 'change'
            }
          ],
          remark: lengthRule('节点说明', 500)
        },
        // 选号表单校验：
        // - plateNo：车牌正则（支持新能源 6 位与普通 5 位）
        // - selectionMode：选号方式必填 + 长度 32（自编/随机等关键业务属性，必须明确记录）
        // - selectionTime：选号时间必选（车管所选号的时间戳，归档追溯依赖）
        selectionRules: {
          plateNo: plateNoRule(),
          selectionMode: [...requiredString('选号方式', 32)],
          selectionTime: [{ required: true, message: '请选择选号时间', trigger: 'change' }]
        },
        // 归档表单校验：行驶证编号/行驶证文件/备案资料均必填
        archiveRules: {
          drivingLicenseNo: requiredString('行驶证编号', 32),
          drivingLicenseObjectKey: requiredUpload('行驶证文件'),
          registrationArchiveObjectKey: requiredUpload('机动车登记证书（绿本）')
        }
      } }, computed: {
  canSaveTempPlate() {
    return this.detail.ownerHandlingMode === 'DEALER'
      && this.detail.materialStatus === 'APPROVED'
      && ['MATERIAL_REVIEW', 'TEMP_PLATE_PENDING', 'TEMP_PLATE_REVIEW'].includes(this.detail.licenseStatus)
  },
  canReviewTempPlate() {
    return this.detail.licenseStatus === 'TEMP_PLATE_REVIEW'
      && this.detail.tempPlateReviewStatus === 'PENDING'
      && Boolean(this.detail.tempPlateObjectKey)
  },
  canForceDelivery() {
    return ['TEMP_PLATE_PENDING', 'TEMP_PLATE_REVIEW'].includes(this.detail.licenseStatus)
      && this.detail.tempPlateReviewStatus !== 'APPROVED'
  },
  canRegisterAcceptance() {
    return canRegisterAcceptance(this.detail)
  },
  tempPlateStep() {
    return tempPlateGuidance(this.detail)
  },
  acceptanceStep() {
    return acceptanceGuidance(this.detail)
  },
  canRegisterSelection() {
    if (this.detail.licenseStatus !== 'PROCESSING') return false
    if (this.detail.ownerHandlingMode === 'DEALER') return true
    return this.detail.ownerHandlingMode === 'SELF' && this.detail.ownerSelectionReviewStatus === 'APPROVED'
  },
  isLoanOrder() {
    return String(this.detail.paymentType || '').toLowerCase() === 'loan'
  },
  deliveryHistory() {
    return (this.detail.deliveryRecord && this.detail.deliveryRecord.history) || []
  },
  canCompleteMortgage() {
    return Boolean(this.mortgageForm.mortgageCertificateObjectKey && this.mortgageForm.greenBookSubmittedToBank)
  },
  canArchiveFormalDocuments() {
    return this.detail.licenseStatus === 'FORMAL_DOC_REVIEW'
      && Boolean(this.archiveForm.drivingLicenseObjectKey)
      && Boolean(this.archiveForm.registrationArchiveObjectKey)
      && this.archiveForm.drivingLicenseReviewStatus === 'APPROVED'
      && this.archiveForm.registrationCertificateReviewStatus === 'APPROVED'
  },
  mortgageGuidance() {
    const status = this.detail.licenseStatus
    if (status === 'MORTGAGE_PENDING') return '正式双证已归档，可以开始办理车辆抵押。'
    if (status === 'MORTGAGE_PROCESSING') return '请上传抵押凭证并确认绿本已提交银行，再确认抵押完成。'
    if (status === 'MORTGAGE_COMPLETED') return '抵押已完成，请核对凭证后完成牌证工单。'
    if (status === 'COMPLETED') return '牌证及抵押办理已完成，当前内容仅供查阅。'
    return '完成行驶证和机动车登记证书归档后才能办理抵押。'
  },
  mortgageGuidanceType() {
    if (['MORTGAGE_COMPLETED', 'COMPLETED'].includes(this.detail.licenseStatus)) return 'success'
    if (['MORTGAGE_PENDING', 'MORTGAGE_PROCESSING'].includes(this.detail.licenseStatus)) return 'warning'
    return 'info'
  },
  selectionGuidance() {
    const status = this.detail.licenseStatus
    const mode = this.detail.ownerHandlingMode
    if (['SELECTED', 'ARCHIVED', 'MORTGAGE_PENDING', 'MORTGAGE_PROCESSING', 'MORTGAGE_COMPLETED', 'COMPLETED'].includes(status)) return { type: 'success', message: `最终车牌已登记：${this.detail.plateNo || '-'}` }
    if (!['DEALER', 'SELF'].includes(mode)) return { type: 'warning', message: '等待车主在 App 确认门店代办或自行选号，确认后才能登记最终车牌。' }
    if (['PENDING_MATERIAL', 'MATERIAL_REJECTED'].includes(status)) return { type: 'warning', message: `${this.handlingModeText(mode)}已确认。请先补齐并审核通过必需的上牌资料。`, targetTab: 'materials', actionText: '去资料审核' }
    if (status === 'MATERIAL_REVIEW') {
      if (this.detail.materialStatus !== 'APPROVED') return { type: 'warning', message: `${this.handlingModeText(mode)}已确认。全部上牌资料审核通过后才能登记车管所受理。`, targetTab: 'materials', actionText: '去资料审核' }
      return { type: 'warning', message: '资料已审核通过，请先完成临牌办理和正式交付。', targetTab: 'tempPlate', actionText: '去办理临牌' }
    }
    if (['TEMP_PLATE_PENDING', 'TEMP_PLATE_REVIEW', 'TEMP_PLATE_COMPLETED', 'READY_FOR_DELIVERY'].includes(status)) {
      // acceptanceStep 在等待车主确认时会有意省略操作入口，不能再用默认值补出误导性的“查看前置条件”。
      return { type: this.acceptanceStep.type, message: this.acceptanceStep.message, targetTab: this.acceptanceStep.targetTab, targetRoute: this.acceptanceStep.targetRoute, actionText: this.acceptanceStep.actionText, routeActionText: this.acceptanceStep.routeActionText }
    }
    if (status === 'PROCESSING' && mode === 'SELF' && this.detail.ownerSelectionReviewStatus !== 'APPROVED') return { type: 'warning', message: this.detail.ownerSelectionReviewStatus === 'PENDING' ? '客户选号结果待核验，核验通过后才能登记最终车牌。' : '等待客户提交有效选号结果并由牌证部核验通过。' }
    if (status === 'PROCESSING' && mode === 'DEALER') return { type: 'success', message: '门店代办资料和受理均已完成，可以登记最终车牌。' }
    return { type: 'info', message: '当前状态不能登记最终车牌，请刷新详情后查看最新进度。' }
  }
}, watch: {
  $route() {
    this.syncOrderNoFromRoute()
  }
}, created() { this.statusOptions = this.statusOptions.filter(item => !['PROCESSING', 'SELECTED', 'ARCHIVED'].includes(item.value)).concat([{ label: '待客户上传双证', value: 'FORMAL_DOC_PENDING' }, { label: '双证待审核', value: 'FORMAL_DOC_REVIEW' }, { label: '双证已驳回', value: 'FORMAL_DOC_REJECTED' }, { label: '双证已归档', value: 'FORMAL_DOC_COMPLETED' }]); this.getList(); this.getStatistics(); this.getLicenseFeeConfig() }, activated() { this.routeActionHandled = ''; this.syncOrderNoFromRoute() }, beforeDestroy() { this.stopDeliveryPolling() }, methods: {
  isFreeCarOrder(order) { return Boolean(order && (order.paymentType === 'free_car' || order.paymentType === 'FREE_CAR')) },
  handlingModeText(mode) { return ({ SELF: '车主自行办理临牌', DEALER: '门店代办临牌' })[mode] || '待车主确认' },
  tempPlateModeText(mode) { return ({ SELF: '车主自办', DEALER: '门店协助' })[mode] || '待登记' },
  tempPlateReviewText(status) { return ({ PENDING: '待审核', APPROVED: '已放行', REJECTED: '已驳回' })[status] || '待提交' },
  materialTypeText(type) { return ({ IDENTITY_PROOF: '身份证明', VEHICLE_CERTIFICATE: '车辆合格证', PURCHASE_INVOICE: '购车发票', ENVIRONMENTAL_LIST: '环保清单', COMPULSORY_INSURANCE: '交强险凭证', COMMERCIAL_INSURANCE: '商业险凭证', PERSONAL_ACCIDENT_INSURANCE: '人身意外险凭证', IMPORT_CUSTOMS_DECLARATION: '进口报关单', OWNER_SELECTION_VOUCHER: '自主选号凭证' })[type] || type || '-' },
  materialSourceText(source) { return ({ CUSTOMER: '客户上传', STAFF: '后台上传' })[source] || '-' },
  ownerSelectionReviewText(status) { return ({ PENDING: '待核验', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '待车主提交' },
  ownerSelectionTagType(status) { return ({ APPROVED: 'success', REJECTED: 'danger' })[status] || 'warning' },
  ownerSelectionAlertType(status) { return ({ APPROVED: 'success', REJECTED: 'error' })[status] || 'warning' },
  reviewOwnerSelection(status) { const run = remark => reviewOwnerLicenseSelection({ licenseId: this.detail.id, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess(status === 'APPROVED' ? '选号结果已核验通过' : '选号结果已驳回'); this.refreshDetail() }); if (status === 'REJECTED') { this.$prompt('请输入驳回原因', '驳回选号结果', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空' }).then(({ value }) => run(value)).catch(() => {}) } else { this.$modal.confirm('确认车主提交的车牌号和选号凭证真实有效？').then(() => run('')).catch(() => {}) } },
  getList() {
    this.loading = true
    listCarOrderLicense(this.queryParams).then(res => {
      const page = res.data || {}
      this.rows = page.records || []
      this.total = page.total || 0
      this.handleRouteActionAfterList()
    }).finally(() => { this.loading = false })
  },
  getStatistics() { getCarOrderLicenseStatistics().then(res => { this.statistics = res.data || {} }) },
  routeActionKey() {
    return `${this.$route.query.orderNo || ''}|${this.$route.query.action || ''}|${this.$route.query.licenseId || ''}`
  },
  syncOrderNoFromRoute() {
    const orderNo = this.$route.query.orderNo || undefined
    const actionKey = this.routeActionKey()
    if (this.queryParams.orderNo === orderNo && this.routeActionHandled === actionKey) return
    this.routeActionHandled = ''
    this.queryParams.orderNo = orderNo
    this.queryParams.pageNum = 1
    this.getList()
  },
  handleRouteActionAfterList() {
    const action = this.$route.query.action
    if (action !== 'fees' && action !== 'open') return
    const actionKey = this.routeActionKey()
    if (this.routeActionHandled === actionKey) return
    this.routeActionHandled = actionKey
    if (action === 'open') {
      const licenseId = Number(this.$route.query.licenseId)
      const row = Number.isInteger(licenseId) && licenseId > 0
        ? this.rows.find(item => Number(item.id) === licenseId) : null
      if (!row) {
        this.$modal.msgWarning('未找到对应的牌证工单，请确认订单号或当前账号的数据权限')
        return
      }
      this.activeTab = 'materials'
      this.openDetail(row)
      return
    }
    if (this.rows.length === 1) {
      this.activeTab = 'fees'
      this.openDetail(this.rows[0])
      return
    }
    this.$modal.msgWarning(this.rows.length === 0
      ? '未找到对应的牌证工单，请确认订单号或当前账号的数据权限'
      : '查询到多个牌证工单，请缩小筛选范围后再登记订单实额')
  },
  handleQuery() { this.queryParams.pageNum = 1; this.routeActionHandled = ''; this.getList() },
  resetQuery() { this.resetForm('queryForm'); this.routeActionHandled = ''; this.handleQuery() },
  openDetail(row) { getCarOrderLicense(row.id).then(res => { this.detail = res.data || {}; this.materialForm = { materialType: '' }; this.tempPlateForm = { licenseId: row.id, tempPlateMode: this.detail.tempPlateMode || 'DEALER', objectKey: this.detail.tempPlateObjectKey || '', fileName: this.detail.tempPlateObjectKey ? '已登记临牌凭证' : '' }; this.actualFeeForm = { licenseId: row.id, purchaseTaxYuan: this.feeYuan(this.detail.confirmedPurchaseTaxCents), licenseFeeYuan: this.feeYuan(this.detail.confirmedLicenseFeeCents) }; this.progressForm = { licenseId: row.id, licenseStatus: 'PROCESSING', acceptanceNo: this.detail.acceptanceNo, acceptanceVoucherObjectKey: this.detail.acceptanceVoucherObjectKey, expectedFinishTime: this.detail.expectedFinishTime, remark: '' }; this.selectionForm = { licenseId: row.id, plateNo: this.detail.plateNo || this.detail.ownerSubmittedPlateNo, selectionMode: this.detail.selectionMode || (this.detail.ownerHandlingMode === 'SELF' ? '交管平台自主选号' : '门店代办'), selectionTime: this.detail.selectionTime || this.detail.ownerSelectionSubmittedTime }; this.archiveForm = { licenseId: row.id, drivingLicenseNo: this.detail.drivingLicenseNo, formalPlateNo: this.detail.plateNo, drivingLicenseObjectKey: this.detail.drivingLicenseObjectKey, registrationArchiveObjectKey: this.detail.registrationArchiveObjectKey, drivingLicenseReviewStatus: this.detail.drivingLicenseReviewStatus, drivingLicenseReviewRemark: this.detail.drivingLicenseReviewRemark, registrationCertificateReviewStatus: this.detail.registrationCertificateReviewStatus, registrationCertificateReviewRemark: this.detail.registrationCertificateReviewRemark }; this.mortgageForm = { licenseId: row.id, mortgageStatus: this.detail.mortgageStatus || '', mortgageCertificateObjectKey: this.detail.mortgageCertificateObjectKey || '', greenBookSubmittedToBank: this.detail.greenBookSubmittedToBank === true, remark: '', fileName: this.detail.mortgageCertificateObjectKey ? '已登记抵押凭证' : '', previewUrl: '' }; this.detailOpen = true; this.startDeliveryPolling() }) }, refreshDetail() { const id = this.detail.id; this.getList(); this.getStatistics(); this.openDetail({ id }) },
  startDeliveryPolling() { this.stopDeliveryPolling(); if (this.detail.deliveryStatus !== 'PENDING_OWNER_CONFIRMATION' || !this.detail.id) return; const id = this.detail.id; this.detailPollTimer = window.setInterval(() => { getCarOrderLicense(id).then(res => { const latest = res.data || {}; if (latest.deliveredTime || latest.deliveryStatus !== 'PENDING_OWNER_CONFIRMATION') { this.stopDeliveryPolling(); this.openDetail({ id }); this.getList(); this.getStatistics() } }).catch(() => {}) }, 5000) },
  stopDeliveryPolling() { if (this.detailPollTimer) { window.clearInterval(this.detailPollTimer); this.detailPollTimer = null } },
  uploadMaterial(option) { if (!this.materialForm.materialType) { this.$modal.msgWarning('请先选择资料类型'); return } uploadCarOrderLicenseFile(this.detail.id, option.file, 'material').then(res => addCarOrderLicenseMaterial(this.detail.id, { materialType: this.materialForm.materialType, fileName: res.data.originalFilename, objectKey: res.data.objectKey })).then(() => { this.$modal.msgSuccess('资料已上传，等待审核'); this.refreshDetail() }).catch(() => {}) }, uploadVoucher(option) { this.uploadInto(option.file, 'voucher', key => { this.progressForm.acceptanceVoucherObjectKey = key }) }, uploadInto(file, category, callback) { uploadCarOrderLicenseFile(this.detail.id, file, category).then(res => { callback(res.data.objectKey); this.$modal.msgSuccess('文件已上传') }).catch(() => {}) },
  uploadMortgageCertificate(option) { if (this.mortgageUploading) return; this.mortgageUploading = true; uploadCarOrderLicenseFile(this.detail.id, option.file, 'mortgage').then(res => { this.mortgageForm.mortgageCertificateObjectKey = res.data.objectKey; this.mortgageForm.fileName = res.data.originalFilename; this.mortgageForm.previewUrl = res.data.accessUrl || ''; this.$modal.msgSuccess('抵押凭证已上传，请确认绿本提交状态') }).finally(() => { this.mortgageUploading = false }) },
  previewMortgageDraft() { if (this.mortgageForm.previewUrl) { this.openExternalUrl(this.mortgageForm.previewUrl); return } this.previewObject(this.mortgageForm.mortgageCertificateObjectKey) },
  downloadMortgageDraft() { if (this.mortgageForm.previewUrl) { this.triggerDownload(this.mortgageForm.previewUrl, this.mortgageForm.fileName); return } this.downloadObject(this.mortgageForm.mortgageCertificateObjectKey) },
  startMortgage() { if (this.mortgageSaving) return; this.$modal.confirm('确认开始办理车辆抵押？开始后请上传抵押凭证并确认绿本已提交银行。').then(() => { this.mortgageSaving = true; return updateCarOrderLicenseMortgage({ licenseId: this.detail.id, mortgageStatus: 'PROCESSING' }) }).then(() => { this.$modal.msgSuccess('已开始办理抵押'); this.refreshDetail() }).catch(() => {}).finally(() => { this.mortgageSaving = false }) },
  completeMortgage() { if (this.mortgageSaving) return; if (!this.canCompleteMortgage) { this.$modal.msgWarning('请上传抵押凭证并确认绿本已提交银行'); return } this.$modal.confirm('确认抵押手续已经完成，且绿本已提交银行？提交后抵押资料将变为只读。').then(() => { this.mortgageSaving = true; return updateCarOrderLicenseMortgage({ licenseId: this.detail.id, mortgageStatus: 'COMPLETED', mortgageCertificateObjectKey: this.mortgageForm.mortgageCertificateObjectKey, greenBookSubmittedToBank: true, remark: String(this.mortgageForm.remark || '').trim() }) }).then(() => { this.$modal.msgSuccess('抵押办理已完成'); this.refreshDetail() }).catch(() => {}).finally(() => { this.mortgageSaving = false }) },
  uploadTempPlate(option) { this.tempPlateUploading = true; uploadCarOrderLicenseFile(this.detail.id, option.file, 'temp-plate').then(res => { this.tempPlateForm.objectKey = res.data.objectKey; this.tempPlateForm.fileName = res.data.originalFilename; this.$modal.msgSuccess('临牌凭证已上传，请提交审核') }).finally(() => { this.tempPlateUploading = false }) },
  submitTempPlate() { this.$refs.tempPlateFormRef.validate(valid => { if (!valid || this.tempPlateSaving) return; this.tempPlateSaving = true; saveCarOrderLicenseTempPlate(this.tempPlateForm).then(() => { this.$modal.msgSuccess('临牌凭证已提交审核'); this.refreshDetail() }).finally(() => { this.tempPlateSaving = false }) }) },
  reviewTempPlate(status) { const run = remark => { this.tempPlateReviewing = true; return reviewCarOrderLicenseTempPlate({ licenseId: this.detail.id, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess(status === 'APPROVED' ? '临牌已审核放行' : '临牌凭证已驳回'); this.refreshDetail() }).finally(() => { this.tempPlateReviewing = false }) }; if (status === 'REJECTED') { this.$prompt('请输入驳回原因', '驳回临牌凭证', { inputPattern: /\S+/, inputErrorMessage: '驳回原因不能为空', inputValidator: value => !value || value.trim().length > 500 ? '驳回原因不能为空且不能超过500字' : true }).then(({ value }) => run(value.trim())).catch(() => {}) } else { this.$modal.confirm('确认临牌凭证真实有效并允许车辆进入交付流程？').then(() => run('')).catch(() => {}) } },
  forceDelivery() { this.$prompt('请输入无法正常完成临牌审核仍需放行的原因', '强制交车放行', { confirmButtonText: '确认强制放行', cancelButtonText: '取消', inputType: 'textarea', inputValidator: value => !value || !value.trim() || value.trim().length > 500 ? '放行原因不能为空且不能超过500字' : true }).then(({ value }) => { this.forceDeliverySaving = true; return forceCarOrderLicenseDelivery({ licenseId: this.detail.id, reason: value.trim() }) }).then(() => { this.$modal.msgSuccess('已记录强制放行，下一步请确认正式交付'); this.refreshDetail() }).catch(() => {}).finally(() => { this.forceDeliverySaving = false }) },
  goToOrderDelivery() { this.detailOpen = false; this.$router.push({ name: 'CarOrderAdmin', query: { id: this.detail.orderId, action: 'delivery' } }) },
  goToOrderFees() { this.detailOpen = false; this.$router.push({ name: 'CarOrderAdmin', query: { id: this.detail.orderId, action: 'fees' } }) },
  formalDocumentStatus(status, objectKey) { if (!objectKey) return 'PENDING_UPLOAD'; return status || 'PENDING' },
  formalDocumentStatusText(type) { const status = this.formalDocumentStatus(type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseReviewStatus : this.archiveForm.registrationCertificateReviewStatus, type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseObjectKey : this.archiveForm.registrationArchiveObjectKey); return ({ PENDING_UPLOAD: '待上传', PENDING: '待审核', APPROVED: '审核通过', REJECTED: '已驳回' })[status] || '待审核' },
  formalDocumentStatusType(type) { const status = this.formalDocumentStatus(type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseReviewStatus : this.archiveForm.registrationCertificateReviewStatus, type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseObjectKey : this.archiveForm.registrationArchiveObjectKey); return ({ PENDING_UPLOAD: 'info', PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger' })[status] || 'info' },
  formalDocumentRemark(type) { return type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseReviewRemark : this.archiveForm.registrationCertificateReviewRemark },
  // 逐项审核互不阻塞：一项驳回后总状态会变为 FORMAL_DOC_REJECTED，但另一项仍可继续审核。
  formalDocumentCanReview(type) { return ['FORMAL_DOC_REVIEW', 'FORMAL_DOC_REJECTED'].includes(this.detail.licenseStatus) && this.formalDocumentStatus(type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseReviewStatus : this.archiveForm.registrationCertificateReviewStatus, type === 'DRIVING_LICENSE' ? this.archiveForm.drivingLicenseObjectKey : this.archiveForm.registrationArchiveObjectKey) === 'PENDING' },
  reviewFormalDocument(type, status) { const documentName = type === 'DRIVING_LICENSE' ? '行驶证' : '机动车登记证书（绿本）'; const submit = remark => reviewCarOrderLicenseFormalDocument({ licenseId: this.detail.id, documentType: type, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess(documentName + (status === 'APPROVED' ? '已审核通过' : '已驳回')); this.refreshDetail() }); if (status === 'REJECTED') { this.$prompt('请输入' + documentName + '驳回原因', '驳回' + documentName, { inputType: 'textarea', inputValidator: value => !value || !value.trim() || value.trim().length > 500 ? '驳回原因不能为空且不能超过500字' : true }).then(({ value }) => submit(value.trim())).catch(() => {}) } else { this.$modal.confirm('确认' + documentName + '资料真实有效并审核通过？').then(() => submit('')).catch(() => {}) } },
  resolveBusinessMenuPath(menuPath) {
    const normalized = String(menuPath || '').replace(/^\/+|\/+$/g, '')
    const find = (routes, basePath = '/') => {
      for (const route of routes || []) {
        if (!route || !route.path || route.path === '*') continue
        const fullPath = route.path.startsWith('/')
          ? route.path.replace(/\/{2,}/g, '/')
          : `${basePath.replace(/\/+$/g, '')}/${route.path.replace(/^\/+/, '')}`.replace(/\/{2,}/g, '/')
        const candidate = fullPath.replace(/^\/+|\/+$/g, '')
        if (candidate === normalized || candidate.endsWith(`/${normalized}`)) return fullPath
        const child = find(route.children, fullPath)
        if (child) return child
      }
      return null
    }
    return find(this.$store.state.permission.routes)
  },
  goToDepartmentFlow(menuPath, label) {
    const path = this.resolveBusinessMenuPath(menuPath)
    if (!path) {
      this.$modal.msgWarning(`当前账号未加载${label}菜单，请联系对应部门处理`)
      return
    }
    this.detailOpen = false
    this.$router.push({ path, query: { orderNo: this.detail.orderNo } })
  },
  reviewDisplayedMaterial(row, status) { if (row.reviewTarget === 'OWNER_SELECTION') { this.reviewOwnerSelection(status); return } this.reviewMaterial(row, status) }, reviewMaterial(row, status) { const run = remark => reviewCarOrderLicenseMaterial({ materialId: row.id, reviewStatus: status, reviewRemark: remark }).then(() => { this.$modal.msgSuccess('审核结果已保存'); this.refreshDetail() }); if (status === 'REJECTED') { this.$prompt('请输入补件原因', '驳回资料', { inputPattern: /\S+/, inputErrorMessage: '补件原因不能为空' }).then(({ value }) => run(value)).catch(() => {}) } else { run('') } }, submitProgress() { this.$refs.progressFormRef.validate(valid => { if (!valid || this.progressSaving) return; this.progressSaving = true; updateCarOrderLicenseProgress(this.progressForm).then(() => { this.$modal.msgSuccess('已登记受理'); this.refreshDetail() }).finally(() => { this.progressSaving = false }) }) }, submitSelection() { this.$refs.selectionFormRef.validate(valid => { if (!valid) return; saveCarOrderLicenseSelection(this.selectionForm).then(() => { this.$modal.msgSuccess('选号已登记'); this.refreshDetail() }) }) }, submitArchive() { this.$refs.archiveFormRef.validate(valid => { if (!valid) return; archiveCarOrderLicense(this.archiveForm).then(() => { this.$modal.msgSuccess('资料已归档'); this.refreshDetail() }) }) }, handleComplete(row) { if (this.completeSaving) return; this.$modal.confirm('确认完成牌证及抵押办理并归档工单？').then(() => { this.completeSaving = true; return completeCarOrderLicense(row.id) }).then(() => { this.$modal.msgSuccess('牌证工单已完成'); this.getList(); this.getStatistics(); this.detailOpen = false }).catch(() => {}).finally(() => { this.completeSaving = false }) }, previewObject(objectKey) { const previewWindow = window.open('about:blank', '_blank'); if (!previewWindow) { this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试'); return } previewWindow.opener = null; previewCarOrderLicenseFile(this.detail.id, objectKey).then(blob => { const previewUrl = window.URL.createObjectURL(blob); previewWindow.location.replace(previewUrl); window.setTimeout(() => window.URL.revokeObjectURL(previewUrl), 60000) }).catch(() => previewWindow.close()) }, downloadObject(objectKey) { downloadCarOrderLicenseFile(this.detail.id, objectKey).then(res => { this.triggerDownload(res.data) }) },
  previewDeliveryMaterial(material) { const previewWindow = window.open('about:blank', '_blank'); if (!previewWindow) { this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试'); return } previewWindow.opener = null; previewCarOrderDeliveryMaterial(this.detail.id, material.id).then(res => { previewWindow.location.replace(res.data) }).catch(() => previewWindow.close()) },
  downloadDeliveryMaterial(material) { downloadCarOrderDeliveryMaterial(this.detail.id, material.id).then(res => { this.triggerDownload(res.data, material.fileName) }) },
  triggerDownload(url, fileName) { const link = document.createElement('a'); link.href = url; if (fileName) link.download = fileName; link.style.display = 'none'; document.body.appendChild(link); link.click(); document.body.removeChild(link) },
  openExternalUrl(url) { const previewWindow = window.open(url, '_blank'); if (previewWindow) previewWindow.opener = null; else this.$modal.msgWarning('浏览器已拦截预览窗口，请允许弹出窗口后重试') },
  getLicenseFeeConfig() { this.licenseFeeConfigLoading = true; getLicenseServiceFeeConfig().then(res => { const data = res.data || {}; this.licenseServiceFeeConfigured = data.configured === true; const cents = this.licenseServiceFeeConfigured ? Number(data.licenseServiceFeeCents) : NaN; this.licenseServiceFeeYuan = Number.isFinite(cents) ? Number((cents / 100).toFixed(2)) : null }).finally(() => { this.licenseFeeConfigLoading = false }) }, saveLicenseFeeConfig() { if (this.licenseFeeSaving) return; const yuan = Number(this.licenseServiceFeeYuan); if (this.licenseServiceFeeYuan === null || this.licenseServiceFeeYuan === '' || !Number.isFinite(yuan) || yuan < 0 || yuan > 10000000) { this.$modal.msgWarning('上牌服务费必须在0至1000万元之间；0元表示明确免收'); return } this.licenseFeeSaving = true; updateLicenseServiceFeeConfig({ licenseServiceFeeCents: Math.round(yuan * 100) }).then(() => { this.licenseServiceFeeConfigured = true; this.$modal.msgSuccess('上牌服务费已更新，新试算立即生效'); this.getLicenseFeeConfig() }).finally(() => { this.licenseFeeSaving = false }) },
  feeYuan(confirmed) { if (confirmed === null || confirmed === undefined) return ''; const cents = Number(confirmed); return Number.isFinite(cents) ? Number((cents / 100).toFixed(2)) : '' }, moneyYuan(cents) { const amount = Number(cents); return Number.isFinite(amount) ? `¥${(amount / 100).toFixed(2)}` : '待登记' }, feeStatusText(status) { return ({ quoted: '仅有下单报价', collecting: '部门实额收集中', backend_confirmation_required: '待后台复核', owner_confirmation_required: '待车主确认', confirmed: '车主已确认' })[status] || '待登记' }, submitActualFees() { if (this.actualFeeSaving || this.detail.finalPaymentPaidTime) return; const purchaseTaxMissing = this.actualFeeForm.purchaseTaxYuan === null || this.actualFeeForm.purchaseTaxYuan === undefined || this.actualFeeForm.purchaseTaxYuan === ''; const licenseFeeMissing = this.actualFeeForm.licenseFeeYuan === null || this.actualFeeForm.licenseFeeYuan === undefined || this.actualFeeForm.licenseFeeYuan === ''; const purchaseTaxYuan = Number(this.actualFeeForm.purchaseTaxYuan); const licenseFeeYuan = Number(this.actualFeeForm.licenseFeeYuan); if (purchaseTaxMissing || licenseFeeMissing || !Number.isFinite(purchaseTaxYuan) || !Number.isFinite(licenseFeeYuan) || purchaseTaxYuan < 0 || licenseFeeYuan < 0 || purchaseTaxYuan > 10000000 || licenseFeeYuan > 10000000) { this.$modal.msgWarning('请填写0至1000万元之间的购置税和上牌服务费实额'); return } this.actualFeeSaving = true; updateCarOrderLicenseActualFees({ licenseId: this.actualFeeForm.licenseId, purchaseTaxCents: Math.round(purchaseTaxYuan * 100), licenseFeeCents: Math.round(licenseFeeYuan * 100) }).then(() => { this.$modal.msgSuccess('订单实额已保存，请按流程提示继续办理'); this.refreshDetail() }).finally(() => { this.actualFeeSaving = false }) },
  deliveryStatusText(status) { return ({ DRAFT: '草稿', PENDING_OWNER_CONFIRMATION: '待客户确认', OWNER_REJECTED: '客户已退回', OWNER_CONFIRMED: '客户已确认' })[String(status || '').trim().toUpperCase()] || '状态同步中' }, mortgageStatusText(status) { return ({ PENDING: '待抵押', PROCESSING: '抵押办理中', COMPLETED: '抵押已完成' })[status] || '尚未进入抵押阶段' }, mortgageStatusType(status) { return ({ PENDING: 'warning', PROCESSING: 'warning', COMPLETED: 'success' })[status] || 'info' },
  statusText(status) {
    // 状态编码只用于流程判断和接口筛选；任何用户可见位置都必须经过中文映射，不能回显英文编码。
    return ({
      NOT_CREATED: '尚未创建',
      PENDING_MATERIAL: '待提交资料',
      MATERIAL_REVIEW: '资料审核中',
      MATERIAL_REJECTED: '资料待补充',
      TEMP_PLATE_PENDING: '待办理临牌',
      TEMP_PLATE_REVIEW: '临牌审核中',
      TEMP_PLATE_COMPLETED: '临牌已放行',
      READY_FOR_DELIVERY: '待确认交付',
      PROCESSING: '正式上牌办理中',
      SELECTED: '已选号',
      ARCHIVED: '已归档',
      FORMAL_DOC_PENDING: '待客户上传双证',
      FORMAL_DOC_REVIEW: '双证待审核',
      FORMAL_DOC_REJECTED: '双证已驳回',
      FORMAL_DOC_COMPLETED: '双证已归档',
      MORTGAGE_PENDING: '待办理抵押',
      MORTGAGE_PROCESSING: '抵押办理中',
      MORTGAGE_COMPLETED: '抵押已完成',
      COMPLETED: '已完成'
    })[String(status || '').trim().toUpperCase()] || '状态同步中'
  },
  materialText(status) { return ({ PENDING_MATERIAL: '待提交', MATERIAL_REVIEW: '审核中', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '状态同步中' }, reviewText(status) { return ({ PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' })[status] || '状态同步中' }, reviewType(status) { return ({ PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger' })[status] || 'info' }, statusType(status) { return ({ PENDING_MATERIAL: 'info', MATERIAL_REVIEW: 'warning', MATERIAL_REJECTED: 'danger', TEMP_PLATE_PENDING: 'warning', TEMP_PLATE_REVIEW: 'warning', TEMP_PLATE_COMPLETED: 'success', READY_FOR_DELIVERY: 'success', PROCESSING: '', SELECTED: 'success', ARCHIVED: 'success', FORMAL_DOC_PENDING: 'warning', FORMAL_DOC_REVIEW: 'warning', FORMAL_DOC_REJECTED: 'danger', FORMAL_DOC_COMPLETED: 'success', MORTGAGE_PENDING: 'warning', MORTGAGE_PROCESSING: 'warning', MORTGAGE_COMPLETED: 'success', COMPLETED: 'success' })[status] || 'info' }, contactText(name, phone) { return [name, phone].filter(Boolean).join(' / ') || '-' }
} }
</script>
<style scoped>
.summary-row { margin-bottom: 16px; }.summary-card { height: 78px; padding: 14px 16px; background: #f5f7fa; display:flex; flex-direction:column; justify-content:space-between; }.summary-card strong { font-size:24px; line-height:1; }.drawer-content { padding:0 20px 28px; }.mt16 { margin-top:16px; } small, .file-key { color:#909399; margin-left:8px; }
.license-fee-card { margin-bottom:16px; }.license-fee-card /deep/ .el-card__body { display:flex; align-items:center; justify-content:space-between; gap:20px; }.license-fee-card__copy { display:flex; flex-direction:column; align-items:flex-start; gap:6px; }.license-fee-card__copy strong { color:#303133; font-size:16px; }.license-fee-card__copy span { color:#909399; font-size:13px; }.license-fee-card__copy .el-alert { padding:6px 10px; }.license-fee-card__action { display:flex; align-items:center; gap:10px; flex-shrink:0; }
.actual-fee-hint { margin-bottom:16px; }.actual-fee-snapshot { margin-bottom:12px; }.actual-fee-form { margin-top:16px; }.actual-fee-form__grid { display:grid; grid-template-columns:repeat(2, minmax(0, 1fr)); gap:12px; }.actual-fee-field { min-width:0; padding:14px 16px; border:1px solid #dfe4ec; border-radius:4px; background:#fafbfd; }.actual-fee-field__label { margin-bottom:10px; color:#303133; font-weight:600; line-height:20px; }.actual-fee-field__control { display:flex; align-items:center; flex-wrap:wrap; gap:8px; min-height:32px; }.actual-fee-field__control /deep/ .el-input { width:100%; }.fee-field-note { flex-basis:100%; color:#909399; font-size:12px; line-height:18px; }.actual-fee-form__action { display:flex; align-items:center; flex-wrap:wrap; gap:10px; margin-top:16px; }.actual-fee-form__locked { color:#909399; font-size:13px; } @media (max-width: 640px) { .actual-fee-form__grid { grid-template-columns:1fr; }.actual-fee-field { padding:12px; } }
.owner-selection-alert, .selection-guidance { margin-bottom:16px; }
.workflow-guidance { margin-bottom:16px; }.workflow-guidance /deep/ .el-alert__title { display:flex; align-items:center; flex-wrap:wrap; gap:8px; line-height:20px; }.temp-plate-status { margin-bottom:18px; }.temp-plate-form { max-width:680px; }.workflow-actions { display:flex; align-items:center; flex-wrap:wrap; gap:10px; padding-left:110px; }.workflow-actions .el-button + .el-button { margin-left:0; } @media (max-width: 640px) { .workflow-actions { padding-left:0; }.temp-plate-form /deep/ .el-form-item__label { float:none; width:auto !important; text-align:left; }.temp-plate-form /deep/ .el-form-item__content { margin-left:0 !important; } }
.archive-form /deep/ .el-form-item__label { width:190px !important; padding-right:12px; white-space:nowrap; box-sizing:border-box; }.archive-form /deep/ .el-form-item__content { margin-left:190px !important; min-width:0; }.archive-form .formal-document-review-row { display:flex; align-items:center; flex-wrap:wrap; gap:8px; min-height:32px; }.formal-document-review-row__remark { color:#f56c6c; font-size:12px; line-height:18px; }.danger-text { color:#f56c6c; }
.material-section h3 { margin:0 0 14px; color:#303133; font-size:15px; line-height:22px; letter-spacing:0; }.material-upload-hint { margin-bottom:14px; }.delivery-evidence { min-width:0; }.delivery-history { margin-top:14px; }.history-title { color:#303133; font-weight:600; }.mortgage-summary { margin-bottom:18px; }.mortgage-form { max-width:680px; }.mortgage-actions { display:flex; align-items:center; flex-wrap:wrap; gap:10px; margin-top:18px; padding-left:120px; }.uploaded-file { display:flex; min-width:0; align-items:center; gap:8px; margin-top:6px; }.uploaded-file__name { max-width:420px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; color:#606266; }.delivery-history /deep/ .el-collapse-item__header { min-height:48px; height:auto; line-height:20px; padding:8px 0; }.drawer-content /deep/ .el-tabs__nav-wrap { padding-bottom:2px; }
@media (max-width: 800px) { .drawer-content { padding:0 14px 24px; }.drawer-content /deep/ .el-tabs__nav-wrap { overflow-x:auto; }.drawer-content /deep/ .el-tabs__nav-wrap::after { position:sticky; bottom:0; }.mortgage-actions { padding-left:0; }.mortgage-form /deep/ .el-form-item__label { float:none; width:auto !important; text-align:left; }.mortgage-form /deep/ .el-form-item__content { margin-left:0 !important; }.archive-form /deep/ .el-form-item__label { float:none; width:auto !important; padding-right:0; text-align:left; }.archive-form /deep/ .el-form-item__content { margin-left:0 !important; }.uploaded-file__name { max-width:260px; } }
</style>

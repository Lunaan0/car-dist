/**
 * dist 业务模块表单通用校验规则
 *
 * 设计目的：
 *   统一封装 dist 后台各业务表单的常用校验规则，避免每个 .vue 文件重复实现，
 *   并保持与后端 DTO 校验注解（@NotBlank / @NotNull / @Size / @Min / @Max / @Pattern）
 *   语义一致。
 *
 * 使用方式：
 *   import {
 *     requiredString, phoneRule, amountRule, dateStartRule, dateEndRule
 *   } from '@/utils/dist-form-rules'
 *
 *   rules: {
 *     username: requiredString('用户名', 32),
 *     phone: phoneRule(),
 *     price: amountRule('售价', { min: 0.01 })
 *   }
 *
 * 设计要点：
 *   1. 工厂函数风格，调用时传入字段中文名等参数，返回 Element UI rules 数组；
 *   2. 错误消息统一中文；
 *   3. 数值类校验统一使用 validator 函数，对 string/number 输入都兼容；
 *   4. 日期关联校验通过 dateStartRule / dateEndRule 成对使用；
 *   5. 条件必填通过 conditionalRequiredRule 实现。
 */

// ============ 通用正则常量 ============

/** 手机号：1 开头，第二位 3-9，共 11 位 */
export const PHONE_PATTERN = /^1[3-9]\d{9}$/

/** 邮箱（与 utils/validate.js 中 validEmail 保持一致） */
export const EMAIL_PATTERN = /^(([^<>()\[\]\\.,;:\s@"]+(\.[^<>()\[\]\\.,;:\s@"]+)*)|(".+"))@((\[[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\])|(([a-zA-Z\-0-9]+\.)+[a-zA-Z]{2,}))$/

/** 身份证：18 位，最后一位可为 X/x */
export const ID_CARD_PATTERN = /^[1-9]\d{5}(18|19|20)\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{3}[\dXx]$/

/** 车牌号：含新能源 6 位与普通 5 位 */
export const PLATE_NO_PATTERN = /^[京津沪渝冀豫云辽黑湘皖鲁新苏浙赣鄂桂甘晋蒙陕吉闽贵粤青藏川宁琼使领][A-Z][A-Z0-9]{4,5}[A-Z0-9挂学警港澳]$/

/** VIN：17 位字母数字（标准规定不含 I、O、Q） */
export const VIN_PATTERN = /^[A-HJ-NPR-Z0-9]{17}$/

/** 银行卡：12-30 位数字 */
export const BANK_CARD_PATTERN = /^[0-9]{12,30}$/

/** 邮编：6 位数字 */
export const POST_CODE_PATTERN = /^\d{6}$/

/** 统一社会信用代码：18 位 */
export const USCC_PATTERN = /^[0-9A-HJ-NPQRTUWXY]{2}\d{6}[0-9A-HJ-NPQRTUWXY]{10}$/

/** 用户名/角色标识：字母开头，含字母数字下划线，3-32 位 */
export const CODE_KEY_PATTERN = /^[A-Za-z][A-Za-z0-9_]{2,31}$/

// ============ 纯函数式校验（与 validate.js 风格一致，便于单独调用） ============

/** 校验手机号 */
export function isPhone(value) {
  return PHONE_PATTERN.test(value)
}

/** 校验邮箱 */
export function isEmail(value) {
  return EMAIL_PATTERN.test(value)
}

/** 校验身份证 */
export function isIdCard(value) {
  return ID_CARD_PATTERN.test(value)
}

/** 校验车牌号 */
export function isPlateNo(value) {
  return PLATE_NO_PATTERN.test(value)
}

/** 校验 VIN */
export function isVin(value) {
  return VIN_PATTERN.test(value)
}

/** 校验银行卡 */
export function isBankCard(value) {
  return BANK_CARD_PATTERN.test(value)
}

// ============ Element UI rules 工厂（直接放入 :rules） ============

/**
 * 必填字符串规则
 * 用于普通文本输入框：自动去除首尾空白后判空，可选长度上限。
 *
 * @param {string} label 字段中文名（用于错误消息）
 * @param {number} max 最大长度（可选）
 */
export function requiredString(label, max) {
  const rules = [
    { required: true, message: `请输入${label}`, trigger: 'blur' },
    { whitespace: true, message: `${label}不能为空白字符`, trigger: 'blur' }
  ]
  if (max) {
    rules.push({ max, message: `${label}长度不能超过 ${max} 个字符`, trigger: 'blur' })
  }
  return rules
}

/**
 * 必填选择规则
 * 用于下拉、单选、多选等需要 change 触发的字段。
 *
 * @param {string} label 字段中文名
 */
export function requiredSelect(label) {
  return [
    { required: true, message: `请选择${label}`, trigger: 'change' }
  ]
}

/**
 * 必填多选规则（至少选一项）
 * 用于 el-select multiple / el-checkbox-group 等数组类字段。
 *
 * @param {string} label 字段中文名
 */
export function requiredMultiple(label) {
  return [
    {
      type: 'array',
      required: true,
      message: `请至少选择一项${label}`,
      trigger: 'change'
    }
  ]
}

/**
 * 字符串长度规则（非必填，填写时校验长度）
 *
 * @param {string} label 字段中文名
 * @param {number} max 最大长度
 */
export function lengthRule(label, max) {
  return [
    { max, message: `${label}长度不能超过 ${max} 个字符`, trigger: 'blur' }
  ]
}

/**
 * 金额校验规则（单位"元"，对应后端 BigDecimal 字段）
 *
 * 注意：后端 *Cents（Long 类型）字段需在提交前 ×100 转换，本规则用于"元"字段。
 *
 * @param {string} label 字段中文名
 * @param {Object} options
 *   - required: 是否必填，默认 true
 *   - min: 最小值（元）
 *   - max: 最大值（元）
 *   - allowZero: 是否允许 0，默认 true
 *   - allowNegative: 是否允许负数（如套餐优惠可能为负），默认 false
 */
export function amountRule(label, { required = true, min, max, allowZero = true, allowNegative = false } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: `请输入${label}`, trigger: 'blur' })
  }
  rules.push({
    validator: (rule, value, callback) => {
      // 空值处理
      if (value === undefined || value === null || value === '') {
        if (!required) return callback()
        return callback(new Error(`请输入${label}`))
      }
      const num = Number(value)
      if (Number.isNaN(num)) {
        return callback(new Error(`${label}必须为数字`))
      }
      // 负数判断
      if (!allowNegative && num < 0) {
        return callback(new Error(`${label}不能为负数`))
      }
      // 零判断
      if (!allowZero && num === 0) {
        return callback(new Error(`${label}必须大于 0`))
      }
      // 范围判断
      if (min !== undefined && num < min) {
        return callback(new Error(`${label}不能小于 ${min}`))
      }
      if (max !== undefined && num > max) {
        return callback(new Error(`${label}不能大于 ${max}`))
      }
      callback()
    },
    trigger: 'blur'
  })
  return rules
}

/**
 * 整数范围规则
 * 用于库存、排序、座位数、年限等整数字段。
 *
 * @param {string} label 字段中文名
 * @param {Object} options
 *   - required: 是否必填，默认 true
 *   - min: 最小值
 *   - max: 最大值
 */
export function integerRangeRule(label, { required = true, min, max } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: `请输入${label}`, trigger: 'blur' })
  }
  rules.push({
    validator: (rule, value, callback) => {
      if (value === undefined || value === null || value === '') {
        if (!required) return callback()
        return callback(new Error(`请输入${label}`))
      }
      const num = Number(value)
      if (!Number.isInteger(num)) {
        return callback(new Error(`${label}必须为整数`))
      }
      if (min !== undefined && num < min) {
        return callback(new Error(`${label}不能小于 ${min}`))
      }
      if (max !== undefined && num > max) {
        return callback(new Error(`${label}不能大于 ${max}`))
      }
      callback()
    },
    trigger: 'blur'
  })
  return rules
}

/**
 * 手机号规则
 * @param {Object} options { required } 默认 true
 */
export function phoneRule({ required = true } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入手机号', trigger: 'blur' })
  }
  rules.push({
    pattern: PHONE_PATTERN,
    message: '请输入正确的手机号',
    trigger: 'blur'
  })
  return rules
}

/**
 * 邮箱规则（默认非必填）
 * @param {Object} options { required } 默认 false
 */
export function emailRule({ required = false } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入邮箱', trigger: 'blur' })
  }
  rules.push({
    pattern: EMAIL_PATTERN,
    message: '请输入正确的邮箱地址',
    trigger: 'blur'
  })
  return rules
}

/**
 * 身份证规则（默认非必填）
 * @param {Object} options { required } 默认 false
 */
export function idCardRule({ required = false } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入身份证号', trigger: 'blur' })
  }
  rules.push({
    pattern: ID_CARD_PATTERN,
    message: '请输入正确的身份证号',
    trigger: 'blur'
  })
  return rules
}

/**
 * 车牌号规则
 * @param {Object} options { required } 默认 true
 */
export function plateNoRule({ required = true } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入车牌号', trigger: 'blur' })
  }
  rules.push({
    pattern: PLATE_NO_PATTERN,
    message: '请输入正确的车牌号（支持新能源 6 位）',
    trigger: 'blur'
  })
  return rules
}

/**
 * VIN 规则（默认非必填，业务上可选）
 * @param {Object} options { required } 默认 false
 */
export function vinRule({ required = false } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入 VIN 码', trigger: 'blur' })
  }
  rules.push({
    pattern: VIN_PATTERN,
    message: 'VIN 必须为 17 位字母数字（不含 I、O、Q）',
    trigger: 'blur'
  })
  return rules
}

/**
 * 银行卡规则
 * @param {Object} options { required } 默认 true
 */
export function bankCardRule({ required = true } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: '请输入银行卡号', trigger: 'blur' })
  }
  rules.push({
    pattern: BANK_CARD_PATTERN,
    message: '银行卡号必须为 12-30 位数字',
    trigger: 'blur'
  })
  return rules
}

/**
 * 编码/标识规则（如 roleKey：字母开头，含字母数字下划线）
 * @param {string} label
 * @param {Object} options { required = true, min = 3, max = 32 }
 */
export function codeKeyRule(label, { required = true, min = 3, max = 32 } = {}) {
  const rules = []
  if (required) {
    rules.push({ required: true, message: `请输入${label}`, trigger: 'blur' })
  }
  rules.push({
    pattern: CODE_KEY_PATTERN,
    message: `${label}必须以字母开头，仅含字母、数字、下划线，长度 ${min}-${max}`,
    trigger: 'blur'
  })
  return rules
}

/**
 * 日期范围"起始字段"校验
 * 用于一个表单内起始/结束两个字段的关联校验（如生效-失效、入职-离职）。
 *
 * 使用方式：
 *   data() { return { form: { startTime: '', endTime: '' } } }
 *   computed: {
 *     rules() {
 *       return {
 *         startTime: dateStartRule('生效时间', () => this.form.endTime),
 *         endTime: dateEndRule('失效时间', () => this.form.startTime)
 *       }
 *     }
 *   }
 *
 * @param {string} label 起始字段中文名
 * @param {Function} endValueFn 返回结束字段当前值的函数
 * @param {Object} options { required = true }
 */
export function dateStartRule(label, endValueFn, { required = true } = {}) {
  return [
    {
      required,
      message: `请选择${label}`,
      trigger: 'change'
    },
    {
      validator: (rule, value, callback) => {
        if (!value) return callback()
        const end = endValueFn && endValueFn()
        if (end && new Date(value).getTime() >= new Date(end).getTime()) {
          return callback(new Error(`${label}必须早于结束时间`))
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

/**
 * 日期范围"结束字段"校验（必须晚于起始字段）
 *
 * @param {string} label 结束字段中文名
 * @param {Function} startValueFn 返回起始字段当前值的函数
 * @param {Object} options { required = true }
 */
export function dateEndRule(label, startValueFn, { required = true } = {}) {
  return [
    {
      required,
      message: `请选择${label}`,
      trigger: 'change'
    },
    {
      validator: (rule, value, callback) => {
        if (!value) return callback()
        const start = startValueFn && startValueFn()
        if (start && new Date(value).getTime() <= new Date(start).getTime()) {
          return callback(new Error(`${label}必须晚于开始时间`))
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

/**
 * 日期"晚于当前时间"校验（用于预约、预计完成时间等）
 *
 * @param {string} label 字段中文名
 * @param {Object} options { required = true }
 */
export function futureDateRule(label, { required = true } = {}) {
  return [
    {
      required,
      message: `请选择${label}`,
      trigger: 'change'
    },
    {
      validator: (rule, value, callback) => {
        if (!value) return callback()
        if (new Date(value).getTime() <= Date.now()) {
          return callback(new Error(`${label}必须晚于当前时间`))
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

/**
 * 条件必填规则
 * 当 conditionFn 返回 true 时，该字段必填。
 *
 * 使用场景：
 *   - 驳回审核时 auditRemark 必填
 *   - dataScope 为自定义时 menuIds 必填
 *   - 非总部层级时 parentId 必填
 *
 * @param {string} label 字段中文名
 * @param {Function} conditionFn () => boolean 返回 true 时该字段必填
 * @param {Object} options { max } 可选长度限制
 */
export function conditionalRequiredRule(label, conditionFn, { max } = {}) {
  return [
    {
      validator: (rule, value, callback) => {
        const required = conditionFn && conditionFn()
        if (required && (value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0))) {
          return callback(new Error(`请输入${label}`))
        }
        if (max && value && String(value).length > max) {
          return callback(new Error(`${label}长度不能超过 ${max} 个字符`))
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

/**
 * 上传字段必填规则（用于 OSS 上传的 objectKey / url 字段）
 *
 * @param {string} label 字段中文名（如"行驶证照片"）
 */
export function requiredUpload(label) {
  return [
    { required: true, message: `请上传${label}`, trigger: 'change' }
  ]
}

/**
 * 开关字段必填规则（用于 el-switch 表示状态/启用等明确语义字段）
 *
 * 适用场景：
 *   - el-switch v-model 为 boolean（true/false）
 *   - el-switch v-model 为 0/1（active-value=1, inactive-value=0）
 *   - 业务上需要明确"已选择"或"已设置"的字段，避免因接口默认值丢失导致数据异常
 *
 * 设计要点：
 *   - 接受 boolean / 0 / 1 / "0" / "1" 等任何非 undefined/null 的值；
 *   - 与 carSalePackage/index.vue 中 isActive 的校验模板一致，便于复用。
 *
 * @param {string} label 字段中文名（如"上架状态"）
 */
export function switchRequired(label) {
  return [
    {
      required: true,
      validator: (rule, value, callback) => {
        if (value === undefined || value === null) {
          return callback(new Error(`请选择${label}`))
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

/**
 * JSON 字符串规则
 * 用于模板参数、配置 JSON 等需要校验 JSON 合法性的字段。
 *
 * @param {string} label 字段中文名
 * @param {Object} options { required = false }
 */
export function jsonStringRule(label, { required = false } = {}) {
  return [
    {
      validator: (rule, value, callback) => {
        if (value === undefined || value === null || value === '') {
          if (required) return callback(new Error(`请输入${label}`))
          return callback()
        }
        try {
          JSON.parse(value)
          callback()
        } catch (e) {
          callback(new Error(`${label}必须为合法的 JSON 字符串`))
        }
      },
      trigger: 'blur'
    }
  ]
}

export default {
  // 正则常量
  PHONE_PATTERN,
  EMAIL_PATTERN,
  ID_CARD_PATTERN,
  PLATE_NO_PATTERN,
  VIN_PATTERN,
  BANK_CARD_PATTERN,
  POST_CODE_PATTERN,
  USCC_PATTERN,
  CODE_KEY_PATTERN,
  // 纯函数校验
  isPhone,
  isEmail,
  isIdCard,
  isPlateNo,
  isVin,
  isBankCard,
  // rules 工厂
  requiredString,
  requiredSelect,
  requiredMultiple,
  lengthRule,
  amountRule,
  integerRangeRule,
  phoneRule,
  emailRule,
  idCardRule,
  plateNoRule,
  vinRule,
  bankCardRule,
  codeKeyRule,
  dateStartRule,
  dateEndRule,
  futureDateRule,
  conditionalRequiredRule,
  requiredUpload,
  switchRequired,
  jsonStringRule
}

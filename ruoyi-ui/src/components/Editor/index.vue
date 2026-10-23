<template>
  <div>
    <el-upload
      :action="uploadUrl"
      :before-upload="handleBeforeUpload"
      :on-success="handleUploadSuccess"
      :on-error="handleUploadError"
      name="file"
      :show-file-list="false"
      :headers="headers"
      style="display: none"
      ref="upload"
      v-if="this.type == 'url'"
    >
    </el-upload>
    <div v-if="showFormatSelectors" class="editor-format-selectors" @mousedown.capture="captureSelection">
      <el-select v-model="selectedSize" size="mini" class="editor-format-selector" @change="applySelectionFormat('size', $event)">
        <el-option v-for="size in editorSizes" :key="size" :label="size" :value="size" />
      </el-select>
      <el-select v-model="selectedInlineTitle" size="mini" class="editor-format-selector" @change="applySelectionFormat('inlineTitle', $event)">
        <el-option label="正文" value="plain" />
        <el-option v-for="level in 6" :key="level" :label="`标题${level}`" :value="`title${level}`" />
      </el-select>
    </div>
    <div class="editor" ref="editor" :style="styles"></div>
  </div>
</template>

<script>
import axios from "axios"
import Quill from "quill"
import "quill/dist/quill.core.css"
import "quill/dist/quill.snow.css"
import "quill/dist/quill.bubble.css"
import { getToken } from "@/utils/auth"

const SizeStyle = Quill.import("attributors/style/size")
SizeStyle.whitelist = ["10px", "14px", "16px", "18px", "20px", "24px", "28px", "32px"]
Quill.register(SizeStyle, true)
const TITLE_SIZE_BY_STYLE = { title1: "32px", title2: "28px", title3: "24px", title4: "20px", title5: "18px", title6: "16px" }
const TITLE_STYLE_BY_SIZE = { "32px": "title1", "28px": "title2", "24px": "title3", "20px": "title4", "18px": "title5", "16px": "title6" }

export default {
  name: "Editor",
  props: {
    /* 编辑器的内容 */
    value: {
      type: String,
      default: "",
    },
    /* 高度 */
    height: {
      type: Number,
      default: null,
    },
    /* 最小高度 */
    minHeight: {
      type: Number,
      default: null,
    },
    /* 只读 */
    readOnly: {
      type: Boolean,
      default: false,
    },
    /* 上传文件大小限制(MB) */
    fileSize: {
      type: Number,
      default: 5,
    },
    /* 类型（base64格式、url格式） */
    type: {
      type: String,
      default: "url",
    },
    /* 可按业务传入工具栏配置；未传时保持项目原有工具栏。 */
    toolbar: {
      type: Array,
      default: () => [
        ["bold", "italic", "underline", "strike"],
        ["blockquote", "code-block"],
        [{ list: "ordered" }, { list: "bullet" }],
        [{ indent: "-1" }, { indent: "+1" }],
        [{ size: ["small", false, "large", "huge"] }],
        [{ header: [1, 2, 3, 4, 5, 6, false] }],
        [{ color: [] }, { background: [] }],
        [{ align: [] }],
        ["clean"],
        ["link", "image", "video"]
      ]
    },
    /* 法律正文使用 Element UI 选择器，以免 Quill 原生标题和字号浮层拦截选区操作。 */
    showFormatSelectors: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      uploadUrl: process.env.VUE_APP_BASE_API + "/common/upload", // 上传的图片服务器地址
      headers: {
        Authorization: "Bearer " + getToken()
      },
      Quill: null,
      currentValue: "",
      lastSelection: null,
      editorSizes: ["10px", "14px", "16px", "18px", "20px", "24px", "28px", "32px"],
      selectedSize: "14px",
      selectedInlineTitle: "plain",
      options: {
        theme: "snow",
        bounds: document.body,
        debug: "warn",
        modules: {
          // 工具栏配置
          toolbar: this.toolbar,
        },
        placeholder: "请输入内容",
        readOnly: this.readOnly,
      },
    }
  },
  computed: {
    styles() {
      let style = {}
      if (this.minHeight) {
        style.minHeight = `${this.minHeight}px`
      }
      if (this.height) {
        style.height = `${this.height}px`
      }
      return style
    }
  },
  watch: {
    value: {
      handler(val) {
        if (val !== this.currentValue) {
          this.currentValue = val === null ? "" : val
          if (this.Quill) {
            this.Quill.clipboard.dangerouslyPasteHTML(this.currentValue)
          }
        }
      },
      immediate: true,
    },
  },
  mounted() {
    this.init()
  },
  beforeDestroy() {
    this.Quill = null
  },
  methods: {
    captureSelection() {
      const range = this.Quill && this.Quill.getSelection()
      if (range) this.lastSelection = { index: range.index, length: range.length }
    },
    restoreSelection(event) {
      const control = event.target && event.target.closest && event.target.closest("button, select")
      if (!control || (event.type === "click" && control.tagName === "SELECT") || !this.lastSelection || !this.Quill) return
      this.Quill.setSelection(this.lastSelection.index, this.lastSelection.length, "silent")
    },
    applySelectionFormat(name, value) {
      const range = this.lastSelection || (this.Quill && this.Quill.getSelection())
      if (!range || !this.Quill) return
      if (name === "inlineTitle") {
        if (range.length === 0) {
          this.$message.warning("请先选中要设置标题样式的文字")
          return
        }
        const size = TITLE_SIZE_BY_STYLE[value] || "14px"
        this.Quill.formatText(range.index, range.length, { size, bold: value !== "plain" }, Quill.sources.USER)
        this.selectedInlineTitle = value
      } else if (range.length > 0) {
        this.Quill.formatText(range.index, range.length, name, value, Quill.sources.USER)
        this.selectedSize = value
      } else {
        this.Quill.setSelection(range.index, range.length, Quill.sources.SILENT)
        this.Quill.format(name, value, Quill.sources.USER)
        this.selectedSize = value
      }
      this.Quill.setSelection(range.index, range.length, Quill.sources.SILENT)
    },
    normalizeEditorSize(size) { return ({ small: "10px", large: "18px", huge: "32px" })[size] || size || "14px" },
    init() {
      const editor = this.$refs.editor
      this.Quill = new Quill(editor, this.options)
      const toolbarModule = this.Quill.getModule("toolbar")
      if (toolbarModule && toolbarModule.container) {
        // 原生下拉框会先取得焦点，浏览器可能因此清除正文选区；先保存选区，再在格式应用前恢复。
        toolbarModule.container.addEventListener("mousedown", this.captureSelection, true)
        toolbarModule.container.addEventListener("click", this.restoreSelection, true)
        toolbarModule.container.addEventListener("change", this.restoreSelection, true)
      }
      // 如果设置了上传地址则自定义图片上传事件
      if (this.type == 'url') {
        let toolbar = this.Quill.getModule("toolbar")
        toolbar.addHandler("image", (value) => {
          if (value) {
            this.$refs.upload.$children[0].$refs.input.click()
          } else {
            this.quill.format("image", false)
          }
        })
        this.Quill.root.addEventListener('paste', this.handlePasteCapture, true)
      }
      this.Quill.clipboard.dangerouslyPasteHTML(this.currentValue)
      this.Quill.on("text-change", (delta, oldDelta, source) => {
        const html = this.$refs.editor.children[0].innerHTML
        const text = this.Quill.getText()
        const quill = this.Quill
        this.currentValue = html
        this.$emit("input", html)
        this.$emit("on-change", { html, text, quill })
      })
      this.Quill.on("text-change", (delta, oldDelta, source) => {
        this.$emit("on-text-change", delta, oldDelta, source)
      })
      this.Quill.on("selection-change", (range, oldRange, source) => {
        if (range) {
          this.lastSelection = { index: range.index, length: range.length }
          const formats = this.Quill.getFormat(range)
          this.selectedSize = this.normalizeEditorSize(formats.size)
          this.selectedInlineTitle = formats.bold && TITLE_STYLE_BY_SIZE[this.selectedSize] ? TITLE_STYLE_BY_SIZE[this.selectedSize] : "plain"
        }
        this.$emit("on-selection-change", range, oldRange, source)
      })
      this.Quill.on("editor-change", (eventName, ...args) => {
        this.$emit("on-editor-change", eventName, ...args)
      })
    },
    // 上传前校检格式和大小
    handleBeforeUpload(file) {
      const type = ["image/jpeg", "image/jpg", "image/png"]
      const isJPG = type.includes(file.type)
      // 检验文件格式
      if (!isJPG) {
        this.$message.error(`图片格式错误!`)
        return false
      }
      // 校检文件大小
      if (this.fileSize) {
        const isLt = file.size / 1024 / 1024 < this.fileSize
        if (!isLt) {
          this.$message.error(`上传文件大小不能超过 ${this.fileSize} MB!`)
          return false
        }
      }
      return true
    },
    handleUploadSuccess(res, file) {
      // 如果上传成功
      if (res.code == 200) {
        // 获取富文本组件实例
        let quill = this.Quill
        // 获取光标所在位置
        let length = quill.getSelection().index
        // 插入图片  res.url为服务器返回的图片地址
        quill.insertEmbed(length, "image", this.resolveFileUrl(res.fileName))
        // 调整光标到最后
        quill.setSelection(length + 1)
      } else {
        this.$message.error("图片插入失败")
      }
    },
    handleUploadError() {
      this.$message.error("图片插入失败")
    },
    resolveFileUrl(url) {
      return /^(https?:)?\/\//.test(url) ? url : process.env.VUE_APP_BASE_API + url
    },
    // 复制粘贴图片处理
    handlePasteCapture(e) {
      const clipboard = e.clipboardData || window.clipboardData
      if (clipboard && clipboard.items) {
        for (let i = 0; i < clipboard.items.length; i++) {
          const item = clipboard.items[i]
          if (item.type.indexOf('image') !== -1) {
            e.preventDefault()
            const file = item.getAsFile()
            this.insertImage(file)
          }
        }
      }
    },
    insertImage(file) {
      const formData = new FormData()
      formData.append("file", file)
      axios.post(this.uploadUrl, formData, { headers: { "Content-Type": "multipart/form-data", Authorization: this.headers.Authorization } }).then(res => {
        this.handleUploadSuccess(res.data)
      })
    }
  }
}
</script>

<style>
.editor, .ql-toolbar {
  white-space: pre-wrap !important;
  line-height: normal !important;
}
.editor-format-selectors {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 4px;
  min-height: 42px;
  padding: 4px 8px;
  border: 1px solid #ccc;
  border-bottom: 0;
  background: #fff;
}
.editor-format-selector { width: 92px; }
.editor-format-selector ::v-deep .el-input__inner {
  padding-right: 24px;
  padding-left: 8px;
  border-color: transparent;
  text-align: center;
}
.editor-format-selector ::v-deep .el-input__inner:hover,
.editor-format-selector ::v-deep .el-input.is-focus .el-input__inner { border-color: #c0c4cc; }
.editor { position: relative; overflow: visible; }
.editor .ql-editor { font-size: 14px; }
.ql-toolbar.ql-snow { position: relative; z-index: 20; overflow: visible; }
.ql-toolbar.ql-snow .ql-picker.ql-expanded { z-index: 21; }
.ql-toolbar.ql-snow .ql-picker-options { z-index: 22; }
.quill-img {
  display: none;
}
.ql-snow .ql-tooltip[data-mode="link"]::before {
  content: "请输入链接地址:";
}
.ql-snow .ql-tooltip.ql-editing a.ql-action::after {
  border-right: 0px;
  content: "保存";
  padding-right: 0px;
}
.ql-snow .ql-tooltip[data-mode="video"]::before {
  content: "请输入视频地址:";
}
.ql-snow .ql-picker.ql-size .ql-picker-label::before,
.ql-snow .ql-picker.ql-size .ql-picker-item::before {
  content: "14px";
}
.ql-snow .ql-picker.ql-size .ql-picker-label[data-value="small"]::before,
.ql-snow .ql-picker.ql-size .ql-picker-item[data-value="small"]::before {
  content: "10px";
}
.ql-snow .ql-picker.ql-size .ql-picker-label[data-value="large"]::before,
.ql-snow .ql-picker.ql-size .ql-picker-item[data-value="large"]::before {
  content: "18px";
}
.ql-snow .ql-picker.ql-size .ql-picker-label[data-value="huge"]::before,
.ql-snow .ql-picker.ql-size .ql-picker-item[data-value="huge"]::before {
  content: "32px";
}
.ql-snow .ql-picker.ql-header .ql-picker-label::before,
.ql-snow .ql-picker.ql-header .ql-picker-item::before {
  content: "文本";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="1"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="1"]::before {
  content: "标题1";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="2"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="2"]::before {
  content: "标题2";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="3"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="3"]::before {
  content: "标题3";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="4"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="4"]::before {
  content: "标题4";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="5"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="5"]::before {
  content: "标题5";
}
.ql-snow .ql-picker.ql-header .ql-picker-label[data-value="6"]::before,
.ql-snow .ql-picker.ql-header .ql-picker-item[data-value="6"]::before {
  content: "标题6";
}
.ql-snow .ql-picker.ql-font .ql-picker-label::before,
.ql-snow .ql-picker.ql-font .ql-picker-item::before {
  content: "标准字体";
}
.ql-snow .ql-picker.ql-font .ql-picker-label[data-value="serif"]::before,
.ql-snow .ql-picker.ql-font .ql-picker-item[data-value="serif"]::before {
  content: "衬线字体";
}
.ql-snow .ql-picker.ql-font .ql-picker-label[data-value="monospace"]::before,
.ql-snow .ql-picker.ql-font .ql-picker-item[data-value="monospace"]::before {
  content: "等宽字体";
}
</style>

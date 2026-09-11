<template>
  <div
    ref="viewport"
    class="table-scroll"
    role="region"
    :aria-label="ariaLabel"
    tabindex="0"
    @keydown="handleKeydown"
  >
    <div class="table-scroll__content" :style="contentStyle">
      <slot />
    </div>
  </div>
</template>

<script>
export default {
  name: 'TableScroll',
  props: {
    // 支持数字（按 px 处理）和任意合法 CSS 长度，便于宽表按业务需要设定最小宽度。
    minWidth: {
      type: [Number, String],
      default: null
    },
    ariaLabel: {
      type: String,
      default: '数据表横向滚动区域'
    }
  },
  computed: {
    contentStyle() {
      if (this.minWidth === null || this.minWidth === undefined || this.minWidth === '') return {}
      const value = typeof this.minWidth === 'number' ? `${this.minWidth}px` : String(this.minWidth)
      return { minWidth: value }
    }
  },
  methods: {
    handleKeydown(event) {
      const viewport = this.$refs.viewport
      if (!viewport) return
      const step = Math.max(viewport.clientWidth * 0.8, 120)
      if (event.key === 'ArrowLeft') {
        viewport.scrollLeft -= step
        event.preventDefault()
      } else if (event.key === 'ArrowRight') {
        viewport.scrollLeft += step
        event.preventDefault()
      } else if (event.key === 'Home') {
        viewport.scrollLeft = 0
        event.preventDefault()
      } else if (event.key === 'End') {
        viewport.scrollLeft = viewport.scrollWidth
        event.preventDefault()
      }
    }
  }
}
</script>

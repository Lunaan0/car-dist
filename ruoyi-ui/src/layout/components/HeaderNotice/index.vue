<template>
  <div>
    <el-popover ref="noticePopover" placement="bottom-end" width="320" trigger="manual" :value="noticeVisible" popper-class="notice-popover">
      <div class="notice-header">
        <span class="notice-title">通知公告</span>
        <span class="notice-mark-all" @click="markAllRead">全部已读</span>
      </div>
      <div v-if="businessUnreadCount > 0" class="business-task-entry" @click="openBusinessNotifications">
        <i class="el-icon-message-solid"></i>
        <span>业务待办</span>
        <b>{{ businessUnreadCount }} 条未读</b>
        <i class="el-icon-arrow-right"></i>
      </div>
      <div v-if="noticeLoading" class="notice-loading"><i class="el-icon-loading"></i> 加载中...</div>
      <div v-else-if="noticeList.length === 0" class="notice-empty"><i class="el-icon-inbox"></i><br>暂无公告</div>
      <div v-else>
        <div v-for="item in noticeList" :key="item.noticeId" class="notice-item" :class="{ 'is-read': item.isRead }" @click="previewNotice(item)">
          <el-tag size="mini" :type="item.noticeType === '1' ? 'warning' : 'success'" class="notice-tag">
            {{ item.noticeType === '1' ? '通知' : '公告' }}
          </el-tag>
          <span class="notice-item-title">{{ item.noticeTitle }}</span>
          <span class="notice-item-date">{{ item.createTime }}</span>
        </div>
      </div>
    </el-popover>

    <div v-popover:noticePopover class="right-menu-item hover-effect notice-trigger" @mouseenter="onNoticeEnter" @mouseleave="onNoticeLeave">
      <svg-icon icon-class="bell" />
      <span v-if="totalUnreadCount > 0" class="notice-badge">{{ totalUnreadCount }}</span>
    </div>

    <notice-detail-view ref="noticeViewRef" />
  </div>
</template>

<script>
import NoticeDetailView from './DetailView'
import { listNoticeTop, markNoticeRead, markNoticeReadAll } from '@/api/system/notice'
import { getBusinessNotificationSummary } from '@/api/system/businessNotification'
import { navigateToAuthorizedRoute } from '@/utils/businessNotificationNavigation'

export default {
  name: 'HeaderNotice',
  components: { NoticeDetailView },
  data() {
    return {
      noticeList: [],
      unreadCount: 0,
      businessUnreadCount: 0,
      noticeLoading: false,
      noticeVisible: false,
      noticeLeaveTimer: null,
      noticeRefreshTimer: null
    }
  },
  computed: {
    totalUnreadCount() {
      return this.unreadCount + this.businessUnreadCount
    }
  },
  mounted() {
    this.loadNoticeTop()
    this.noticeRefreshTimer = setInterval(() => this.loadNoticeTop(), 30000)
  },
  beforeDestroy() {
    clearTimeout(this.noticeLeaveTimer)
    clearInterval(this.noticeRefreshTimer)
  },
  methods: {
    onNoticeEnter() {
      clearTimeout(this.noticeLeaveTimer)
      this.noticeVisible = true
      if (!this.noticeLoading) this.loadNoticeTop()
      this.$nextTick(() => {
        const popper = this.$refs.noticePopover.$refs.popper
        if (popper && !popper._noticeBound) {
          popper._noticeBound = true
          popper.addEventListener('mouseenter', () => clearTimeout(this.noticeLeaveTimer))
          popper.addEventListener('mouseleave', () => {
            this.noticeLeaveTimer = setTimeout(() => { this.noticeVisible = false }, 100)
          })
        }
      })
    },
    onNoticeLeave() {
      this.noticeLeaveTimer = setTimeout(() => { this.noticeVisible = false }, 150)
    },
    loadNoticeTop() {
      this.noticeLoading = true
      listNoticeTop().then(res => {
        this.noticeList = res.data || []
        this.unreadCount = res.unreadCount !== undefined ? res.unreadCount : this.noticeList.filter(item => !item.isRead).length
      }).catch(() => {}).finally(() => {
        this.noticeLoading = false
      })
      getBusinessNotificationSummary().then(res => {
        this.businessUnreadCount = Number((res.data || {}).unreadCount) || 0
      }).catch(() => {
        // Accounts without this role permission continue to receive only general notices.
        this.businessUnreadCount = 0
      })
    },
    previewNotice(item) {
      if (!item.isRead) {
        markNoticeRead(item.noticeId).catch(() => {})
        const index = this.noticeList.indexOf(item)
        if (index !== -1) this.$set(this.noticeList, index, { ...item, isRead: true })
        this.unreadCount = Math.max(0, this.unreadCount - 1)
      }
      this.$refs.noticeViewRef.open(item.noticeId)
    },
    markAllRead() {
      const ids = this.noticeList.map(item => item.noticeId).join(',')
      if (!ids) return
      markNoticeReadAll(ids).catch(() => {})
      this.noticeList = this.noticeList.map(item => ({ ...item, isRead: true }))
      this.unreadCount = 0
    },
    openBusinessNotifications() {
      this.noticeVisible = false
      if (!navigateToAuthorizedRoute(this.$router, this.$store.state.permission.routes, {
        name: 'BusinessNotificationCenter'
      })) {
        this.$modal.msgWarning('当前账号未配置业务通知中心菜单权限')
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.notice-trigger {
  position: relative;
  transform: translateX(-6px);
  .svg-icon { width: 1.2em; height: 1.2em; vertical-align: -0.2em; }
  .notice-badge {
    position: absolute;
    top: 7px;
    right: -3px;
    min-width: 16px;
    height: 16px;
    padding: 0 4px;
    line-height: 16px;
    text-align: center;
    color: #fff;
    background: #f56c6c;
    border-radius: 10px;
    font-size: 10px;
  }
}
.notice-popover .notice-header { display: flex; justify-content: space-between; padding: 10px 12px; border-bottom: 1px solid #eee; }
.notice-popover .notice-mark-all { color: #2b7cc1; cursor: pointer; }
.notice-popover .business-task-entry { display: flex; align-items: center; gap: 8px; padding: 10px 12px; color: #b85c00; background: #fff7e8; border-bottom: 1px solid #f1e2ca; cursor: pointer; }
.notice-popover .business-task-entry b { margin-left: auto; font-size: 12px; font-weight: 500; }
.notice-popover .notice-loading, .notice-popover .notice-empty { padding: 24px; text-align: center; color: #909399; }
.notice-popover .notice-item { display: flex; align-items: center; gap: 8px; padding: 10px 12px; cursor: pointer; border-bottom: 1px solid #f3f3f3; }
.notice-popover .notice-item:hover { background: #f7f9fb; }
.notice-popover .notice-item-title { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.notice-popover .notice-item-date { color: #999; font-size: 12px; }
.notice-popover .notice-item.is-read { opacity: 0.55; }
</style>

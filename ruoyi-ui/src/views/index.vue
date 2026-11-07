<template>
  <div class="app-container home">
    <div class="welcome">
      <div class="welcome-mark">房一车</div>
      <div>
        <h1>欢迎使用房一车管理后台</h1>
        <p>在这里管理车辆、订单和 App 运营内容。</p>
      </div>
    </div>

    <el-row :gutter="20">
      <el-col :xs="24" :sm="12" :lg="8">
        <el-card shadow="never" class="module-card">
          <div class="module-icon"><i class="el-icon-truck" /></div>
          <h2>车辆与订单</h2>
          <p>维护车型与车辆信息，查看客户订单和业务进度。</p>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="8">
        <el-card shadow="never" class="module-card">
          <div class="module-icon"><i class="el-icon-picture-outline" /></div>
          <h2>App 内容运营</h2>
          <p>配置车主首页图片、广告、学习内容与通知公告。</p>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="12" :lg="8">
        <el-card shadow="never" class="module-card">
          <div class="module-icon"><i class="el-icon-setting" /></div>
          <h2>系统管理</h2>
          <p>按权限维护账号、角色和业务参数。</p>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script>
export default {
  name: 'Index'
}
</script>

<style scoped lang="scss">
.home {
  min-height: calc(100vh - 84px);
  background: #f5f8fc;
}

.welcome {
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 30px 32px;
  margin-bottom: 20px;
  border-radius: 12px;
  color: #fff;
  background: linear-gradient(110deg, #164172, #2875ad);
}

.welcome-mark {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 72px;
  height: 72px;
  border-radius: 16px;
  background: rgba(255, 255, 255, .16);
  font-size: 18px;
  font-weight: 700;
}

.welcome h1 {
  margin: 0 0 8px;
  font-size: 26px;
}

.welcome p, .module-card p {
  margin: 0;
  line-height: 1.7;
}

.module-card {
  margin-bottom: 20px;
  min-height: 190px;
}

.module-icon {
  color: #2875ad;
  font-size: 30px;
}

.module-card h2 {
  margin: 14px 0 10px;
  color: #1f2937;
  font-size: 18px;
}

.module-card p {
  color: #64748b;
}

@media (max-width: 600px) {
  .welcome {
    padding: 22px;
  }

  .welcome-mark {
    display: none;
  }

  .welcome h1 {
    font-size: 22px;
  }
}
</style>


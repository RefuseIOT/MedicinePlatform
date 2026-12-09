<script setup>
import { RouterView } from 'vue-router'
import zhCN from 'ant-design-vue/es/locale/zh_CN'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'

dayjs.locale('zh-cn')

/** 品牌主题：Ant Design 5 设计令牌（Seed/Map 语义），与《前端设计规范》一致。 */
const theme = {
  token: {
    colorPrimary: '#2e37a4',
    colorInfo: '#2e37a4',
    colorSuccess: '#00a99f',
    colorWarning: '#f59e0b',
    colorError: '#e5484d',
    colorBgLayout: '#f4f7fc',
    borderRadius: 8,
    fontSize: 14,
    fontFamily:
      '"PingFang SC", "Microsoft YaHei", "Noto Sans SC", -apple-system, "Segoe UI", system-ui, sans-serif',
  },
  components: {
    Layout: { headerBg: '#ffffff', siderBg: '#131a3a', bodyBg: '#f4f7fc', headerHeight: 64 },
    Menu: {
      darkItemBg: 'transparent',
      darkItemSelectedBg: '#2e37a4',
      darkItemSelectedColor: '#ffffff',
      darkSubMenuItemBg: 'transparent',
    },
  },
}
</script>

<template>
  <a-config-provider :theme="theme" :locale="zhCN">
    <RouterView />
  </a-config-provider>
</template>

import { useI18n } from "@/plugins/i18n";
import { setupStore } from "@/store";
import { useIndicatorTypesStore } from "@/store/modules/indicatorTypes";
import { MotionPlugin } from "@vueuse/motion";
import App from "./App.vue";
import { getPlatformConfig } from "./config";
import router from "./router";
// import { useEcharts } from "@/plugins/echarts";
import { useElementPlus } from "@/plugins/elementPlus";
import { injectResponsiveStorage } from "@/utils/responsive";
import { createApp, type Directive } from "vue";

import Table from "@pureadmin/table";
// import PureDescriptions from "@pureadmin/descriptions";

// 引入重置样式
import "./style/reset.scss";
// 导入公共样式
import "./style/index.scss";
// 一定要在main.ts中导入tailwind.css，防止vite每次hmr都会请求src/style/index.scss整体css文件导致热更新慢的问题
import "element-plus/dist/index.css";
import "./style/tailwind.css";
// 导入字体图标
import "./assets/iconfont/iconfont.css";
import "./assets/iconfont/iconfont.js";
import "./components/Chart/iconfonts/style.css";

const app = createApp(App);

// 自定义指令
import * as directives from "@/directives";
Object.keys(directives).forEach(key => {
  app.directive(key, (directives as { [key: string]: Directive })[key]);
});

// 全局注册@iconify/vue图标库
import { FontIcon, IconifyIconOffline, IconifyIconOnline } from "./components/ReIcon";
app.component("IconifyIconOffline", IconifyIconOffline);
app.component("IconifyIconOnline", IconifyIconOnline);
app.component("FontIcon", FontIcon);

// 全局注册按钮级别权限组件
import { Auth } from "@/components/ReAuth";
app.component("Auth", Auth);

// 全局注册vue-tippy
import "tippy.js/dist/tippy.css";
import "tippy.js/themes/light.css";
import VueTippy from "vue-tippy";
app.use(VueTippy);

// 全局注册ContextMenu
import ContextMenu from "@imengyu/vue3-context-menu";
import "@imengyu/vue3-context-menu/lib/vue3-context-menu.css";
import "./style/contextmenu.scss";
app.use(ContextMenu);

getPlatformConfig(app).then(async config => {
  setupStore(app);
  // 预加载图表指标类型元数据（服务端统一定义）；未登录时加载失败会在图表取数前自动重试
  useIndicatorTypesStore().load();
  app.use(router);
  await router.isReady();
  injectResponsiveStorage(app, config);
  app.use(MotionPlugin).use(useI18n).use(useElementPlus).use(Table);
  app.mount("#app");
});

console.log("env:", process.env.NODE_ENV);

window.addEventListener("contextmenu", e => {
  e.preventDefault();
});

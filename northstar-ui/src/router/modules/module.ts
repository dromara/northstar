import AutomationIcon from "@/assets/svg/automation.svg?component";
import { $t } from "@/plugins/i18n";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/module",
  redirect: "/module/mgmt",
  component: Layout,
  meta: {
    icon: AutomationIcon,
    title: $t("menu.module"),
    rank: 3
  },
  children: [
    {
      path: "/module/mgmt",
      name: "ModuleManagement",
      component: () => import("@/views/module/index.vue"),
      meta: {
        title: $t("menu.moduleMgmt")
      }
    },
    {
      path: "/module/rt/desktop",
      name: "ModuleRuntimeDesktop",
      component: () => import("@/views/module/desktop/ModuleRuntimeDesktop.vue"),
      meta: {
        title: $t("menu.moduleRt"),
        showLink: false
      }
    },
    {
      path: "/module/rt/mobile",
      name: "ModuleRuntimeMobile",
      component: () => import("@/views/module/mobile/ModuleRuntimeMobile.vue"),
      meta: {
        title: $t("menu.moduleRt"),
        showLink: false
      }
    },
    {
      path: "/module/strategy-explorer",
      name: "StrategyExplorer",
      component: () => import("@/views/strategy-explorer/index.vue"),
      meta: {
        title: $t("menu.strategyExplorer"),
        keepAlive: true
      }
    },
    {
      path: "/module/rl/training",
      name: "RLTraining",
      component: () => import("@/views/rl/training/index.vue"),
      meta: {
        title: $t("menu.rlTraining")
      }
    },
    {
      path: "/module/rl/training/detail",
      name: "RLTrainingDetail",
      component: () => import("@/views/rl/training/detail.vue"),
      meta: {
        title: $t("menu.rlTrainingDetail"),
        showLink: false,
        activePath: "/module/rl/training"
      }
    }
  ]
} satisfies RouteConfigsTable;

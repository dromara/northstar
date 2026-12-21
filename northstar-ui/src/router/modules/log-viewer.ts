import LogIcon from "@/assets/svg/log.svg?component";
import { $t } from "@/plugins/i18n";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/log",
  redirect: "/logging",
  component: Layout,
  meta: {
    icon: LogIcon,
    title: $t("menu.logViewer"),
    rank: 4
  },
  children: [
    {
      path: "/logging",
      name: "LogViewer",
      component: () => import("@/views/log-viewer/index.vue"),
      meta: {
        title: $t("menu.logRoot")
      }
    },
    {
      path: "/logging/module",
      name: "ModuleLogViewer",
      component: () => import("@/views/log-viewer/index.vue"),
      meta: {
        title: $t("menu.logModule")
      }
    }
  ]
} satisfies RouteConfigsTable;

import ConnectionIcon from "@/assets/svg/connection.svg?component";
import { $t } from "@/plugins/i18n";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/gateway",
  redirect: "/gateway/all",
  component: Layout,
  meta: {
    icon: ConnectionIcon,
    title: $t("menu.gatewayManagement"),
    rank: 1
  },
  children: [
    {
      path: "/gateway/all",
      name: "Gateway",
      component: () => import("@/views/gateway/index.vue"),
      meta: {
        title: $t("menu.gatewayManagement")
      }
    }
  ]
} satisfies RouteConfigsTable;

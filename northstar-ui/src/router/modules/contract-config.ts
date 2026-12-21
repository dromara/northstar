import ContractIcon from "@/assets/svg/contract.svg?component";
import { $t } from "@/plugins/i18n";
const Layout = () => import("@/layout/index.vue");

export default {
  path: "/contract-config",
  redirect: "/contract-config/all",
  component: Layout,
  meta: {
    icon: ContractIcon,
    title: $t("menu.contractConfig"),
    rank: 2
  },
  children: [
    {
      path: "/contract-config/all",
      name: "ContractConfig",
      component: () => import("@/views/contract-config/index.vue"),
      meta: {
        title: $t("menu.contractConfig")
      }
    }
  ]
} satisfies RouteConfigsTable;

import KlineIcon from "@/assets/svg/kline.svg?component";
import { $t } from "@/plugins/i18n";
import { deviceDetection } from "@pureadmin/utils";
const Layout = () => import("@/layout/index.vue");
const isMobile = deviceDetection();

export default {
  path: "/trade",
  name: "Trading",
  component: Layout,
  redirect: "/trade/priceboard",
  meta: {
    icon: KlineIcon,
    title: $t("menu.tradingCenter"),
    rank: 2
  },
  children: [
    {
      path: "/trade/priceboard",
      name: "PriceBoard",
      component: () => import("@/views/priceboard/index.vue"),
      meta: {
        title: $t("menu.priceboard")
      }
    },
    {
      path: "/trade/multicharts",
      name: "MultiCharts",
      component: () => import("@/views/multicharts/index.vue"),
      meta: {
        title: $t("menu.multicharts"),
        showLink: !isMobile
      }
    },
    {
      path: "/trade/review",
      name: "TradeReview",
      component: () => import("@/views/manual-trade/review.vue"),
      meta: {
        title: $t("menu.tradeReview")
      }
    },
    {
      path: "/trade/smart-strategy",
      name: "SmartStrategy",
      component: () => import("@/views/manual-trade/strategy.vue"),
      meta: {
        title: $t("menu.smartStrategy")
      }
    },
    {
      path: "/trade/smart-analysis",
      name: "SmartAnalysis",
      component: () => import("@/views/manual-trade/analysis.vue"),
      meta: {
        title: $t("menu.smartAnalysis")
      }
    },
    {
      path: "/trade/mobile-chart",
      name: "MobileChart",
      component: () => import("@/views/mobile-chart/index.vue"),
      meta: {
        title: $t("menu.mobileChart"),
        showLink: isMobile
      }
    },
    {
      path: "/trade/optionsCalendar",
      name: "OptionsCalendar",
      component: () => import("@/views/options-calendar/index.vue"),
      meta: {
        title: $t("menu.optionsCalendar")
      }
    }
  ]
} satisfies RouteConfigsTable;

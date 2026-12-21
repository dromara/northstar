<template>
  <el-config-provider :locale="currentLocale">
    <router-view />
    <ReDialog />
  </el-config-provider>
</template>

<script lang="ts">
import { defineComponent, ref } from "vue";
import { ElConfigProvider } from "element-plus";
import { ReDialog } from "@/components/ReDialog";
import en from "element-plus/es/locale/lang/en";
import zhCn from "element-plus/es/locale/lang/zh-cn";
import { validateSession } from "@/api/user";
import { useRoute, useRouter } from "vue-router";

export default defineComponent({
  name: "app",
  components: {
    [ElConfigProvider.name]: ElConfigProvider,
    ReDialog
  },
  setup: () => {
    const lastAction = ref(0);
    const router = useRouter();
    const route = useRoute();

    document.addEventListener("mousemove", e => {
      const timeNow = new Date().getTime();
      if (route.name !== "Login" && timeNow - lastAction.value > 60000 * 15) {
        console.log("validating session");
        validateSession().then(result => {
          if (!result) {
            router.push({ path: "/login" });
          }
        });
      }
      lastAction.value = timeNow;
    });
  },
  computed: {
    currentLocale() {
      return this.$storage.locale?.locale === "zh" ? zhCn : en;
    }
  }
});
</script>

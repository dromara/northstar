import { useMagicKeys, whenever } from "@vueuse/core";
import { useRouter } from "vue-router";

export function useShortcutKeys() {
  const keys = useMagicKeys();
  const router = useRouter();

  whenever(keys["alt_`"], () => {
    router.push({ name: "Welcome" });
  });

  whenever(keys["alt_1"], () => {
    router.push({ name: "Gateway" });
  });

  whenever(keys["alt_2"], () => {
    router.push({ name: "ModuleManagement" });
  });

  whenever(keys["alt_8"], () => {
    router.push({ name: "PriceBoard" });
  });

  whenever(keys["alt_9"], () => {
    router.push({ name: "MultiCharts" });
  });

  whenever(keys["alt_0"], () => {
    router.push({ name: "LogViewer" });
  });
}

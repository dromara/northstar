import moduleApi from "@/api/module";
import { store } from "@/store";
import { defineStore } from "pinia";
import type { ModuleVO } from "types/northstar";
import { computed, reactive, ref } from "vue";

export const useModuleStore = defineStore("moduleStore", () => {
  const moduleMap = reactive(new Map());
  const currentModule = ref<ModuleVO>();

  const moduleList = computed(() => {
    return [...moduleMap.values()];
  });

  const updateModules = (modules: ModuleVO[]) => {
    moduleMap.forEach((item: ModuleVO, key: string) => {
      if (!modules.find(m => m.description.name === item.description.name)) {
        moduleMap.delete(key);
      }
    });
    modules.forEach(item => {
      moduleMap.set(item.description.name, item);
      if (currentModule.value && currentModule.value.description.name === item.description.name) {
        currentModule.value = item;
      }
    });
  };

  // store 可能在未登录时被实例化（如登录页），此时请求会返回 403，静默失败避免产生未处理的 Promise 异常
  moduleApi
    .findAll()
    .then(updateModules)
    .catch(() => {});

  return {
    currentModule,
    moduleList,
    updateModules
  };
});

export function useModuleStoreHook() {
  return useModuleStore(store);
}

import { nextTick, ref } from "vue";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { RLAnalysisCapabilityVO } from "types/rl";

const { analysisModelsMock } = vi.hoisted(() => ({
  analysisModelsMock: vi.fn()
}));
vi.mock("@/api/rl", () => ({
  default: { analysisModels: analysisModelsMock }
}));

import { useAnalysisModels } from "@/views/rl/training/components/useAnalysisModels";

const deferred = <T>() => {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>(done => (resolve = done));
  return { promise, resolve };
};

const capabilityWithProviders = () => ({
  defaultProvider: "KIMI",
  providers: [
    {
      provider: "KIMI",
      displayName: "Kimi",
      defaultModel: "kimi-default",
      configuredModel: "kimi-configured"
    },
    {
      provider: "DEEPSEEK",
      displayName: "DeepSeek",
      defaultModel: "deepseek-default",
      configuredModel: "deepseek-configured"
    }
  ]
});

/** Map 实现的 localStorage 桩，返回底层 Map 供断言；避免动态 delete 触发 lint 规则 */
const stubLocalStorage = (initial?: Record<string, string>) => {
  const backend = new Map<string, string>(Object.entries(initial ?? {}));
  vi.stubGlobal("localStorage", {
    getItem: (key: string) => backend.get(key) ?? null,
    setItem: (key: string, value: string) => void backend.set(key, value),
    removeItem: (key: string) => void backend.delete(key)
  });
  return backend;
};

describe("RL AI 模型选择", () => {
  beforeEach(() => analysisModelsMock.mockReset());

  it("无可用平台时不查询模型目录", async () => {
    const capability = ref<RLAnalysisCapabilityVO>({ providers: [] });
    const visible = ref(false);
    const selection = useAnalysisModels(capability, visible);

    visible.value = true;
    await nextTick();

    expect(selection.provider.value).toBe("");
    expect(selection.model.value).toBe("");
    expect(analysisModelsMock).not.toHaveBeenCalled();
  });

  it("快速切换平台时忽略旧目录响应", async () => {
    const kimi = deferred<any>();
    const deepseek = deferred<any>();
    analysisModelsMock.mockImplementation((provider: string) =>
      provider === "KIMI" ? kimi.promise : deepseek.promise
    );
    const capability = ref<RLAnalysisCapabilityVO>(capabilityWithProviders());
    const visible = ref(false);
    const selection = useAnalysisModels(capability, visible);
    visible.value = true;
    await vi.waitFor(() => expect(analysisModelsMock).toHaveBeenCalledWith("KIMI"));

    selection.provider.value = "DEEPSEEK";
    // sync flush：切换平台的同一拍内模型同步重置，杜绝平台/模型不匹配瞬态
    expect(selection.model.value).toBe("deepseek-configured");
    await vi.waitFor(() => expect(analysisModelsMock).toHaveBeenCalledWith("DEEPSEEK"));
    expect(selection.model.value).toBe("deepseek-configured");
    deepseek.resolve({
      provider: "DEEPSEEK",
      configuredModel: "deepseek-configured",
      models: ["deepseek-configured", "deepseek-latest"],
      fallback: false
    });
    await vi.waitFor(() => expect(selection.models.value).toContain("deepseek-latest"));

    kimi.resolve({
      provider: "KIMI",
      configuredModel: "kimi-configured",
      models: ["kimi-outdated"],
      fallback: false
    });
    await nextTick();

    expect(selection.provider.value).toBe("DEEPSEEK");
    expect(selection.model.value).toBe("deepseek-configured");
    expect(selection.models.value).not.toContain("kimi-outdated");
  });

  it("选择持久化到本地存储并在重新加载后恢复", async () => {
    const store = stubLocalStorage();
    try {
      analysisModelsMock.mockResolvedValue({
        provider: "DEEPSEEK",
        configuredModel: "deepseek-configured",
        models: ["deepseek-configured"],
        fallback: false
      });
      const first = useAnalysisModels(
        ref<RLAnalysisCapabilityVO>(capabilityWithProviders()),
        ref(true),
        {
          persistKey: "rl-test"
        }
      );
      await vi.waitFor(() => expect(first.provider.value).toBe("KIMI"));
      first.provider.value = "DEEPSEEK";
      await vi.waitFor(() => expect(analysisModelsMock).toHaveBeenCalledWith("DEEPSEEK"));
      // 用户确认选择模型后才写回持久化
      first.selectModel("deepseek-custom");
      first.selectReasoningEffort("high");
      expect(store.get("rl-test")).toContain("deepseek-custom");

      const capability2 = ref<RLAnalysisCapabilityVO>(undefined);
      const second = useAnalysisModels(capability2, ref(true), { persistKey: "rl-test" });
      capability2.value = capabilityWithProviders();
      await vi.waitFor(() => expect(second.provider.value).toBe("DEEPSEEK"));
      await vi.waitFor(() => expect(second.model.value).toBe("deepseek-custom"));
      expect(second.reasoningEffort.value).toBe("high");
      // 目录不含恢复的自定义模型时，选项列表必须合并保留它，否则 el-select 无法解析 label 显示为空
      await vi.waitFor(() => expect(second.models.value).toContain("deepseek-custom"));
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("平台变更即作废持久化，用户重新选择模型后才写回", async () => {
    const store = stubLocalStorage({
      // 模拟历史脏数据：平台与模型来自不同厂商（此前缺陷窗口写入）
      "rl-test": JSON.stringify({ provider: "OPENAI", model: "GLM-4.7-Flash", reasoningEffort: "" })
    });
    try {
      analysisModelsMock.mockResolvedValue({
        provider: "DEEPSEEK",
        configuredModel: "deepseek-configured",
        models: ["deepseek-configured"],
        fallback: false
      });
      const selection = useAnalysisModels(
        ref<RLAnalysisCapabilityVO>(capabilityWithProviders()),
        ref(true),
        {
          persistKey: "rl-test"
        }
      );
      // OPENAI 不在可用平台中：脏数据不恢复，回落默认平台
      await vi.waitFor(() => expect(selection.provider.value).toBe("KIMI"));
      expect(selection.model.value).toBe("kimi-configured");

      // 切换平台：原持久化对象被清空，自动填入的配置模型不写入
      selection.provider.value = "DEEPSEEK";
      expect(store.get("rl-test")).toBeUndefined();
      await vi.waitFor(() => expect(selection.model.value).toBe("deepseek-configured"));
      await new Promise(r => setTimeout(r, 20));
      expect(store.get("rl-test")).toBeUndefined();

      // 用户重新选择模型后才写回持久化
      selection.selectModel("deepseek-v1");
      expect(store.get("rl-test")).toContain("deepseek-v1");
      expect(store.get("rl-test")).toContain("DEEPSEEK");
    } finally {
      vi.unstubAllGlobals();
    }
  });
});

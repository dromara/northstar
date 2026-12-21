import { fileURLToPath, URL } from "node:url";
import { defineConfig } from "vitest/config";

export default defineConfig({
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
      // node 环境下 klinecharts 的 CJS 入口无法正确提供 ActionType 等具名导出，强制使用 ESM 版本
      klinecharts: fileURLToPath(
        new URL("./node_modules/klinecharts/dist/index.esm.js", import.meta.url)
      )
    }
  },
  test: {
    include: ["tests/**/*.spec.ts"],
    environment: "node"
  }
});

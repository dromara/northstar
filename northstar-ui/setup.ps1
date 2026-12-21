# Northstar UI 前端环境一键初始化脚本（Windows）
# 作用：固化 pnpm 环境 —— 锁定 pnpm 版本、安装依赖（含构建脚本审批）
# 用法：在 northstar-ui 目录下执行  powershell -ExecutionPolicy Bypass -File .\setup.ps1
$ErrorActionPreference = "Stop"

# 1. 检查 Node.js 版本（要求 ^18.18.0 || ^20.9.0 || >=21.1.0）
if (-not (Get-Command node -ErrorAction SilentlyContinue)) {
    Write-Error "未检测到 Node.js，请先安装 Node.js >= 18.18（推荐 LTS 版本）"
    exit 1
}
$nodeMajor = [int](node -p "process.versions.node.split('.')[0]")
$nodeMinor = [int](node -p "process.versions.node.split('.')[1]")
$ok = ($nodeMajor -eq 18 -and $nodeMinor -ge 18) -or ($nodeMajor -eq 20 -and $nodeMinor -ge 9) -or ($nodeMajor -ge 21)
if (-not $ok) {
    Write-Error "Node.js 版本过低（当前 $(node -v)），要求 ^18.18.0 || ^20.9.0 || >=21.1.0"
    exit 1
}
Write-Host "[1/3] Node.js $(node -v) 检查通过"

# 2. 通过 corepack 激活 package.json 中 packageManager 字段锁定的 pnpm 版本
$pnpmVersion = node -p "require('./package.json').packageManager.split('@')[1]"
try {
    corepack enable 2>$null
    corepack install
    Write-Host "[2/3] 已通过 corepack 激活 pnpm@$pnpmVersion"
} catch {
    Write-Warning "corepack 激活失败（可能权限不足），回退为全局安装 pnpm@$pnpmVersion"
    npm install -g "pnpm@$pnpmVersion" --registry=https://registry.npmmirror.com
}

# 3. 安装依赖（registry / allowBuilds / shamefullyHoist 等已由仓库内 .npmrc 与 pnpm-workspace.yaml 固化）
pnpm install
Write-Host "[3/3] 依赖安装完成"
Write-Host ""
Write-Host "环境就绪，执行 pnpm dev 启动开发服务器（默认 http://localhost:8848/）"
